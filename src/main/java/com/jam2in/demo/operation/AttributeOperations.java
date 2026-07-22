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
            case "asyncGetAttr" -> runner.run(op, p, () -> pool.asyncGetAttr(p.reqKey("key")));
            case "asyncSetAttr" -> runner.run(op, p, () ->
                    pool.asyncSetAttr(p.reqKey("key"), ArcusParams.attributes(p)));
            case "flush" -> runner.run(op, p, () -> {
                String prefix = p.reqRawPresent("prefix");
                Integer delay = p.optInt("delay", null);
                return delay != null ? pool.flush(prefix, delay) : pool.flush(prefix);
            });
            default -> OperationResult.fail(op, "unknown attribute operation: " + op, 0);
        };
    }
}
