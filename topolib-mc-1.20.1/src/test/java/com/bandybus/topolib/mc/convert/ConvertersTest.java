package com.bandybus.topolib.mc.convert;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.TypeId;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConvertersTest {

    @Test
    void typeIdRoundTrips() {
        TypeId id = TypeId.of("botania", "mana_pool");
        ResourceLocation location = Converters.to(id);
        assertEquals("botania", location.getNamespace());
        assertEquals("mana_pool", location.getPath());
        assertEquals(id, Converters.of(location));
    }

    @Test
    void typeIdWithUnusualButLegalCharactersRoundTrips() {
        TypeId id = TypeId.of("a.b-c_1", "x/y.z");
        assertEquals(id, Converters.of(Converters.to(id)));
    }

    @Test
    void nodePosRoundTrips() {
        NodePos pos = new NodePos(TypeId.of("minecraft", "overworld"), 1, -2, 3);
        BlockPos blockPos = Converters.blockPosOf(pos);
        assertEquals(1, blockPos.getX());
        assertEquals(-2, blockPos.getY());
        assertEquals(3, blockPos.getZ());

        ResourceLocation dimension = ResourceLocation.tryParse("minecraft:overworld");
        assertEquals(pos, Converters.of(dimension, blockPos));
    }

    @Test
    void literalTextRoundTrips() {
        LocalizedText text = LocalizedText.literal("hello");
        Component component = Converters.to(text);
        assertEquals("hello", component.getString());
        assertEquals(text, Converters.of(component));
    }

    @Test
    void translatableTextRoundTrips() {
        LocalizedText text = LocalizedText.translatable("topolib.link.ok", "a", Integer.valueOf(3));
        Component component = Converters.to(text);
        assertEquals("topolib.link.ok", Converters.of(component).key());
        LocalizedText back = Converters.of(component);
        assertEquals(2, back.argumentCount());
        assertEquals("a", back.argument(0));
    }

    @Test
    void nestedTextRoundTrips() {
        LocalizedText inner = LocalizedText.literal("inner");
        LocalizedText outer = LocalizedText.translatable("k", inner);
        LocalizedText back = Converters.of(Converters.to(outer));
        assertEquals("k", back.key());
        assertTrue(back.argument(0) instanceof LocalizedText);
        assertEquals(inner, back.argument(0));
    }

    @Test
    void styledComponentDegradesToLiteral() {
        Component styled = Component.literal("plain").withStyle(style -> style.withBold(true));
        LocalizedText text = Converters.of(styled);
        assertTrue(text.isLiteral(), "库的文本类型不承载样式，应退化为字面量");
        assertEquals("plain", text.key());
    }

    @Test
    void emptyTranslatableKeepsKey() {
        LocalizedText text = LocalizedText.translatable("only.key");
        LocalizedText back = Converters.of(Converters.to(text));
        assertTrue(back.key().equals("only.key"));
        assertEquals(0, back.argumentCount());
    }

    @Test
    void nullsAreRejected() {
        assertThrows(NullPointerException.class, () -> Converters.of((ResourceLocation) null));
        assertThrows(NullPointerException.class, () -> Converters.to((TypeId) null));
        assertThrows(NullPointerException.class, () -> Converters.blockPosOf(null));
        assertThrows(NullPointerException.class, () -> Converters.to((LocalizedText) null));
        assertThrows(NullPointerException.class, () -> Converters.of((Component) null));
    }

    @Test
    void minecraftHelperUsesDefaultNamespace() {
        assertEquals(TypeId.of("minecraft", "stone"), Converters.minecraft("stone"));
    }
}
