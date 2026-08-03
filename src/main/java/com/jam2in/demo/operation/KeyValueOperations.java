package com.jam2in.demo.operation;

import net.spy.memcached.ArcusClientPool;
import org.springframework.stereotype.Service;

@Service
public class KeyValueOperations {

    private final OperationRunner runner;
    private final ValueCodec valueCodec;

    public KeyValueOperations(OperationRunner runner, ValueCodec valueCodec) {
        this.runner = runner;
        this.valueCodec = valueCodec;
    }

    public OperationResult execute(ArcusClientPool pool, String op, Params p) {
        return switch (op) {
            case "set" -> runner.run(op, p, () ->
                    pool.set(p.reqKey("key"), p.reqInt("exptime"), valueCodec.parse(p)));
            case "add" -> runner.run(op, p, () ->
                    pool.add(p.reqKey("key"), p.reqInt("exptime"), valueCodec.parse(p)));
            case "replace" -> runner.run(op, p, () ->
                    pool.replace(p.reqKey("key"), p.reqInt("exptime"), valueCodec.parse(p)));
            case "prepend" -> runner.run(op, p, () ->
                    pool.prepend(0, p.reqKey("key"), valueCodec.parse(p)));
            case "append" -> runner.run(op, p, () ->
                    pool.append(0, p.reqKey("key"), valueCodec.parse(p)));
            case "cas" -> runner.run(op, p, () ->
                    pool.asyncCAS(p.reqKey("key"), p.reqLong("cas"), p.reqInt("exptime"), valueCodec.parse(p)));
            case "get" -> runner.run(op, p, () -> pool.asyncGet(p.reqKey("key")));
            case "mget" -> runner.run(op, p, () -> pool.asyncGetBulk(p.reqRawSpaceList("keys")));
            case "gets" -> runner.run(op, p, () -> pool.asyncGets(p.reqKey("key")));
            case "mgets" -> runner.run(op, p, () -> pool.asyncGetsBulk(p.reqRawSpaceList("keys")));
            case "incr" -> incrDecr(pool, op, p, true);
            case "decr" -> incrDecr(pool, op, p, false);
            case "delete" -> runner.run(op, p, () -> pool.delete(p.reqKey("key")));
            case "touch" -> runner.run(op, p, () -> pool.touch(p.reqKey("key"), p.reqInt("exptime")));
            case "gat" -> runner.run(op, p, () ->
                    pool.asyncGetAndTouch(p.reqKey("key"), p.reqInt("exptime")));
            case "gats" -> runner.run(op, p, () ->
                    pool.asyncGetsAndTouch(p.reqKey("key"), p.reqInt("exptime")));
            default -> OperationResult.fail(op, "unknown key-value operation: " + op, 0);
        };
    }

    private OperationResult incrDecr(ArcusClientPool pool, String op, Params p, boolean incr) {
        return runner.run(op, p, () -> {
            String key = p.reqKey("key");
            int by = p.reqInt("by");
            Long initial = p.optLong("initial", null);
            if (initial != null) {
                int exptime = p.optInt("exptime", 0);
                return incr ? pool.asyncIncr(key, by, initial, exptime)
                            : pool.asyncDecr(key, by, initial, exptime);
            }
            return incr ? pool.asyncIncr(key, by) : pool.asyncDecr(key, by);
        });
    }
}
