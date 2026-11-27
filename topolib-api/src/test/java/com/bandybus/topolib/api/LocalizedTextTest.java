package com.bandybus.topolib.api;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalizedTextTest {

    @Test
    void translatableKeepsKeyAndArgs() {
        LocalizedText text = LocalizedText.translatable("topolib.link.ok", "a", Integer.valueOf(3));
        assertEquals("topolib.link.ok", text.key());
        assertFalse(text.isLiteral());
        assertEquals(2, text.argumentCount());
        assertEquals("a", text.argument(0));
        assertEquals(Integer.valueOf(3), text.argument(1));
    }

    @Test
    void literalStoresRawText() {
        LocalizedText text = LocalizedText.literal("hello");
        assertEquals("hello", text.key());
        assertTrue(text.isLiteral());
        assertEquals(0, text.argumentCount());
        assertEquals("hello", text.toString());
    }

    @Test
    void rejectsEmptyKey() {
        assertThrows(IllegalArgumentException.class, () -> LocalizedText.translatable(""));
        assertThrows(NullPointerException.class, () -> LocalizedText.translatable(null));
        assertThrows(NullPointerException.class, () -> LocalizedText.literal(null));
    }

    @Test
    void rejectsDisallowedArgumentTypes() {
        assertThrows(IllegalArgumentException.class,
                () -> LocalizedText.translatable("k", new Object()));
        assertThrows(IllegalArgumentException.class,
                () -> LocalizedText.translatable("k", Boolean.TRUE));
        assertThrows(NullPointerException.class,
                () -> LocalizedText.translatable("k", new Object[]{null}));
    }

    @Test
    void allowsNestedLocalizedText() {
        LocalizedText inner = LocalizedText.literal("inner");
        LocalizedText outer = LocalizedText.translatable("k", inner);
        assertEquals(inner, outer.argument(0));
    }

    @Test
    void argumentsAreDefensiveCopies() {
        Object[] source = new Object[]{"a"};
        LocalizedText text = LocalizedText.translatable("k", source);
        source[0] = "changed";
        assertEquals("a", text.argument(0));

        Object[] read = text.arguments();
        read[0] = "changed";
        assertEquals("a", text.argument(0));
    }

    @Test
    void argumentOutOfRangeThrows() {
        LocalizedText text = LocalizedText.translatable("k", "a");
        assertThrows(IndexOutOfBoundsException.class, () -> text.argument(1));
        assertThrows(IndexOutOfBoundsException.class, () -> text.argument(-1));
    }

    @Test
    void equalityConsidersKeyArgsAndLiteralFlag() {
        assertEquals(LocalizedText.translatable("k", "a"),
                LocalizedText.translatable("k", "a"));
        assertEquals(LocalizedText.translatable("k", "a").hashCode(),
                LocalizedText.translatable("k", "a").hashCode());
        assertNotEquals(LocalizedText.translatable("k", "a"),
                LocalizedText.translatable("k", "b"));
        assertNotEquals(LocalizedText.translatable("k"), LocalizedText.literal("k"));
    }
}
