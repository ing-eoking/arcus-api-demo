package com.jam2in.demo.operation;

import net.spy.memcached.ArcusClientPool;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class ListOperations {

    private final OperationRunner runner;
    private final ValueCodec valueCodec;

    public ListOperations(OperationRunner runner, ValueCodec valueCodec) {
        this.runner = runner;
        this.valueCodec = valueCodec;
    }

    public OperationResult execute(ArcusClientPool pool, String op, Params p) {
        return switch (op) {
            case "asyncLopCreate" -> runner.run(op, p, () ->
                    pool.asyncLopCreate(p.reqKey("key"), ArcusParams.valueType(p), ArcusParams.attributes(p)));
            case "asyncLopInsert" -> runner.run(op, p, () ->
                    pool.asyncLopInsert(p.reqKey("key"), p.optInt("index", -1), valueCodec.parse(p),
                            ArcusParams.attributesForCreate(p)));
            case "asyncLopGet" -> runner.run(op, p, () -> {
                String key = p.reqKey("key");
                int index = p.reqInt("index");
                Integer to = p.optInt("to", null);
                boolean withDelete = p.optBoolean("withDelete", false);
                boolean dropIfEmpty = p.optBoolean("dropIfEmpty", false);
                return to != null ? pool.asyncLopGet(key, index, to, withDelete, dropIfEmpty)
                                  : pool.asyncLopGet(key, index, withDelete, dropIfEmpty);
            });
            case "asyncLopDelete" -> runner.run(op, p, () -> {
                String key = p.reqKey("key");
                int index = p.reqInt("index");
                Integer to = p.optInt("to", null);
                boolean dropIfEmpty = p.optBoolean("dropIfEmpty", false);
                return to != null ? pool.asyncLopDelete(key, index, to, dropIfEmpty)
                                  : pool.asyncLopDelete(key, index, dropIfEmpty);
            });
            default -> OperationResult.fail(op, "unknown list operation: " + op, 0);
        };
    }
}
