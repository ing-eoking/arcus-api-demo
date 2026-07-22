package com.jam2in.demo.operation;

import net.spy.memcached.ArcusClientPool;
import org.springframework.stereotype.Service;

@Service
public class SetOperations {

    private final OperationRunner runner;
    private final ValueCodec valueCodec;

    public SetOperations(OperationRunner runner, ValueCodec valueCodec) {
        this.runner = runner;
        this.valueCodec = valueCodec;
    }

    public OperationResult execute(ArcusClientPool pool, String op, Params p) {
        return switch (op) {
            case "asyncSopCreate" -> runner.run(op, p, () ->
                    pool.asyncSopCreate(p.reqKey("key"), ArcusParams.valueType(p), ArcusParams.attributes(p)));
            case "asyncSopInsert" -> runner.run(op, p, () ->
                    pool.asyncSopInsert(p.reqKey("key"), valueCodec.parse(p),
                            ArcusParams.attributesForCreate(p)));
            case "asyncSopGet" -> runner.run(op, p, () ->
                    pool.asyncSopGet(p.reqKey("key"), p.optInt("count", 100),
                            p.optBoolean("withDelete", false), p.optBoolean("dropIfEmpty", false)));
            case "asyncSopExist" -> runner.run(op, p, () ->
                    pool.asyncSopExist(p.reqKey("key"), valueCodec.parse(p)));
            case "asyncSopDelete" -> runner.run(op, p, () ->
                    pool.asyncSopDelete(p.reqKey("key"), valueCodec.parse(p),
                            p.optBoolean("dropIfEmpty", false)));
            default -> OperationResult.fail(op, "unknown set operation: " + op, 0);
        };
    }
}
