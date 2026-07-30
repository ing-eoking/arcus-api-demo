package com.jam2in.demo.loadgen;

import java.util.ArrayList;
import java.util.List;

import lombok.Getter;
import lombok.Setter;

/**
 * Bound from the load-generator form. Each collection/KV type is configured
 * independently; a type is only generated when {@code enabled} is true.
 */
@Getter
@Setter
public class LoadGenRequest {

    /** Piped insert is capped per call by the client; split element batches at this size. */
    public static final int PIPE_LIMIT = 500;

    private String keyPrefix = "loadgen";
    private int exptime = 0;
    private long opTimeoutMs = 5000L;
    /** Max in-flight async futures kept per type while generating. */
    private int concurrency = 32;
    /**
     * When > 0, the whole generation cycle repeats (overwriting the same keys)
     * until this many seconds elapse. 0 means run a single cycle and finish.
     */
    private long durationSeconds = 0L;

    private TypeSpec kv = TypeSpec.of(true, 7000, 0, 1024);
    private TypeSpec list = TypeSpec.of(true, 7000, 200, 1024);
    private TypeSpec set = TypeSpec.of(true, 7000, 200, 1024);
    private TypeSpec map = TypeSpec.of(true, 7000, 200, 1024);
    private TypeSpec btree = TypeSpec.of(true, 7000, 200, 1024);

    /** The enabled type specs paired with their type name, in generation order. */
    public List<NamedSpec> enabledSpecs() {
        List<NamedSpec> specs = new ArrayList<>();
        addIfEnabled(specs, "kv", kv);
        addIfEnabled(specs, "list", list);
        addIfEnabled(specs, "set", set);
        addIfEnabled(specs, "map", map);
        addIfEnabled(specs, "btree", btree);
        return specs;
    }

    private void addIfEnabled(List<NamedSpec> specs, String type, TypeSpec spec) {
        if (spec != null && spec.isEnabled() && spec.getKeyCount() > 0) {
            specs.add(new NamedSpec(type, spec));
        }
    }

    /** Effective per-key element count (KV has none). */
    public static int elementsPerKey(String type, TypeSpec spec) {
        return "kv".equals(type) ? 0 : Math.max(0, spec.getElementsPerKey());
    }

    @Getter
    @Setter
    public static class TypeSpec {
        private boolean enabled = true;
        private int keyCount;
        private int elementsPerKey;
        private int valueSizeBytes;

        static TypeSpec of(boolean enabled, int keyCount, int elementsPerKey, int valueSizeBytes) {
            TypeSpec s = new TypeSpec();
            s.enabled = enabled;
            s.keyCount = keyCount;
            s.elementsPerKey = elementsPerKey;
            s.valueSizeBytes = valueSizeBytes;
            return s;
        }
    }

    public record NamedSpec(String type, TypeSpec spec) {
    }
}
