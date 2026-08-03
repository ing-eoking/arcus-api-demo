package com.jam2in.demo.operation;

import net.spy.memcached.collection.BTreeOrder;
import net.spy.memcached.collection.CollectionAttributes;
import net.spy.memcached.collection.CollectionOverflowAction;
import net.spy.memcached.collection.ElementFlagFilter;
import net.spy.memcached.collection.ElementFlagFilter.CompOperands;
import net.spy.memcached.collection.ElementFlagUpdate;
import net.spy.memcached.collection.ElementValueType;

/** Builds arcus-java-client value objects from form {@link Params}. */
public final class ArcusParams {

    private ArcusParams() {
    }

    /** Reads optional expireTime / maxCount / overflowAction / unreadable(or readable) fields. */
    public static CollectionAttributes attributes(Params p) {
        CollectionAttributes attrs = new CollectionAttributes();
        Integer expireTime = p.optInt("expireTime", null);
        if (expireTime != null) {
            attrs.setExpireTime(expireTime);
        }
        Long maxCount = p.optLong("maxCount", null);
        if (maxCount != null) {
            attrs.setMaxCount(maxCount);
        }
        if (p.has("overflowAction")) {
            attrs.setOverflowAction(overflowAction(p.reqString("overflowAction")));
        }
        // create/insert forms send an "unreadable" checkbox (checked => readable=false);
        // setattr still sends an explicit "readable" select (true/false/변경 없음).
        if (p.has("unreadable")) {
            attrs.setReadable(!p.optBoolean("unreadable", false));
        } else if (p.has("readable")) {
            attrs.setReadable(p.optBoolean("readable", true));
        }
        return attrs;
    }

    /** attributesForCreate: non-null only when createIfMissing=true. */
    public static CollectionAttributes attributesForCreate(Params p) {
        return p.optBoolean("createIfMissing", false) ? attributes(p) : null;
    }

    public static ElementValueType valueType(Params p) {
        String s = p.optString("valueType", "STRING").toUpperCase();
        return switch (s) {
            case "STRING" -> ElementValueType.STRING;
            case "LONG" -> ElementValueType.LONG;
            case "INTEGER" -> ElementValueType.INTEGER;
            case "BOOLEAN" -> ElementValueType.BOOLEAN;
            case "DATE" -> ElementValueType.DATE;
            case "BYTE" -> ElementValueType.BYTE;
            case "FLOAT" -> ElementValueType.FLOAT;
            case "DOUBLE" -> ElementValueType.DOUBLE;
            case "BYTEARRAY" -> ElementValueType.BYTEARRAY;
            case "OTHERS" -> ElementValueType.OTHERS;
            default -> throw new ParamException("invalid valueType: " + s);
        };
    }

    public static CollectionOverflowAction overflowAction(String s) {
        try {
            return CollectionOverflowAction.valueOf(s);
        } catch (IllegalArgumentException e) {
            throw new ParamException("invalid overflowAction: " + s);
        }
    }

    /** filterOperand + filterValue(hex) when present, otherwise DO_NOT_FILTER. */
    public static ElementFlagFilter filter(Params p) {
        if (!p.has("filterOperand") && !p.has("filterValue")) {
            return ElementFlagFilter.DO_NOT_FILTER;
        }
        String operand = p.reqString("filterOperand");
        byte[] value = p.optHex("filterValue");
        if (value == null) {
            throw new ParamException("required parameter missing: 'filterValue'");
        }
        CompOperands compOperand;
        try {
            compOperand = CompOperands.valueOf(operand);
        } catch (IllegalArgumentException e) {
            throw new ParamException("invalid filterOperand: " + operand);
        }
        return new ElementFlagFilter(compOperand, value);
    }

    /** eflag(hex) present → replace-flag update; absent → null (flag untouched). */
    public static ElementFlagUpdate flagUpdate(Params p) {
        byte[] eflag = p.optHex("eflag");
        return eflag == null ? null : new ElementFlagUpdate(eflag);
    }

    public static BTreeOrder order(Params p) {
        String s = p.optString("order", "ASC").toUpperCase();
        try {
            return BTreeOrder.valueOf(s);
        } catch (IllegalArgumentException e) {
            throw new ParamException("invalid order: " + s);
        }
    }

    /** smget uniqueness flag: "UNIQUE" -> true, "DUPLICATE" (default) -> false. */
    public static boolean smgetUnique(Params p) {
        String s = p.optString("smgetMode", "DUPLICATE").toUpperCase();
        return switch (s) {
            case "DUPLICATE" -> false;
            case "UNIQUE" -> true;
            default -> throw new ParamException("invalid smgetMode: " + s);
        };
    }
}
