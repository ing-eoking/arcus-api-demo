package com.jam2in.demo.operation;

import java.util.Date;
import java.util.HexFormat;

import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Turns a ({@code valueType}, {@code value}) form pair into the actual object stored in Arcus.
 * Scalars map to their Java wrapper types; BYTEARRAY and OTHERS arrive as JSON. OTHERS is any
 * JSON value deserialized to a plain object graph (LinkedHashMap / List / wrapper types, all
 * Serializable) so the default transcoder can Java-serialize it and get it back on read.
 * Uses Spring Boot's managed Jackson 3 {@link JsonMapper}.
 */
@Component
public class ValueCodec {

    private final JsonMapper mapper;

    public ValueCodec(JsonMapper mapper) {
        this.mapper = mapper;
    }

    /** Reads a required value ("value" field must be present). */
    public Object parse(Params p) {
        return parse(p, true);
    }

    /** Reads an optional value; returns null when "value" is absent. */
    public Object parseOptional(Params p) {
        return parse(p, false);
    }

    private Object parse(Params p, boolean required) {
        if (p.isNull("value")) {
            return null;
        }
        if (!p.present("value")) {
            if (required) {
                throw new ParamException("required parameter missing: 'value'");
            }
            return null;
        }
        // Read the value verbatim (no trim / no blank rejection). STRING is stored
        // exactly as typed; only the typed parsers below tolerate surrounding space.
        return convert(p.optString("valueType", "STRING").toUpperCase(), p.reqRaw("value"));
    }

    Object convert(String type, String raw) {
        return switch (type) {
            case "STRING" -> raw;
            case "INTEGER" -> parseInt(raw);
            case "LONG" -> parseLong(raw);
            case "BOOLEAN" -> parseBoolean(raw);
            case "DOUBLE" -> parseDouble(raw);
            case "DATE" -> new Date(parseLong(raw));
            case "BYTEARRAY" -> parseByteArray(raw);
            case "OTHERS" -> parseOthers(raw);
            default -> throw new ParamException("invalid valueType: " + type);
        };
    }

    /** Reads a hex string ("FE0E" or "0xFE0E", optional spaces) into bytes; rejects non-hex. */
    private byte[] parseByteArray(String raw) {
        String s = raw.trim();
        if (s.startsWith("0x") || s.startsWith("0X")) {
            s = s.substring(2);
        }
        s = s.replaceAll("\\s", "");
        try {
            return HexFormat.of().parseHex(s);
        } catch (IllegalArgumentException e) {
            throw new ParamException("invalid BYTEARRAY hex (예: FE0E, 짝수 자리): " + raw);
        }
    }

    /** Any JSON value -> plain object graph (LinkedHashMap / List / wrapper). */
    private Object parseOthers(String raw) {
        return readJson(raw, new TypeReference<Object>() { }, "OTHERS(JSON)");
    }

    private <T> T readJson(String raw, TypeReference<T> type, String what) {
        try {
            return mapper.readValue(raw, type);
        } catch (Exception e) {
            throw new ParamException("invalid " + what + " JSON: " + e.getMessage());
        }
    }

    // Typed values are stored as the parsed number/flag, so tolerating surrounding
    // whitespace here does not change the stored payload (unlike STRING, kept verbatim).
    private static int parseInt(String raw) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            throw new ParamException("invalid INTEGER value: " + raw);
        }
    }

    private static long parseLong(String raw) {
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            throw new ParamException("invalid LONG value: " + raw);
        }
    }

    private static double parseDouble(String raw) {
        try {
            return Double.parseDouble(raw.trim());
        } catch (NumberFormatException e) {
            throw new ParamException("invalid DOUBLE value: " + raw);
        }
    }

    private static boolean parseBoolean(String raw) {
        String s = raw.trim();
        if ("true".equalsIgnoreCase(s)) {
            return true;
        }
        if ("false".equalsIgnoreCase(s)) {
            return false;
        }
        throw new ParamException("invalid BOOLEAN value (true/false): " + raw);
    }
}
