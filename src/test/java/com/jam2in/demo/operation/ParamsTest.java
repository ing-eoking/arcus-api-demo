package com.jam2in.demo.operation;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ParamsTest {

    private Params params(Map<String, String> raw) {
        return new Params(raw);
    }

    @Test
    void reqStringReturnsTrimmedValue() {
        assertEquals("k1", params(Map.of("key", "  k1  ")).reqString("key"));
    }

    @Test
    void reqStringThrowsWhenMissingOrBlank() {
        assertThrows(ParamException.class, () -> params(Map.of()).reqString("key"));
        assertThrows(ParamException.class, () -> params(Map.of("key", "   ")).reqString("key"));
    }

    @Test
    void reqKeyPassesSpaceOnlyKeyThroughVerbatim() {
        assertEquals("   ", params(Map.of("key", "   ")).reqKey("key"));
        assertEquals("  k1  ", params(Map.of("key", "  k1  ")).reqKey("key"));
    }

    @Test
    void reqKeyReturnsEmptyStringWhenAbsentSoClientDecides() {
        // Never throws: an absent or empty key becomes "" so the Arcus client
        // (not the demo) reports the empty-key error, matching the verbatim design.
        assertEquals("", params(Map.of()).reqKey("key"));
        assertEquals("", params(Map.of("key", "")).reqKey("key"));
    }

    @Test
    void reqIntAndLongParseNumbers() {
        Params p = params(Map.of("exptime", "60", "bkey", "9999999999"));
        assertEquals(60, p.reqInt("exptime"));
        assertEquals(9999999999L, p.reqLong("bkey"));
    }

    @Test
    void reqIntThrowsWithFieldNameOnBadInput() {
        ParamException e = assertThrows(ParamException.class,
                () -> params(Map.of("exptime", "abc")).reqInt("exptime"));
        assertTrue(e.getMessage().contains("exptime"));
        assertTrue(e.getMessage().contains("abc"));
    }

    @Test
    void optIntReturnsDefaultWhenAbsent() {
        assertEquals(0, params(Map.of()).optInt("exptime", 0));
        assertNull(params(Map.of()).optInt("to", null));
    }

    @Test
    void optBooleanParsesCheckboxValues() {
        assertTrue(params(Map.of("withDelete", "true")).optBoolean("withDelete", false));
        assertFalse(params(Map.of()).optBoolean("withDelete", false));
    }

    @Test
    void optHexParsesWithAndWithoutPrefix() {
        assertArrayEquals(new byte[] {0x1F}, params(Map.of("eflag", "0x1F")).optHex("eflag"));
        assertArrayEquals(new byte[] {0x1F}, params(Map.of("eflag", "1f")).optHex("eflag"));
        assertNull(params(Map.of()).optHex("eflag"));
    }

    @Test
    void optHexThrowsOnInvalidHex() {
        assertThrows(ParamException.class, () -> params(Map.of("eflag", "0xZZ")).optHex("eflag"));
    }

    @Test
    void reqBkeyReturnsLongOrByteArray() {
        assertEquals(42L, params(Map.of("bkey", "42")).reqBkey("bkey"));
        Object hexBkey = params(Map.of("bkey", "0x0A0B")).reqBkey("bkey");
        assertInstanceOf(byte[].class, hexBkey);
        assertArrayEquals(new byte[] {0x0A, 0x0B}, (byte[]) hexBkey);
        assertThrows(ParamException.class, () -> params(Map.of("bkey", "abc")).reqBkey("bkey"));
    }

    @Test
    void presentIsTrueForBlankButFalseForAbsent() {
        assertTrue(params(Map.of("value", " ")).present("value"));
        assertTrue(params(Map.of("value", "")).present("value"));
        assertFalse(params(Map.of()).present("value"));
    }

    @Test
    void reqRawPassesPayloadThroughVerbatim() {
        assertEquals("  v1  ", params(Map.of("value", "  v1  ")).reqRaw("value"));
        assertEquals(" ", params(Map.of("value", " ")).reqRaw("value"));
        assertEquals("", params(Map.of("value", "")).reqRaw("value"));
        // absent -> "" so the client (not the demo) reports the empty error
        assertEquals("", params(Map.of()).reqRaw("value"));
    }

    @Test
    void reqRawPresentKeepsSpacesButRequiresField() {
        assertEquals("  p  ", params(Map.of("prefix", "  p  ")).reqRawPresent("prefix"));
        assertEquals(" ", params(Map.of("prefix", " ")).reqRawPresent("prefix"));
        assertThrows(ParamException.class, () -> params(Map.of()).reqRawPresent("prefix"));
    }

    @Test
    void reqRawReturnsEmptyForBlankOrAbsent() {
        // 빈 문자열은 그대로 ""
        assertEquals("", params(Map.of("value", "")).reqRaw("value"));
        // absent도 "" (verbatim 규약, null 아님)
        assertEquals("", params(Map.of()).reqRaw("value"));
    }

    @Test
    void reqRawListReturnsEmptyListWhenAbsent() {
        assertEquals(List.of(), params(Map.of()).reqRawList("keys"));
    }

    @Test
    void reqRawListSplitsVerbatimKeepingSpacesAndEmpties() {
        assertEquals(List.of(" k1", " k2 ", "", "k3 "),
                params(Map.of("keys", " k1, k2 ,,k3 ")).reqRawList("keys"));
        // blank entries are NOT dropped: each empty segment reaches the client verbatim
        assertEquals(List.of(" ", " "), params(Map.of("keys", " , ")).reqRawList("keys"));
        // absent field -> empty list so the client reports "Key list is empty."
        assertEquals(List.of(), params(Map.of()).reqRawList("keys"));
    }

    @Test
    void reqRawSpaceListSplitsOnWhitespaceDroppingEmpties() {
        // any run of whitespace separates keys; leading/trailing spaces are ignored
        assertEquals(List.of("k1", "k2", "k3"),
                params(Map.of("keys", "  k1   k2\tk3 ")).reqRawSpaceList("keys"));
        assertEquals(List.of("k1"), params(Map.of("keys", "k1")).reqRawSpaceList("keys"));
        // blank or absent -> empty list so the client reports "Key list is empty."
        assertEquals(List.of(), params(Map.of("keys", "   ")).reqRawSpaceList("keys"));
        assertEquals(List.of(), params(Map.of()).reqRawSpaceList("keys"));
    }
}
