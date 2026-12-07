package org.irkut.idea.diagnostics;

import org.junit.Test;
import java.util.concurrent.atomic.AtomicLong;
import static org.junit.Assert.*;

public final class IrkutRecentCacheTest {
    @Test public void expiresEvenIfAccessed() {
        var clock = new AtomicLong();
        var cache = new IrkutRecentCache<String, String>(2, 10, clock::get);
        cache.put("a", "one");
        clock.set(9);
        assertEquals("one", cache.get("a"));
        clock.set(10);
        assertNull(cache.get("a"));
    }

    @Test public void boundsAndEvictsLeastRecentlyUsed() {
        var cache = new IrkutRecentCache<String, Integer>(2, 10, () -> 0);
        cache.put("a", 1);
        cache.put("b", 2);
        assertEquals(Integer.valueOf(1), cache.get("a"));
        cache.put("c", 3);
        assertNull(cache.get("b"));
        assertEquals(Integer.valueOf(1), cache.get("a"));
        assertEquals(Integer.valueOf(3), cache.get("c"));
    }

    @Test public void replacementRefreshesLifetime() {
        var clock = new AtomicLong();
        var cache = new IrkutRecentCache<String, Integer>(1, 10, clock::get);
        cache.put("a", 1);
        clock.set(8);
        cache.put("a", 2);
        clock.set(11);
        assertEquals(Integer.valueOf(2), cache.get("a"));
        clock.set(18);
        assertNull(cache.get("a"));
    }
}
