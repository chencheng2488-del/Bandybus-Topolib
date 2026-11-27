package com.bandybus.topolib.graph;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EdgeAttrsTest {

    @Test
    void defaultIsNeutral() {
        EdgeAttrs attrs = EdgeAttrs.DEFAULT;
        assertEquals(0L, attrs.capacity);
        assertEquals(0L, attrs.rateLimit);
        assertEquals(0, attrs.latencyTicks);
        assertEquals(0, attrs.lossBasisPoints);
        assertEquals(0, attrs.priority);
        assertEquals(0, attrs.tier);
        assertEquals(false, attrs.auto);
        assertTrue(attrs.enabled);
    }

    @Test
    void helpersChangeOnlyOneField() {
        EdgeAttrs auto = EdgeAttrs.auto(true);
        assertTrue(auto.auto);
        assertTrue(auto.enabled);
        assertEquals(0L, auto.capacity);

        EdgeAttrs disabled = EdgeAttrs.enabled(false);
        assertEquals(false, disabled.enabled);
        assertEquals(false, disabled.auto);
    }

    @Test
    void rejectsNegativeNumbers() {
        assertThrows(IllegalArgumentException.class,
                () -> new EdgeAttrs(-1L, 0L, 0, 0, 0, 0, false, true));
        assertThrows(IllegalArgumentException.class,
                () -> new EdgeAttrs(0L, -1L, 0, 0, 0, 0, false, true));
        assertThrows(IllegalArgumentException.class,
                () -> new EdgeAttrs(0L, 0L, -1, 0, 0, 0, false, true));
        assertThrows(IllegalArgumentException.class,
                () -> new EdgeAttrs(0L, 0L, 0, -1, 0, 0, false, true));
        assertThrows(IllegalArgumentException.class,
                () -> new EdgeAttrs(0L, 0L, 0, 0, -1, 0, false, true));
        assertThrows(IllegalArgumentException.class,
                () -> new EdgeAttrs(0L, 0L, 0, 0, 0, -1, false, true));
    }

    @Test
    void rejectsLossAboveHundredPercent() {
        assertThrows(IllegalArgumentException.class,
                () -> new EdgeAttrs(0L, 0L, 0, 10001, 0, 0, false, true));
        // 恰好 100% 是允许的边界值
        EdgeAttrs full = new EdgeAttrs(0L, 0L, 0, 10000, 0, 0, false, true);
        assertEquals(10000, full.lossBasisPoints);
    }

    @Test
    void acceptsExtremeValuesAtBounds() {
        EdgeAttrs attrs = new EdgeAttrs(Long.MAX_VALUE, Long.MAX_VALUE,
                Integer.MAX_VALUE, 10000, Integer.MAX_VALUE, Integer.MAX_VALUE, true, true);
        assertEquals(Long.MAX_VALUE, attrs.capacity);
        assertEquals(Integer.MAX_VALUE, attrs.latencyTicks);
    }

    @Test
    void equalityAndHashCode() {
        EdgeAttrs a = new EdgeAttrs(1L, 2L, 3, 4, 5, 6, true, false);
        EdgeAttrs b = new EdgeAttrs(1L, 2L, 3, 4, 5, 6, true, false);
        EdgeAttrs c = new EdgeAttrs(1L, 2L, 3, 4, 5, 6, true, true);

        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, c);
        assertNotEquals(a, null);
        assertNotEquals(a, "not attrs");
        assertEquals(a, a);
    }

    @Test
    void toStringMentionsFields() {
        String text = EdgeAttrs.DEFAULT.toString();
        assertTrue(text.contains("capacity"));
        assertTrue(text.contains("enabled"));
    }
}
