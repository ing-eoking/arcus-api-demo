package com.jam2in.demo.loadgen;

import org.springframework.stereotype.Component;

/**
 * Builds string values of a requested byte size for generated load data.
 * ASCII printable characters are used so each character is exactly one byte
 * under the client's default (UTF-8) string transcoder.
 */
@Component
public class PayloadFactory {

    private static final char[] ALPHABET =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789".toCharArray();

    /** A repeatable payload of exactly {@code sizeBytes} ASCII characters. */
    public String of(int sizeBytes) {
        if (sizeBytes <= 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder(sizeBytes);
        for (int i = 0; i < sizeBytes; i++) {
            sb.append(ALPHABET[i % ALPHABET.length]);
        }
        return sb.toString();
    }
}
