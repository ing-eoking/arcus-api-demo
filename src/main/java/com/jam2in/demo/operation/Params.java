package com.jam2in.demo.operation;

import java.io.UnsupportedEncodingException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Wraps raw form parameters and parses them into the types Arcus APIs require.
 * All parse failures throw {@link ParamException} naming the offending field.
 */
public class Params {

    private final Map<String, String> raw;
    private final Set<String> nullFields;

    public Params(Map<String, String> raw) {
        this(raw, Set.of());
    }

    public Params(Map<String, String> raw, Set<String> nullFields) {
        this.raw = raw;
        this.nullFields = nullFields;
    }

    /**
     * Splits companion "&lt;name&gt;__null" keys out of the submitted form: their mere
     * presence marks &lt;name&gt; as an explicit NULL, distinct from a blank ("") value.
     * The companion keys are removed from the raw map so they never surface as fields.
     */
    public static Params fromForm(Map<String, String> form) {
        Map<String, String> raw = new HashMap<>();
        Set<String> nullFields = new HashSet<>();
        for (Map.Entry<String, String> e : form.entrySet()) {
            String name = e.getKey();
            if (name.endsWith("__null")) {
                nullFields.add(name.substring(0, name.length() - "__null".length()));
            } else {
                raw.put(name, e.getValue());
            }
        }
        return new Params(raw, nullFields);
    }

    /** True when the user explicitly marked this field as NULL via its companion toggle. */
    public boolean isNull(String name) {
        return nullFields.contains(name);
    }

    public boolean has(String name) {
        String v = raw.get(name);
        return v != null && !v.isBlank();
    }

    /**
     * True when the field was submitted at all — even blank or space-only. Unlike
     * {@link #has}, this does not treat whitespace as absent, so a payload argument
     * ({@code value}, {@code mkey}, …) whose intended content is spaces still counts
     * as present and reaches Arcus verbatim.
     */
    public boolean present(String name) {
        return raw.get(name) != null || isNull(name);
    }

    public String reqString(String name) {
        if (!has(name)) {
            throw new ParamException("required parameter missing: '" + name + "'");
        }
        return raw.get(name).trim();
    }

    public String optString(String name, String def) {
        return has(name) ? raw.get(name).trim() : def;
    }

    /**
     * Key read verbatim with NO validation — this is a test tool, so blank /
     * space-only / empty keys are passed straight through and Arcus decides.
     * Unlike {@link #reqString}, the value is not trimmed or rejected. An absent
     * field is returned as "" (never {@code null}) so the client library reports
     * the error instead of the demo throwing a raw NullPointerException.
     */
    public String reqKey(String name) {
        return reqRaw(name);
    }

    /**
     * Payload argument (value, mkey, …) read verbatim — NO trim, NO blank
     * rejection — so it reaches Arcus exactly as typed. Like {@link #reqKey}, an
     * absent field returns "" (never {@code null}) so the client library reports
     * the error (e.g. empty mkey) instead of the demo throwing.
     */
    public String reqRaw(String name) {
        if (isNull(name)) {
            return null;
        }
        String v = raw.get(name);
        return v == null ? "" : v;
    }

    /**
     * Required payload argument read verbatim, but the field must actually be
     * present. Use for server-side strings (e.g. a flush prefix) where an absent
     * value must NOT silently become "" and hit the wrong target.
     */
    public String reqRawPresent(String name) {
        if (isNull(name)) {
            return null;
        }
        if (!present(name)) {
            throw new ParamException("required parameter missing: '" + name + "'");
        }
        return raw.get(name);
    }

    /**
     * Comma-separated payload list read verbatim: split on ',' only, keeping empty
     * segments and any surrounding spaces. No trim, no dropping, no rejection — the
     * client decides on blank / empty keys. An absent OR empty field yields an empty
     * list so the client reports it (e.g. "Key list is empty.").
     */
    public List<String> reqRawList(String name) {
        if (isNull(name)) {
            return null;
        }
        String v = raw.get(name);
        if (v == null || v.isEmpty()) {
            return List.of();
        }
        return List.of(v.split(",", -1));
    }

    public int reqInt(String name) {
        return parseInt(name, reqString(name));
    }

    public long reqLong(String name) {
        return parseLong(name, reqString(name));
    }

    public Integer optInt(String name, Integer def) {
        if (!has(name)) {
            return def;
        }
        return parseInt(name, raw.get(name).trim());
    }

    public Long optLong(String name, Long def) {
        if (!has(name)) {
            return def;
        }
        return parseLong(name, raw.get(name).trim());
    }

    public boolean optBoolean(String name, boolean def) {
        return has(name) ? Boolean.parseBoolean(raw.get(name).trim()) : def;
    }

    /** Hex string ("0x1F" or "1F") to byte[]; null when absent. */
    public byte[] optHex(String name) {
        if (!has(name)) {
            return null;
        }
        String s = raw.get(name).trim();
        if (s.startsWith("0x") || s.startsWith("0X")) {
            s = s.substring(2);
        }
        try {
            return HexFormat.of().parseHex(s);
        } catch (IllegalArgumentException e) {
            throw new ParamException("invalid hex for '" + name + "': " + raw.get(name).trim());
        }
    }

    /** bkey: "0x"-prefixed input becomes byte[], anything else must parse as long. */
    public Object reqBkey(String name) {
        String s = reqString(name);
        if (s.startsWith("0x") || s.startsWith("0X")) {
            return optHex(name);
        }
        return parseLong(name, s);
    }

    private int parseInt(String name, String v) {
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException e) {
            throw new ParamException("invalid int for '" + name + "': " + v);
        }
    }

    private long parseLong(String name, String v) {
        try {
            return Long.parseLong(v);
        } catch (NumberFormatException e) {
            throw new ParamException("invalid long for '" + name + "': " + v);
        }
    }
}
