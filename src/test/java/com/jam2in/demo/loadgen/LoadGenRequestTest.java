package com.jam2in.demo.loadgen;

import java.util.List;

import com.jam2in.demo.loadgen.LoadGenRequest.NamedSpec;
import com.jam2in.demo.loadgen.LoadGenRequest.TypeSpec;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoadGenRequestTest {

    @Test
    void defaultsMatchSpec() {
        LoadGenRequest req = new LoadGenRequest();
        List<NamedSpec> specs = req.enabledSpecs();
        assertEquals(List.of("kv", "list", "set", "map", "btree"),
                specs.stream().map(NamedSpec::type).toList());
        for (NamedSpec ns : specs) {
            assertEquals(7000, ns.spec().getKeyCount());
            assertEquals(1024, ns.spec().getValueSizeBytes());
        }
    }

    @Test
    void disabledOrZeroCountTypesAreExcluded() {
        LoadGenRequest req = new LoadGenRequest();
        req.getList().setEnabled(false);
        req.getSet().setKeyCount(0);
        List<String> types = req.enabledSpecs().stream().map(NamedSpec::type).toList();
        assertTrue(types.contains("kv"));
        assertTrue(!types.contains("list"));
        assertTrue(!types.contains("set"));
    }

    @Test
    void kvHasNoElementsButCollectionsDo() {
        TypeSpec kv = LoadGenRequest.TypeSpec.of(true, 10, 200, 1024);
        assertEquals(0, LoadGenRequest.elementsPerKey("kv", kv));
        TypeSpec list = LoadGenRequest.TypeSpec.of(true, 10, 200, 1024);
        assertEquals(200, LoadGenRequest.elementsPerKey("list", list));
    }
}
