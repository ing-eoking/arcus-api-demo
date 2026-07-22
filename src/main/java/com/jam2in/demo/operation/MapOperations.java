package com.jam2in.demo.operation;

import java.util.List;

import net.spy.memcached.ArcusClientPool;
import org.springframework.stereotype.Service;

@Service
public class MapOperations {

    private final OperationRunner runner;
    private final ValueCodec valueCodec;

    public MapOperations(OperationRunner runner, ValueCodec valueCodec) {
        this.runner = runner;
        this.valueCodec = valueCodec;
    }

    public OperationResult execute(ArcusClientPool pool, String op, Params p) {
        return switch (op) {
            case "asyncMopCreate" -> runner.run(op, p, () ->
                    pool.asyncMopCreate(p.reqKey("key"), ArcusParams.valueType(p), ArcusParams.attributes(p)));
            case "asyncMopInsert" -> runner.run(op, p, () ->
                    pool.asyncMopInsert(p.reqKey("key"), p.reqRaw("mkey"), valueCodec.parse(p),
                            ArcusParams.attributesForCreate(p)));
            case "asyncMopUpsert" -> runner.run(op, p, () ->
                    pool.asyncMopUpsert(p.reqKey("key"), p.reqRaw("mkey"), valueCodec.parse(p),
                            ArcusParams.attributesForCreate(p)));
            case "asyncMopUpdate" -> runner.run(op, p, () ->
                    pool.asyncMopUpdate(p.reqKey("key"), p.reqRaw("mkey"), valueCodec.parse(p)));
            case "asyncMopGet" -> runner.run(op, p, () -> {
                String key = p.reqKey("key");
                boolean withDelete = p.optBoolean("withDelete", false);
                boolean dropIfEmpty = p.optBoolean("dropIfEmpty", false);
                if (!p.has("mkey")) {
                    return pool.asyncMopGet(key, withDelete, dropIfEmpty);
                }
                List<String> mkeys = p.reqRawList("mkey");
                return mkeys.size() > 1 ? pool.asyncMopGet(key, mkeys, withDelete, dropIfEmpty)
                                        : pool.asyncMopGet(key, mkeys.get(0), withDelete, dropIfEmpty);
            });
            case "asyncMopDelete" -> runner.run(op, p, () -> {
                String key = p.reqKey("key");
                boolean dropIfEmpty = p.optBoolean("dropIfEmpty", false);
                return p.has("mkey") ? pool.asyncMopDelete(key, p.reqRaw("mkey"), dropIfEmpty)
                                     : pool.asyncMopDelete(key, dropIfEmpty);
            });
            default -> OperationResult.fail(op, "unknown map operation: " + op, 0);
        };
    }
}
