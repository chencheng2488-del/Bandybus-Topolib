package com.bandybus.topolib.api.screen;

import com.bandybus.topolib.api.LocalizedText;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NodeScreenSpecTest {

    @Test
    void emptySpecHasNoFields() {
        assertTrue(NodeScreenSpec.EMPTY.isEmpty());
        assertEquals(0, NodeScreenSpec.EMPTY.fields().size());
    }

    @Test
    void fieldsKeepDeclarationOrder() {
        NodeScreenSpec spec = NodeScreenSpec.builder()
                .field(FieldSpec.toggle("enabled", LocalizedText.literal("启用")))
                .field(FieldSpec.integer("rate", LocalizedText.literal("速率"), 0, 100))
                .build();
        assertEquals(2, spec.fields().size());
        assertEquals("enabled", spec.fields().get(0).key());
        assertEquals("rate", spec.fields().get(1).key());
        assertEquals(FieldSpec.Kind.INTEGER, spec.fields().get(1).kind());
        assertEquals(0, spec.fields().get(1).min());
        assertEquals(100, spec.fields().get(1).max());
    }

    @Test
    void duplicateKeyIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> NodeScreenSpec.builder()
                .field(FieldSpec.toggle("rate", LocalizedText.literal("a")))
                .field(FieldSpec.integer("rate", LocalizedText.literal("b"), 0, 1)));
    }

    @Test
    void integerRangeIsValidated() {
        assertThrows(IllegalArgumentException.class,
                () -> FieldSpec.integer("rate", LocalizedText.literal("速率"), 10, 1));
    }

    @Test
    void keysAndLabelsAreRequired() {
        assertThrows(IllegalArgumentException.class,
                () -> FieldSpec.toggle("", LocalizedText.literal("x")));
        assertThrows(NullPointerException.class, () -> FieldSpec.toggle(null, LocalizedText.literal("x")));
        assertThrows(NullPointerException.class, () -> FieldSpec.toggle("k", null));
    }

    @Test
    void immutableAfterBuild() {
        NodeScreenSpec.Builder builder = NodeScreenSpec.builder();
        builder.field(FieldSpec.toggle("a", LocalizedText.literal("A")));
        NodeScreenSpec spec = builder.build();
        builder.field(FieldSpec.toggle("b", LocalizedText.literal("B")));
        assertEquals(1, spec.fields().size(), "构造之后再加字段不能影响已建好的规格");
        assertThrows(UnsupportedOperationException.class,
                () -> spec.fields().add(FieldSpec.toggle("c", LocalizedText.literal("C"))));
    }

    @Test
    void tripleExpandsToThreeKeys() {
        FieldSpec range = FieldSpec.integerTriple("range", LocalizedText.literal("范围"), 0, 8);
        assertEquals(3, range.keys().size());
        assertEquals("rangeX", range.keys().get(0));
        assertEquals("rangeY", range.keys().get(1));
        assertEquals("rangeZ", range.keys().get(2));
        assertEquals(FieldSpec.Kind.INTEGER_TRIPLE, range.kind());
    }

    @Test
    void tripleCollidesWithIndividualKey() {
        assertThrows(IllegalArgumentException.class, () -> NodeScreenSpec.builder()
                .field(FieldSpec.integer("rangeX", LocalizedText.literal("x"), 0, 8))
                .field(FieldSpec.integerTriple("range", LocalizedText.literal("范围"), 0, 8)));
    }

    @Test
    void equalityIsByContent() {
        NodeScreenSpec first = NodeScreenSpec.builder()
                .field(FieldSpec.toggle("a", LocalizedText.literal("A"))).build();
        NodeScreenSpec second = NodeScreenSpec.builder()
                .field(FieldSpec.toggle("a", LocalizedText.literal("A"))).build();
        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
        assertFalse(first.isEmpty());
    }
}
