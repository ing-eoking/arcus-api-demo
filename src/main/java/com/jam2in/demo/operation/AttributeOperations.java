package com.jam2in.demo.operation;

import net.spy.memcached.ArcusClientPool;
import org.springframework.stereotype.Service;

@Service
public class AttributeOperations {

    private final OperationRunner runner;

    public AttributeOperations(OperationRunner runner) {
        this.runner = runner;
    }

    public OperationResult execute(ArcusClientPool pool, String op, Params p) {
        return switch (op) {
            case "getattr" -> runner.run(op, p, () -> pool.asyncGetAttr(p.reqKey("key")));
            case "setattr" -> runner.run(op, p, () ->
                    pool.asyncSetAttr(p.reqKey("key"), ArcusParams.attributes(p)));
            case "flush_prefix" -> runner.run(op, p, () -> {
                String prefix = p.reqRawPresent("prefix");
                Integer delay = p.optInt("delay", null);
                return delay != null ? pool.flush(prefix, delay) : pool.flush(prefix);
            });
            default -> OperationResult.fail(op, "unknown attribute operation: " + op, 0);
        };
    }
}
