package com.jam2in.demo.operation;

import java.util.Map;

import org.junit.jupiter.api.Test;

import net.spy.memcached.collection.ElementValueType;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ArcusParamsTest {

    private Params valueType(String type) {
        return new Params(Map.of("valueType", type));
    }

    @Test
    void mapsKvTypeNamesToElementValueType() {
        assertSame(ElementValueType.STRING, ArcusParams.valueType(valueType("STRING")));
        assertSame(ElementValueType.LONG, ArcusParams.valueType(valueType("LONG")));
        assertSame(ElementValueType.DATE, ArcusParams.valueType(valueType("DATE")));
        assertSame(ElementValueType.BYTEARRAY, ArcusParams.valueType(valueType("BYTEARRAY")));
    }

    @Test
    void mapsOthersSoCollectionsMatchKvTypeSet() {
        assertSame(ElementValueType.OTHERS, ArcusParams.valueType(valueType("OTHERS")));
    }

    @Test
    void defaultsToStringAndRejectsUnknown() {
        assertSame(ElementValueType.STRING, ArcusParams.valueType(new Params(Map.of())));
        assertThrows(ParamException.class, () -> ArcusParams.valueType(valueType("NOPE")));
    }
}
