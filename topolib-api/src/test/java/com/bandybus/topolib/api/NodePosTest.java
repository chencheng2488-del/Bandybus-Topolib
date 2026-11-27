package com.bandybus.topolib.api;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NodePosTest {

    private static final TypeId OVERWORLD = TypeId.of("minecraft", "overworld");
    private static final TypeId NETHER = TypeId.of("minecraft", "the_nether");

    @Test
    void storesCoordinates() {
        NodePos pos = new NodePos(OVERWORLD, 1, -2, 3);
        assertEquals(OVERWORLD, pos.dimension());
        assertEquals(1, pos.x());
        assertEquals(-2, pos.y());
        assertEquals(3, pos.z());
    }

    @Test
    void rejectsNullDimension() {
        assertThrows(NullPointerException.class, () -> new NodePos(null, 0, 0, 0));
    }

    @Test
    void equalityIncludesDimension() {
        assertEquals(new NodePos(OVERWORLD, 1, 2, 3), new NodePos(OVERWORLD, 1, 2, 3));
        assertEquals(new NodePos(OVERWORLD, 1, 2, 3).hashCode(),
                new NodePos(OVERWORLD, 1, 2, 3).hashCode());
        assertNotEquals(new NodePos(OVERWORLD, 1, 2, 3), new NodePos(NETHER, 1, 2, 3));
        assertNotEquals(new NodePos(OVERWORLD, 1, 2, 3), new NodePos(OVERWORLD, 1, 2, 4));
    }

    @Test
    void ordersByDimensionThenCoordinates() {
        assertTrue(new NodePos(NETHER, 0, 0, 0).compareTo(new NodePos(OVERWORLD, 0, 0, 0)) > 0);
        assertTrue(new NodePos(OVERWORLD, 0, 0, 0).compareTo(new NodePos(OVERWORLD, 1, 0, 0)) < 0);
        assertTrue(new NodePos(OVERWORLD, 0, 0, 0).compareTo(new NodePos(OVERWORLD, 0, 1, 0)) < 0);
        assertTrue(new NodePos(OVERWORLD, 0, 0, 0).compareTo(new NodePos(OVERWORLD, 0, 0, 1)) < 0);
        assertEquals(0, new NodePos(OVERWORLD, 0, 0, 0).compareTo(new NodePos(OVERWORLD, 0, 0, 0)));
    }

    @Test
    void offsetKeepsDimensionParameter() {
        NodePos base = new NodePos(OVERWORLD, 5, 6, 7);
        assertEquals(new NodePos(NETHER, 6, 8, 10), base.offset(NETHER, 1, 2, 3));
        assertEquals(new NodePos(OVERWORLD, 4, 6, 7), base.offset(OVERWORLD, -1, 0, 0));
    }

    @Test
    void handlesExtremeCoordinates() {
        NodePos pos = new NodePos(OVERWORLD, Integer.MIN_VALUE, Integer.MAX_VALUE, 0);
        assertEquals(Integer.MIN_VALUE, pos.x());
        assertEquals(Integer.MAX_VALUE, pos.y());
    }

    @Test
    void toStringMentionsEverything() {
        String text = new NodePos(OVERWORLD, 1, 2, 3).toString();
        assertTrue(text.contains("minecraft:overworld"));
        assertTrue(text.contains("1,2,3"));
    }
}
