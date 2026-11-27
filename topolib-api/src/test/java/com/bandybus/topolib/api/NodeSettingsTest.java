package com.bandybus.topolib.api;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NodeSettingsTest {

    @Test
    void defaultsAreUnsetAndEnabled() {
        NodeSettings settings = NodeSettings.DEFAULT;
        assertEquals(NodeSettings.UNSET, settings.rate());
        assertFalse(settings.hasRate());
        assertFalse(settings.hasRange());
        assertTrue(settings.enabled());
        assertFalse(settings.showRange());
        assertEquals(0, settings.offsetX());
    }

    @Test
    void rejectsValuesBelowUnset() {
        assertThrows(IllegalArgumentException.class,
                () -> new NodeSettings(-2, -1, -1, -1, 0, 0, 0, false, true));
        assertThrows(IllegalArgumentException.class,
                () -> new NodeSettings(-1, -2, -1, -1, 0, 0, 0, false, true));
        assertThrows(IllegalArgumentException.class,
                () -> new NodeSettings(-1, -1, -2, -1, 0, 0, 0, false, true));
        assertThrows(IllegalArgumentException.class,
                () -> new NodeSettings(-1, -1, -1, -2, 0, 0, 0, false, true));
    }

    @Test
    void allowsZeroAndUnsetAsDistinctValues() {
        NodeSettings zero = NodeSettings.DEFAULT.withRate(0);
        assertEquals(0, zero.rate());
        assertTrue(zero.hasRate());
        assertEquals(0, zero.effectiveRate(100));

        NodeSettings unset = NodeSettings.DEFAULT;
        assertFalse(unset.hasRate());
        assertEquals(100, unset.effectiveRate(100));
    }

    @Test
    void withMethodsDoNotMutate() {
        NodeSettings base = NodeSettings.DEFAULT;
        NodeSettings changed = base.withRate(10).withRange(1, 2, 3).withOffset(-1, 0, 1)
                .withShowRange(true).withEnabled(false);

        assertEquals(NodeSettings.UNSET, base.rate(), "原对象不能被修改");
        assertEquals(10, changed.rate());
        assertEquals(1, changed.rangeX());
        assertEquals(3, changed.rangeZ());
        assertEquals(-1, changed.offsetX());
        assertTrue(changed.showRange());
        assertFalse(changed.enabled());
    }

    @Test
    void roundTripsThroughDataView() {
        NodeSettings original = new NodeSettings(17, 4, 5, 6, -7, 8, -9, true, false);
        DataView view = new MemoryDataView();
        original.writeTo(view);
        assertEquals(original, NodeSettings.readFrom(view));
    }

    @Test
    void missingFieldsFallBackToDefaults() {
        DataView view = new MemoryDataView();
        view.putInt("rate", 9);
        NodeSettings settings = NodeSettings.readFrom(view);
        assertEquals(9, settings.rate());
        assertEquals(NodeSettings.DEFAULT.rangeX(), settings.rangeX());
        assertTrue(settings.enabled());
    }

    @Test
    void codecRejectsWrongTypes() {
        DataView view = new MemoryDataView();
        view.putString("rate", "not a number");
        assertThrows(IllegalStateException.class, () -> NodeSettings.readFrom(view));
    }

    @Test
    void equalityAndHashCode() {
        NodeSettings a = new NodeSettings(1, 2, 3, 4, 5, 6, 7, true, false);
        NodeSettings b = new NodeSettings(1, 2, 3, 4, 5, 6, 7, true, false);
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, a.withRate(2));
    }
}
