package com.bandybus.topolib.api;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResourceStackTest {

    @Test
    void variantDistinguishesSameKey() {
        ResourceKey key = ResourceKey.of("minecraft", "diamond");
        ResourceStack plain = new ResourceStack(key, "", 1L);
        ResourceStack enchanted = new ResourceStack(key, "enchanted", 1L);
        assertFalse(plain.sameResource(enchanted));
        assertFalse(plain.equals(enchanted));
        assertTrue(plain.sameResource(new ResourceStack(key, "", 9L)));
    }

    @Test
    void rejectsNegativeAmount() {
        assertThrows(IllegalArgumentException.class,
                () -> new ResourceStack(ResourceKey.of("a", "b"), "", -1L));
    }

    @Test
    void withAmountKeepsIdentity() {
        ResourceStack stack = new ResourceStack(ResourceKey.of("a", "b"), "nbt", 5L);
        ResourceStack changed = stack.withAmount(7L);
        assertEquals(7L, changed.amount());
        assertEquals("nbt", changed.variant());
        assertTrue(stack.sameResource(changed));
    }

    @Test
    void nullVariantBecomesEmpty() {
        ResourceStack stack = new ResourceStack(ResourceKey.of("a", "b"), null, 1L);
        assertEquals("", stack.variant());
    }
}
