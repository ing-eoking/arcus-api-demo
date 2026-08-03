package com.jam2in.demo.operation;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import net.spy.memcached.internal.BTreeStoreAndGetFuture;
import net.spy.memcached.internal.CollectionFuture;
import net.spy.memcached.internal.OperationFuture;
import net.spy.memcached.ops.CollectionOperationStatus;
import net.spy.memcached.ops.OperationStatus;
import org.springframework.stereotype.Component;

/**
 * Executes one Arcus async call: resolves the future with a timeout and wraps
 * value / status / error / elapsed time into an {@link OperationResult}.
 */
@Component
public class OperationRunner {

    public static final long DEFAULT_TIMEOUT_MS = 1000L;

    @FunctionalInterface
    public interface FutureCall {
        Future<?> call() throws Exception;
    }

    public OperationResult run(String operation, Params params, FutureCall call) {
        long timeoutMs = params.optLong("timeoutMs", DEFAULT_TIMEOUT_MS);
        long start = System.nanoTime();
        Future<?> future = null;
        try {
            future = call.call();
            Object value = future.get(timeoutMs, TimeUnit.MILLISECONDS);
            return OperationResult.ok(operation, renderValue(future, value), typeName(value),
                    statusOf(future), elapsed(start));
        } catch (ParamException e) {
            return OperationResult.fail(operation, e.getMessage(), elapsed(start));
        } catch (TimeoutException e) {
            future.cancel(true);
            return OperationResult.fail(operation, "timeout after " + timeoutMs + "ms", elapsed(start));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return OperationResult.fail(operation, "interrupted", elapsed(start));
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            return OperationResult.fail(operation,
                    cause.getClass().getSimpleName() + ": " + cause.getMessage(), elapsed(start));
        } catch (Exception e) {
            return OperationResult.fail(operation,
                    e.getClass().getSimpleName() + ": " + e.getMessage(), elapsed(start));
        }
    }

    /**
     * bop insert/upsert with getrim returns a {@link BTreeStoreAndGetFuture}: get() is
     * the store result (Boolean), while the trimmed element (if the insert caused an
     * overflow trim) is exposed separately via getElement(). Surface both, so the UI
     * actually shows the trimmed element (null = nothing was trimmed).
     */
    private Object renderValue(Future<?> future, Object value) {
        if (future instanceof BTreeStoreAndGetFuture<?, ?> bf) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("stored", value);
            m.put("trimmed", ResultRenderer.render(bf.getElement()));
            return m;
        }
        return ResultRenderer.render(value);
    }

    private long elapsed(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }

    private String typeName(Object value) {
        return value == null ? "null" : value.getClass().getSimpleName();
    }

    private String statusOf(Future<?> future) {
        if (future instanceof CollectionFuture<?> cf) {
            CollectionOperationStatus status = cf.getOperationStatus();
            return (status == null || status.getMessage() == null) ? null : status.getMessage();
        }
        if (future instanceof OperationFuture<?> of) {
            OperationStatus status = of.getStatus();
            return (status == null || status.getMessage() == null) ? null : status.getMessage();
        }
        return null;
    }
}
