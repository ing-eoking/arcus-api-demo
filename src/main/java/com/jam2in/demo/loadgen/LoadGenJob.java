package com.jam2in.demo.loadgen;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import lombok.Getter;

/**
 * Mutable snapshot of one running (or finished) generation job. Progress
 * counters are updated by the worker thread and read by status polling.
 */
@Getter
public class LoadGenJob {

    public enum Status { RUNNING, COMPLETED, CANCELLED, FAILED }

    private final String jobId;
    private final String clientId;
    private final Instant startedAt = Instant.now();
    private final List<TypeProgress> types;
    private final AtomicBoolean cancelRequested = new AtomicBoolean(false);

    /** Total repeat duration in seconds; 0 for a single cycle. */
    private final long durationSeconds;
    /** Absolute stop time for repeat mode, or null for a single cycle. */
    private final Instant deadline;
    /** 1-based index of the cycle currently generating (or last generated). */
    private final AtomicLong cycle = new AtomicLong(1);

    private volatile Status status = Status.RUNNING;
    private volatile Instant finishedAt;
    private volatile String message;

    public LoadGenJob(String jobId, String clientId, List<TypeProgress> types, long durationSeconds) {
        this.jobId = jobId;
        this.clientId = clientId;
        this.types = types;
        this.durationSeconds = Math.max(0, durationSeconds);
        this.deadline = this.durationSeconds > 0
                ? startedAt.plusSeconds(this.durationSeconds)
                : null;
    }

    public void requestCancel() {
        cancelRequested.set(true);
    }

    public boolean isCancelRequested() {
        return cancelRequested.get();
    }

    /** True once the job should stop generating: cancelled or past its deadline. */
    public boolean shouldStop() {
        return isCancelRequested() || (deadline != null && Instant.now().isAfter(deadline));
    }

    /** True when this job repeats cycles for a fixed duration. */
    public boolean isRepeating() {
        return deadline != null;
    }

    public long getCycle() {
        return cycle.get();
    }

    /** Advances to the next cycle and resets per-type progress counters. */
    public void beginNextCycle() {
        cycle.incrementAndGet();
        types.forEach(TypeProgress::reset);
    }

    public void finish(Status status, String message) {
        this.status = status;
        this.message = message;
        this.finishedAt = Instant.now();
    }

    public void setMessage(String message) {
        this.message = message;
    }

    /** Per-type target and running totals. */
    @Getter
    public static class TypeProgress {
        private final String type;
        private final long targetKeys;
        private final long targetElements;
        private final AtomicLong doneKeys = new AtomicLong();
        private final AtomicLong doneElements = new AtomicLong();
        private final AtomicLong errors = new AtomicLong();

        public TypeProgress(String type, long targetKeys, long targetElements) {
            this.type = type;
            this.targetKeys = targetKeys;
            this.targetElements = targetElements;
        }

        void addKeys(long n) {
            doneKeys.addAndGet(n);
        }

        void addElements(long n) {
            doneElements.addAndGet(n);
        }

        void addErrors(long n) {
            errors.addAndGet(n);
        }

        /** Clears running totals so the next cycle counts from zero. */
        void reset() {
            doneKeys.set(0);
            doneElements.set(0);
            errors.set(0);
        }
    }
}
