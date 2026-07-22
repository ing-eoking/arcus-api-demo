package com.jam2in.demo.operation;

import net.spy.memcached.ArcusClientPool;
import net.spy.memcached.ops.StoreType;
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
            case "asyncStoreBulk" -> runner.run(op, p, () ->
                    pool.asyncStoreBulk(storeType(p), p.reqRawList("keys"),
                            p.reqInt("exptime"), valueCodec.parse(p)));
            case "asyncGet" -> runner.run(op, p, () -> pool.asyncGet(p.reqKey("key")));
            case "asyncGetBulk" -> runner.run(op, p, () -> pool.asyncGetBulk(p.reqRawList("keys")));
            case "asyncGets" -> runner.run(op, p, () -> pool.asyncGets(p.reqKey("key")));
            case "asyncGetsBulk" -> runner.run(op, p, () -> pool.asyncGetsBulk(p.reqRawList("keys")));
            case "asyncIncr" -> incrDecr(pool, op, p, true);
            case "asyncDecr" -> incrDecr(pool, op, p, false);
            case "delete" -> runner.run(op, p, () -> pool.delete(p.reqKey("key")));
            case "touch" -> runner.run(op, p, () -> pool.touch(p.reqKey("key"), p.reqInt("exptime")));
            case "asyncGetAndTouch" -> runner.run(op, p, () ->
                    pool.asyncGetAndTouch(p.reqKey("key"), p.reqInt("exptime")));
            default -> OperationResult.fail(op, "unknown key-value operation: " + op, 0);
        };
    }

    private OperationResult incrDecr(ArcusClientPool pool, String op, Params p, boolean incr) {
        return runner.run(op, p, () -> {
            String key = p.reqKey("key");
            int by = p.reqInt("by");
            Long def = p.optLong("default", null);
            if (def != null) {
                int exptime = p.optInt("exptime", 0);
                return incr ? pool.asyncIncr(key, by, def, exptime)
                            : pool.asyncDecr(key, by, def, exptime);
            }
            return incr ? pool.asyncIncr(key, by) : pool.asyncDecr(key, by);
        });
    }

    private StoreType storeType(Params p) {
        String s = p.optString("storeType", "set").toLowerCase();
        try {
            return StoreType.valueOf(s);
        } catch (IllegalArgumentException e) {
            throw new ParamException("invalid storeType: " + s);
        }
    }
}
