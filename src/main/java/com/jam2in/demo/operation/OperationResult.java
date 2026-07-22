package com.jam2in.demo.operation;

public record OperationResult(
        String operation,
        boolean success,
        Object value,
        String resultType,
        String status,
        String error,
        long elapsedMs) {

    public static OperationResult ok(String operation, Object value, String resultType, String status,
                                     long elapsedMs) {
        return new OperationResult(operation, true, value, resultType, status, null, elapsedMs);
    }

    public static OperationResult fail(String operation, String error, long elapsedMs) {
        return new OperationResult(operation, false, null, null, null, error, elapsedMs);
    }
}
