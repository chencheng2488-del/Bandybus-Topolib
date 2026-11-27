package com.bandybus.topolib.api;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TypeIdTest {

    @Test
    void acceptsNormalIds() {
        TypeId id = TypeId.of("botania", "mana_pool");
        assertEquals("botania", id.namespace());
        assertEquals("mana_pool", id.path());
        assertEquals("botania:mana_pool", id.toString());
    }

    @Test
    void acceptsDotsSlashesAndDashes() {
        TypeId.of("infwhat_ars", "grid/source-node");
        TypeId.of("a.b-c_1", "x/y.z");
    }

    @Test
    void rejectsUnsafeCharacters() {
        assertThrows(IllegalArgumentException.class, () -> TypeId.of("Botania", "mana"));
        assertThrows(IllegalArgumentException.class, () -> TypeId.of("botania", "Mana Pool"));
        assertThrows(IllegalArgumentException.class, () -> TypeId.of("botania", "mana$"));
        assertThrows(IllegalArgumentException.class, () -> TypeId.of("", "mana"));
        assertThrows(IllegalArgumentException.class, () -> TypeId.of("botania", ""));
    }

    @Test
    void rejectsNulls() {
        assertThrows(NullPointerException.class, () -> TypeId.of(null, "mana"));
        assertThrows(NullPointerException.class, () -> TypeId.of("botania", null));
    }

    @Test
    void rejectsOverlongIds() {
        StringBuilder longPath = new StringBuilder();
        for (int i = 0; i < 300; i++) {
            longPath.append('a');
        }
        assertThrows(IllegalArgumentException.class, () -> TypeId.of("botania", longPath.toString()));
    }

    @Test
    void parsesAndRejectsMalformedText() {
        assertEquals(TypeId.of("botania", "mana"), TypeId.parse("botania:mana"));
        assertThrows(IllegalArgumentException.class, () -> TypeId.parse("botaniamana"));
        assertThrows(IllegalArgumentException.class, () -> TypeId.parse("a:b:c"));
        assertThrows(IllegalArgumentException.class, () -> TypeId.parse(":mana"));
        assertThrows(NullPointerException.class, () -> TypeId.parse(null));
    }

    @Test
    void equalityAndOrdering() {
        assertEquals(TypeId.of("a", "b"), TypeId.of("a", "b"));
        assertEquals(TypeId.of("a", "b").hashCode(), TypeId.of("a", "b").hashCode());
        assertNotEquals(TypeId.of("a", "b"), TypeId.of("a", "c"));
        assertNotEquals(TypeId.of("a", "b"), "a:b");

        assertTrue(TypeId.of("a", "z").compareTo(TypeId.of("b", "a")) < 0);
        assertTrue(TypeId.of("a", "a").compareTo(TypeId.of("a", "b")) < 0);
        assertEquals(0, TypeId.of("a", "b").compareTo(TypeId.of("a", "b")));
    }
}
