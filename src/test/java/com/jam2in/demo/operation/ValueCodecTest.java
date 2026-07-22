package com.jam2in.demo.operation;

import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ValueCodecTest {

    private final ValueCodec codec = new ValueCodec(new JsonMapper());

    private Params params(String valueType, String value) {
        return new Params(Map.of("valueType", valueType, "value", value));
    }

    @Test
    void defaultsToStringWhenTypeAbsent() {
        assertEquals("hello", codec.parse(new Params(Map.of("value", "hello"))));
    }

    @Test
    void parsesScalarWrapperTypes() {
        assertEquals(42, codec.parse(params("INTEGER", "42")));
        assertEquals(9999999999L, codec.parse(params("LONG", "9999999999")));
        assertEquals(3.14d, codec.parse(params("DOUBLE", "3.14")));
        assertEquals(Boolean.TRUE, codec.parse(params("BOOLEAN", "true")));
        assertEquals(new Date(1720000000000L), codec.parse(params("DATE", "1720000000000")));
    }

    @Test
    void stringValueIsStoredVerbatimIncludingSpacesAndEmpty() {
        assertEquals("  hi  ", codec.parse(params("STRING", "  hi  ")));
        assertEquals(" ", codec.parse(params("STRING", " ")));
        assertEquals("", codec.parse(params("STRING", "")));
    }

    @Test
    void scalarParsersTolerateSurroundingWhitespace() {
        assertEquals(42, codec.parse(params("INTEGER", " 42 ")));
        assertEquals(Boolean.TRUE, codec.parse(params("BOOLEAN", " true ")));
    }

    @Test
    void scalarParseErrorsNameTheType() {
        assertThrows(ParamException.class, () -> codec.parse(params("INTEGER", "abc")));
        assertThrows(ParamException.class, () -> codec.parse(params("BOOLEAN", "yes")));
        assertThrows(ParamException.class, () -> codec.parse(params("NOPE", "x")));
    }

    @Test
    void parsesByteArrayFromJsonTokens() {
        byte[] result = (byte[]) codec.parse(params("BYTEARRAY", "[10, \"0xFF\", \"16\"]"));
        assertArrayEquals(new byte[] {10, (byte) 0xFF, 16}, result);
    }

    @Test
    void byteArrayRejectsOutOfRangeAndBadJson() {
        assertThrows(ParamException.class, () -> codec.parse(params("BYTEARRAY", "[300]")));
        assertThrows(ParamException.class, () -> codec.parse(params("BYTEARRAY", "not json")));
    }

    @Test
    void parsesOthersAsJsonObject() {
        Object result = codec.parse(params("OTHERS", "{\"nick\":\"kim\",\"age\":30,\"vip\":true}"));

        assertInstanceOf(Map.class, result);
        @SuppressWarnings("unchecked")
        Map<String, Object> map = (Map<String, Object>) result;
        assertEquals("kim", map.get("nick"));
        assertEquals(30, map.get("age"));
        assertEquals(Boolean.TRUE, map.get("vip"));
    }

    @Test
    void parsesOthersAsJsonArray() {
        assertEquals(List.of(1, 2, 3), codec.parse(params("OTHERS", "[1, 2, 3]")));
    }

    @Test
    void othersRejectsInvalidJson() {
        assertThrows(ParamException.class, () -> codec.parse(params("OTHERS", "not json")));
    }

    @Test
    void returnsNullWhenValueExplicitlyNull() {
        // required parse도 NULL 플래그면 예외 없이 null
        assertNull(codec.parse(new Params(Map.of("valueType", "STRING"), Set.of("value"))));
        assertNull(codec.parseOptional(new Params(Map.of(), Set.of("value"))));
    }

    @Test
    void optionalReturnsNullWhenValueAbsent() {
        assertNull(codec.parseOptional(new Params(Map.of("valueType", "STRING"))));
        assertThrows(ParamException.class, () -> codec.parse(new Params(Map.of("valueType", "STRING"))));
    }
}
