package com.jam2in.demo.loadgen;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PayloadFactoryTest {

    private final PayloadFactory factory = new PayloadFactory();

    @Test
    void producesExactByteSize() {
        String v = factory.of(1024);
        assertEquals(1024, v.length());
        assertEquals(1024, v.getBytes(StandardCharsets.UTF_8).length);
    }

    @Test
    void zeroOrNegativeSizeYieldsEmpty() {
        assertEquals("", factory.of(0));
        assertEquals("", factory.of(-5));
    }

    @Test
    void usesAsciiPrintableCharacters() {
        for (byte b : factory.of(200).getBytes(StandardCharsets.UTF_8)) {
            assertEquals(1, String.valueOf((char) b).getBytes(StandardCharsets.UTF_8).length);
        }
    }
}
