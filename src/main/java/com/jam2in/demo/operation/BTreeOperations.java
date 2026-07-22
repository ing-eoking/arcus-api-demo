package com.jam2in.demo.operation;

import java.util.List;
import java.util.concurrent.Future;

import net.spy.memcached.ArcusClientPool;
import net.spy.memcached.collection.BTreeOrder;
import net.spy.memcached.collection.CollectionAttributes;
import net.spy.memcached.collection.ElementFlagFilter;
import net.spy.memcached.collection.ElementFlagUpdate;
import org.springframework.stereotype.Service;

@Service
public class BTreeOperations {

    private final OperationRunner runner;
    private final ValueCodec valueCodec;

    public BTreeOperations(OperationRunner runner, ValueCodec valueCodec) {
        this.runner = runner;
        this.valueCodec = valueCodec;
    }

    public OperationResult execute(ArcusClientPool pool, String op, Params p) {
        return switch (op) {
            case "asyncBopCreate" -> runner.run(op, p, () ->
                    pool.asyncBopCreate(p.reqKey("key"), ArcusParams.valueType(p), ArcusParams.attributes(p)));
            case "asyncBopInsert" -> runner.run(op, p, () -> store(pool, p, StoreKind.INSERT));
            case "asyncBopUpsert" -> runner.run(op, p, () -> store(pool, p, StoreKind.UPSERT));
            case "asyncBopInsertAndGetTrimmed" ->
                    runner.run(op, p, () -> store(pool, p, StoreKind.INSERT_AND_GET_TRIMMED));
            case "asyncBopUpsertAndGetTrimmed" ->
                    runner.run(op, p, () -> store(pool, p, StoreKind.UPSERT_AND_GET_TRIMMED));
            case "asyncBopUpdate" -> runner.run(op, p, () -> {
                String key = p.reqKey("key");
                Object bkey = p.reqBkey("bkey");
                ElementFlagUpdate update = ArcusParams.flagUpdate(p);
                Object value = valueCodec.parseOptional(p);
                return bkey instanceof byte[] b ? pool.asyncBopUpdate(key, b, update, value)
                                                : pool.asyncBopUpdate(key, (Long) bkey, update, value);
            });
            case "asyncBopIncr" -> incrDecr(pool, op, p, true);
            case "asyncBopDecr" -> incrDecr(pool, op, p, false);
            case "asyncBopGet" -> runner.run(op, p, () -> {
                String key = p.reqKey("key");
                ElementFlagFilter filter = ArcusParams.filter(p);
                boolean withDelete = p.optBoolean("withDelete", false);
                boolean dropIfEmpty = p.optBoolean("dropIfEmpty", false);
                if (p.has("bkey")) {
                    Object bkey = p.reqBkey("bkey");
                    return bkey instanceof byte[] b
                            ? pool.asyncBopGet(key, b, filter, withDelete, dropIfEmpty)
                            : pool.asyncBopGet(key, (Long) bkey, filter, withDelete, dropIfEmpty);
                }
                BkeyRange range = range(p);
                int offset = p.optInt("offset", 0);
                int count = p.optInt("count", 50);
                return range.isByteArray()
                        ? pool.asyncBopGet(key, range.fromBytes(), range.toBytes(), filter, offset, count,
                                withDelete, dropIfEmpty)
                        : pool.asyncBopGet(key, range.fromLong(), range.toLong(), filter, offset, count,
                                withDelete, dropIfEmpty);
            });
            case "asyncBopGetItemCount" -> runner.run(op, p, () -> {
                String key = p.reqKey("key");
                BkeyRange range = range(p);
                ElementFlagFilter filter = ArcusParams.filter(p);
                return range.isByteArray()
                        ? pool.asyncBopGetItemCount(key, range.fromBytes(), range.toBytes(), filter)
                        : pool.asyncBopGetItemCount(key, range.fromLong(), range.toLong(), filter);
            });
            case "asyncBopGetBulk" -> runner.run(op, p, () -> {
                List<String> keys = p.reqRawList("keys");
                BkeyRange range = range(p);
                ElementFlagFilter filter = ArcusParams.filter(p);
                int offset = p.optInt("offset", 0);
                int count = p.optInt("count", 50);
                return range.isByteArray()
                        ? pool.asyncBopGetBulk(keys, range.fromBytes(), range.toBytes(), filter, offset, count)
                        : pool.asyncBopGetBulk(keys, range.fromLong(), range.toLong(), filter, offset, count);
            });
            case "asyncBopSortMergeGet" -> runner.run(op, p, () -> {
                List<String> keys = p.reqRawList("keys");
                BkeyRange range = range(p);
                ElementFlagFilter filter = ArcusParams.filter(p);
                int count = p.optInt("count", 50);
                return range.isByteArray()
                        ? pool.asyncBopSortMergeGet(keys, range.fromBytes(), range.toBytes(), filter, count,
                                ArcusParams.smgetUnique(p))
                        : pool.asyncBopSortMergeGet(keys, range.fromLong(), range.toLong(), filter, count,
                                ArcusParams.smgetUnique(p));
            });
            case "asyncBopFindPosition" -> runner.run(op, p, () -> {
                String key = p.reqKey("key");
                Object bkey = p.reqBkey("bkey");
                BTreeOrder order = ArcusParams.order(p);
                return bkey instanceof byte[] b ? pool.asyncBopFindPosition(key, b, order)
                                                : pool.asyncBopFindPosition(key, (Long) bkey, order);
            });
            case "asyncBopGetByPosition" -> runner.run(op, p, () -> {
                String key = p.reqKey("key");
                BTreeOrder order = ArcusParams.order(p);
                int pos = p.reqInt("position");
                Integer to = p.optInt("to", null);
                return to != null ? pool.asyncBopGetByPosition(key, order, pos, to)
                                  : pool.asyncBopGetByPosition(key, order, pos);
            });
            case "asyncBopFindPositionWithGet" -> runner.run(op, p, () -> {
                String key = p.reqKey("key");
                Object bkey = p.reqBkey("bkey");
                BTreeOrder order = ArcusParams.order(p);
                int count = p.optInt("count", 10);
                return bkey instanceof byte[] b ? pool.asyncBopFindPositionWithGet(key, b, order, count)
                                                : pool.asyncBopFindPositionWithGet(key, (Long) bkey, order, count);
            });
            case "asyncBopDelete" -> runner.run(op, p, () -> {
                String key = p.reqKey("key");
                ElementFlagFilter filter = ArcusParams.filter(p);
                boolean dropIfEmpty = p.optBoolean("dropIfEmpty", false);
                if (p.has("bkey")) {
                    Object bkey = p.reqBkey("bkey");
                    return bkey instanceof byte[] b
                            ? pool.asyncBopDelete(key, b, filter, dropIfEmpty)
                            : pool.asyncBopDelete(key, (Long) bkey, filter, dropIfEmpty);
                }
                BkeyRange range = range(p);
                int count = p.optInt("count", 0);
                return range.isByteArray()
                        ? pool.asyncBopDelete(key, range.fromBytes(), range.toBytes(), filter, count, dropIfEmpty)
                        : pool.asyncBopDelete(key, range.fromLong(), range.toLong(), filter, count, dropIfEmpty);
            });
            default -> OperationResult.fail(op, "unknown b+tree operation: " + op, 0);
        };
    }

    private enum StoreKind { INSERT, UPSERT, INSERT_AND_GET_TRIMMED, UPSERT_AND_GET_TRIMMED }

    private Future<?> store(ArcusClientPool pool, Params p, StoreKind kind) {
        String key = p.reqKey("key");
        Object bkey = p.reqBkey("bkey");
        byte[] eflag = p.optHex("eflag");
        Object value = valueCodec.parse(p);
        CollectionAttributes attrs = ArcusParams.attributesForCreate(p);
        if (bkey instanceof byte[] b) {
            return switch (kind) {
                case INSERT -> pool.asyncBopInsert(key, b, eflag, value, attrs);
                case UPSERT -> pool.asyncBopUpsert(key, b, eflag, value, attrs);
                case INSERT_AND_GET_TRIMMED -> pool.asyncBopInsertAndGetTrimmed(key, b, eflag, value, attrs);
                case UPSERT_AND_GET_TRIMMED -> pool.asyncBopUpsertAndGetTrimmed(key, b, eflag, value, attrs);
            };
        }
        long longBkey = (Long) bkey;
        return switch (kind) {
            case INSERT -> pool.asyncBopInsert(key, longBkey, eflag, value, attrs);
            case UPSERT -> pool.asyncBopUpsert(key, longBkey, eflag, value, attrs);
            case INSERT_AND_GET_TRIMMED -> pool.asyncBopInsertAndGetTrimmed(key, longBkey, eflag, value, attrs);
            case UPSERT_AND_GET_TRIMMED -> pool.asyncBopUpsertAndGetTrimmed(key, longBkey, eflag, value, attrs);
        };
    }

    private OperationResult incrDecr(ArcusClientPool pool, String op, Params p, boolean incr) {
        return runner.run(op, p, () -> {
            String key = p.reqKey("key");
            Object bkey = p.reqBkey("bkey");
            int by = p.reqInt("by");
            Long initial = p.optLong("initial", null);
            byte[] eflag = p.optHex("eflag");
            if (bkey instanceof byte[] b) {
                if (initial != null) {
                    return incr ? pool.asyncBopIncr(key, b, by, initial, eflag)
                                : pool.asyncBopDecr(key, b, by, initial, eflag);
                }
                return incr ? pool.asyncBopIncr(key, b, by) : pool.asyncBopDecr(key, b, by);
            }
            long longBkey = (Long) bkey;
            if (initial != null) {
                return incr ? pool.asyncBopIncr(key, longBkey, by, initial, eflag)
                            : pool.asyncBopDecr(key, longBkey, by, initial, eflag);
            }
            return incr ? pool.asyncBopIncr(key, longBkey, by) : pool.asyncBopDecr(key, longBkey, by);
        });
    }

    /** from/to bkey pair; both must be the same kind (long or 0x-prefixed hex). */
    private BkeyRange range(Params p) {
        Object from = p.reqBkey("from");
        Object to = p.reqBkey("to");
        if (from instanceof byte[] != to instanceof byte[]) {
            throw new ParamException("'from' and 'to' must both be long or both be 0x-prefixed hex");
        }
        return new BkeyRange(from, to);
    }

    private record BkeyRange(Object from, Object to) {
        boolean isByteArray() {
            return from instanceof byte[];
        }

        byte[] fromBytes() {
            return (byte[]) from;
        }

        byte[] toBytes() {
            return (byte[]) to;
        }

        long fromLong() {
            return (Long) from;
        }

        long toLong() {
            return (Long) to;
        }
    }
}
