package org.irkut.idea.diagnostics;

import java.util.LinkedHashMap;
import java.util.Objects;
import java.util.function.LongSupplier;

final class IrkutRecentCache<K, V> {
    private record Entry<V>(V value, long created) {}
    private final int limit;
    private final long ttlNanos;
    private final LongSupplier clock;
    private final LinkedHashMap<K, Entry<V>> values = new LinkedHashMap<>(16, 0.75f, true);

    IrkutRecentCache(int limit, long ttlNanos, LongSupplier clock) {
        if (limit <= 0 || ttlNanos <= 0) throw new IllegalArgumentException();
        this.limit = limit;
        this.ttlNanos = ttlNanos;
        this.clock = Objects.requireNonNull(clock);
    }

    synchronized V get(K key) {
        var entry = values.get(key);
        if (entry == null) return null;
        if (clock.getAsLong() - entry.created() >= ttlNanos) {
            values.remove(key);
            return null;
        }
        return entry.value();
    }

    synchronized void put(K key, V value) {
        long now = clock.getAsLong();
        values.entrySet().removeIf(entry -> now - entry.getValue().created() >= ttlNanos);
        values.put(Objects.requireNonNull(key), new Entry<>(Objects.requireNonNull(value), now));
        while (values.size() > limit) values.pollFirstEntry();
    }
}
