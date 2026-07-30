package com.jam2in.demo.loadgen;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.jam2in.demo.client.ArcusClientRegistry;
import com.jam2in.demo.client.ManagedArcusClient;
import com.jam2in.demo.loadgen.LoadGenJob.TypeProgress;
import com.jam2in.demo.loadgen.LoadGenRequest.NamedSpec;
import com.jam2in.demo.loadgen.LoadGenRequest.TypeSpec;
import jakarta.annotation.PreDestroy;
import net.spy.memcached.ArcusClientPool;
import net.spy.memcached.collection.CollectionAttributes;
import net.spy.memcached.ops.StoreType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Runs load-data generation jobs on a background executor: one active job per
 * client, with bounded in-flight async calls, progress counters, and cancel.
 */
@Service
public class LoadGenService {

    private static final Logger log = LoggerFactory.getLogger(LoadGenService.class);
    private static final int KV_BATCH = 500;

    private final ArcusClientRegistry registry;
    private final PayloadFactory payloadFactory;
    private final ExecutorService executor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "loadgen-worker");
        t.setDaemon(true);
        return t;
    });
    private final Map<String, LoadGenJob> jobs = new ConcurrentHashMap<>();

    public LoadGenService(ArcusClientRegistry registry, PayloadFactory payloadFactory) {
        this.registry = registry;
        this.payloadFactory = payloadFactory;
    }

    /** Current job for a client, or null if none has ever run. */
    public LoadGenJob current(String clientId) {
        return jobs.get(clientId);
    }

    public boolean cancel(String clientId) {
        LoadGenJob job = jobs.get(clientId);
        if (job != null && job.getStatus() == LoadGenJob.Status.RUNNING) {
            job.requestCancel();
            return true;
        }
        return false;
    }

    /**
     * Starts a new job. Returns the created job, or null if the client is unknown
     * or a job is already running for it.
     */
    public synchronized LoadGenJob start(String clientId, LoadGenRequest request) {
        ManagedArcusClient client = registry.get(clientId);
        if (client == null) {
            return null;
        }
        LoadGenJob existing = jobs.get(clientId);
        if (existing != null && existing.getStatus() == LoadGenJob.Status.RUNNING) {
            return null;
        }

        List<NamedSpec> specs = request.enabledSpecs();
        List<TypeProgress> progresses = new ArrayList<>();
        for (NamedSpec ns : specs) {
            int elements = LoadGenRequest.elementsPerKey(ns.type(), ns.spec());
            long targetElements = "kv".equals(ns.type())
                    ? ns.spec().getKeyCount()
                    : (long) ns.spec().getKeyCount() * elements;
            progresses.add(new TypeProgress(ns.type(), ns.spec().getKeyCount(), targetElements));
        }

        LoadGenJob job = new LoadGenJob(UUID.randomUUID().toString(), clientId, progresses,
                request.getDurationSeconds());
        jobs.put(clientId, job);
        executor.submit(() -> run(job, client.getPool(), request, specs, progresses));
        return job;
    }

    private void run(LoadGenJob job, ArcusClientPool pool, LoadGenRequest request,
                     List<NamedSpec> specs, List<TypeProgress> progresses) {
        try {
            do {
                for (int i = 0; i < specs.size(); i++) {
                    if (job.shouldStop()) {
                        break;
                    }
                    NamedSpec ns = specs.get(i);
                    TypeProgress progress = progresses.get(i);
                    generateType(job, pool, request, ns.type(), ns.spec(), progress);
                }
                // In repeat mode, start another cycle unless we're out of time or cancelled.
                if (job.isRepeating() && !job.shouldStop()) {
                    job.beginNextCycle();
                }
            } while (job.isRepeating() && !job.shouldStop());

            if (job.isCancelRequested()) {
                job.finish(LoadGenJob.Status.CANCELLED, "cancelled by user");
            } else {
                job.finish(LoadGenJob.Status.COMPLETED, null);
            }
        } catch (Exception e) {
            log.warn("load generation failed for client {}", job.getClientId(), e);
            job.finish(LoadGenJob.Status.FAILED, e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    private void generateType(LoadGenJob job, ArcusClientPool pool, LoadGenRequest request,
                              String type, TypeSpec spec, TypeProgress progress) {
        String value = payloadFactory.of(spec.getValueSizeBytes());
        int elements = LoadGenRequest.elementsPerKey(type, spec);
        long timeout = request.getOpTimeoutMs();
        int window = Math.max(1, request.getConcurrency());
        Deque<InFlight> inFlight = new ArrayDeque<>();

        for (int i = 0; i < spec.getKeyCount(); i++) {
            if (job.shouldStop()) {
                break;
            }
            String key = request.getKeyPrefix() + ":" + type + ":" + i;
            try {
                InFlight unit = "kv".equals(type)
                        ? kvBatch(pool, request, spec, value, i)
                        : collectionKey(pool, request, type, spec, value, key, elements);
                if (unit != null) {
                    inFlight.add(unit);
                    if ("kv".equals(type)) {
                        i += KV_BATCH - 1; // one future covers a whole batch of keys
                    }
                }
            } catch (Exception e) {
                progress.addErrors(1);
                progress.addKeys(1);
                job.setMessage(type + " submit error: " + e.getMessage());
            }
            while (inFlight.size() >= window) {
                drainOne(inFlight.poll(), progress, job, type, timeout);
            }
        }
        while (!inFlight.isEmpty()) {
            drainOne(inFlight.poll(), progress, job, type, timeout);
        }
    }

    private InFlight kvBatch(ArcusClientPool pool, LoadGenRequest request, TypeSpec spec,
                             String value, int startIndex) {
        int end = Math.min(startIndex + KV_BATCH, spec.getKeyCount());
        List<String> keys = new ArrayList<>(end - startIndex);
        for (int i = startIndex; i < end; i++) {
            keys.add(request.getKeyPrefix() + ":kv:" + i);
        }
        Future<?> future = pool.asyncStoreBulk(StoreType.set, keys, request.getExptime(), value);
        return InFlight.single(future, keys.size(), keys.size());
    }

    private InFlight collectionKey(ArcusClientPool pool, LoadGenRequest request, String type,
                                   TypeSpec spec, String value, String key, int elements) {
        CollectionAttributes attrs = attrsForCreate(request, elements);
        // Split into pipe-sized chunks when elements exceed the piped-insert limit.
        List<Future<?>> futures = new ArrayList<>();
        for (int start = 0; start < elements; start += LoadGenRequest.PIPE_LIMIT) {
            int end = Math.min(start + LoadGenRequest.PIPE_LIMIT, elements);
            futures.add(insertChunk(pool, type, key, value, start, end, attrs));
        }
        return new InFlight(futures, 1, elements);
    }

    private Future<?> insertChunk(ArcusClientPool pool, String type, String key, String value,
                                  int start, int end, CollectionAttributes attrs) {
        return switch (type) {
            case "list" -> {
                List<Object> values = new ArrayList<>(end - start);
                for (int i = start; i < end; i++) {
                    values.add(value);
                }
                yield pool.asyncLopPipedInsertBulk(key, -1, values, attrs);
            }
            case "set" -> {
                List<Object> values = new ArrayList<>(end - start);
                for (int i = start; i < end; i++) {
                    values.add(value + ":" + i); // set elements must be unique
                }
                yield pool.asyncSopPipedInsertBulk(key, values, attrs);
            }
            case "map" -> {
                Map<String, Object> elems = new LinkedHashMap<>();
                for (int i = start; i < end; i++) {
                    elems.put("f" + i, value);
                }
                yield pool.asyncMopPipedInsertBulk(key, elems, attrs);
            }
            case "btree" -> {
                Map<Long, Object> elems = new LinkedHashMap<>();
                for (int i = start; i < end; i++) {
                    elems.put((long) i, value);
                }
                yield pool.asyncBopPipedInsertBulk(key, elems, attrs);
            }
            default -> throw new IllegalArgumentException("unknown type: " + type);
        };
    }

    private CollectionAttributes attrsForCreate(LoadGenRequest request, int elements) {
        CollectionAttributes attrs = new CollectionAttributes();
        attrs.setExpireTime(request.getExptime());
        attrs.setMaxCount(Math.max(elements, 4000));
        return attrs;
    }

    @SuppressWarnings("unchecked")
    private void drainOne(InFlight unit, TypeProgress progress, LoadGenJob job,
                          String type, long timeout) {
        if (unit == null) {
            return;
        }
        long failed = 0;
        try {
            for (Future<?> future : unit.futures()) {
                Object result = future.get(timeout, TimeUnit.MILLISECONDS);
                if (result instanceof Map<?, ?> map) {
                    // KV bulk: map of FAILED keys. Collection piped bulk: map of failed indices.
                    failed += map.size();
                }
            }
            progress.addKeys(unit.keys());
            progress.addElements(unit.elements() - failed);
            if (failed > 0) {
                progress.addErrors(failed);
                job.setMessage(type + ": " + failed + " element(s) failed");
            }
        } catch (Exception e) {
            for (Future<?> future : unit.futures()) {
                future.cancel(true);
            }
            progress.addKeys(unit.keys());
            progress.addErrors(unit.elements());
            job.setMessage(type + " error: " + rootMessage(e));
        }
    }

    private String rootMessage(Throwable e) {
        Throwable cause = e.getCause() != null ? e.getCause() : e;
        return cause.getClass().getSimpleName() + ": " + cause.getMessage();
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }

    /** One or more futures counted as a single unit of progress. */
    private record InFlight(List<Future<?>> futures, long keys, long elements) {
        static InFlight single(Future<?> future, long keys, long elements) {
            return new InFlight(List.of(future), keys, elements);
        }
    }
}
