package com.jam2in.demo.operation;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.Map;

import net.spy.memcached.ArcusClient;
import net.spy.memcached.ArcusClientPool;
import net.spy.memcached.ArcusClientPoolSupport;
import net.spy.memcached.plugin.LocalCacheManager;
import org.ehcache.Cache;
import org.springframework.stereotype.Service;

/**
 * Inspects the client-local front cache directly, without touching the Arcus server.
 * The front cache is per-{@link ArcusClient}, so we scan every client in the pool.
 * {@link LocalCacheManager} exposes no getter for its backing {@code org.ehcache.Cache},
 * so {@code frontCacheKeys} reads that private field via reflection once, then iterates it
 * with typed {@link Cache.Entry} (best-effort, weakly consistent).
 */
@Service
public class FrontCacheOperations {

    private static final Field CACHE_FIELD;

    static {
        Field cacheField = null;
        try {
            cacheField = LocalCacheManager.class.getDeclaredField("cache");
            cacheField.setAccessible(true);
        } catch (Exception ignored) {
            // enumeration unavailable; frontCacheKeys will report it
        }
        CACHE_FIELD = cacheField;
    }

    public OperationResult execute(ArcusClientPool pool, String op, Params p) {
        long start = System.nanoTime();
        try {
            return switch (op) {
                case "frontCacheGet" -> get(pool, p, start);
                case "frontCacheDelete" -> delete(pool, p, start);
                case "frontCacheKeys" -> keys(pool, start);
                default -> OperationResult.fail(op, "unknown front cache operation: " + op, 0);
            };
        } catch (ParamException e) {
            return OperationResult.fail(op, e.getMessage(), elapsed(start));
        }
    }

    /** Enumerate every entry across all clients' front caches (deduped by key). */
    private OperationResult keys(ArcusClientPool pool, long start) {
        if (CACHE_FIELD == null) {
            return OperationResult.fail("frontCacheKeys", "front cache internals not accessible", elapsed(start));
        }
        boolean enabled = false;
        Map<String, Object> entries = new LinkedHashMap<>();
        for (ArcusClient client : ArcusClientPoolSupport.clients(pool)) {
            LocalCacheManager lcm = client.getLocalCacheManager();
            if (lcm == null) {
                continue;
            }
            enabled = true;
            try {
                if (CACHE_FIELD.get(lcm) instanceof Cache<?, ?> cache) {
                    for (Cache.Entry<?, ?> entry : cache) {
                        entries.putIfAbsent(String.valueOf(entry.getKey()),
                                ResultRenderer.render(entry.getValue()));
                    }
                }
            } catch (ReflectiveOperationException e) {
                return OperationResult.fail("frontCacheKeys", "enumeration failed: " + e.getMessage(), elapsed(start));
            }
        }
        if (!enabled) {
            return OperationResult.fail("frontCacheKeys", "front cache is not enabled for this client",
                    elapsed(start));
        }
        return OperationResult.ok("frontCacheKeys", entries, "Map", "count=" + entries.size(), elapsed(start));
    }

    private OperationResult get(ArcusClientPool pool, Params p, long start) {
        String key = p.reqKey("key");
        boolean enabled = false;
        Object value = null;
        for (ArcusClient client : ArcusClientPoolSupport.clients(pool)) {
            LocalCacheManager lcm = client.getLocalCacheManager();
            if (lcm == null) {
                continue;
            }
            enabled = true;
            Object v = lcm.get(key);
            if (v != null) {
                value = v;
                break;
            }
        }
        if (!enabled) {
            return OperationResult.fail("frontCacheGet", "front cache is not enabled for this client", elapsed(start));
        }
        String status = value != null ? "HIT" : "MISS";
        String resultType = value == null ? "null" : value.getClass().getSimpleName();
        return OperationResult.ok("frontCacheGet", ResultRenderer.render(value), resultType, status, elapsed(start));
    }

    private OperationResult delete(ArcusClientPool pool, Params p, long start) {
        String key = p.reqKey("key");
        boolean enabled = false;
        for (ArcusClient client : ArcusClientPoolSupport.clients(pool)) {
            LocalCacheManager lcm = client.getLocalCacheManager();
            if (lcm == null) {
                continue;
            }
            enabled = true;
            lcm.delete(key);
        }
        if (!enabled) {
            return OperationResult.fail("frontCacheDelete", "front cache is not enabled for this client",
                    elapsed(start));
        }
        return OperationResult.ok("frontCacheDelete", "evicted '" + key + "' from front cache", "String", "OK",
                elapsed(start));
    }

    public void test() {

    }

    private long elapsed(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
