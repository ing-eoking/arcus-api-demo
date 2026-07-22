package com.jam2in.demo.operation;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.spy.memcached.CASValue;
import net.spy.memcached.collection.BTreeElement;
import net.spy.memcached.collection.BTreeGetResult;
import net.spy.memcached.collection.ByteArrayBKey;
import net.spy.memcached.collection.CollectionAttributes;
import net.spy.memcached.collection.Element;
import net.spy.memcached.collection.SMGetElement;
import net.spy.memcached.ops.OperationStatus;

/** Converts arcus-java-client return values into JSON-friendly structures. */
public final class ResultRenderer {

    private ResultRenderer() {
    }

    public static Object render(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof String || v instanceof Number || v instanceof Boolean) {
            return v;
        }
        if (v instanceof byte[] bytes) {
            return bytes.length == 0 ? "(empty value)" : hex(bytes);
        }
        if (v instanceof ByteArrayBKey bkey) {
            return hex(bkey.getBytes());
        }
        if (v instanceof CASValue<?> cas) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("cas", cas.getCas());
            m.put("value", render(cas.getValue()));
            return m;
        }
        if (v instanceof Element<?> element) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("bkey", element.getStringBkey());
            if (element.getEFlag() != null) {
                m.put("eflag", hex(element.getEFlag()));
            }
            m.put("value", render(element.getValue()));
            return m;
        }
        if (v instanceof BTreeElement<?, ?> element) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("bkey", render(element.getBkey()));
            if (element.getEflag() != null) {
                m.put("eflag", hex(element.getEflag()));
            }
            m.put("value", render(element.getValue()));
            return m;
        }
        if (v instanceof SMGetElement<?> element) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("key", element.getKey());
            m.put("bkey", render(element.getBkeyObject() != null && element.getBkeyObject().isByteArray()
                    ? element.getByteBkey() : element.getBkey()));
            if (element.getEflag() != null) {
                m.put("eflag", hex(element.getEflag()));
            }
            m.put("value", render(element.getValue()));
            return m;
        }
        if (v instanceof BTreeGetResult<?, ?> result) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("elements", render(result.getElements()));
            if (result.getCollectionResponse() != null) {
                m.put("response", result.getCollectionResponse().getMessage());
            }
            return m;
        }
        if (v instanceof CollectionAttributes attrs) {
            return attrs.toString();
        }
        if (v instanceof OperationStatus status) {
            return (status.isSuccess() ? "OK" : "FAIL") + " (" + status.getMessage() + ")";
        }
        if (v instanceof Map<?, ?> map) {
            Map<String, Object> m = new LinkedHashMap<>();
            map.forEach((k, val) -> m.put(String.valueOf(render(k)), render(val)));
            return m;
        }
        if (v instanceof Collection<?> collection) {
            List<Object> list = new ArrayList<>(collection.size());
            collection.forEach(item -> list.add(render(item)));
            return list;
        }
        return String.valueOf(v);
    }

    private static String hex(byte[] bytes) {
        return "0x" + HexFormat.of().formatHex(bytes);
    }
}
