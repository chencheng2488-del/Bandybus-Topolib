package com.bandybus.topolib.mc.convert;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.TypeId;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraft.world.server.ServerWorld;

/** 1.16.5 的 MC 值类型转换。 */
public final class Converters {

    private static final String DEFAULT_NAMESPACE = "minecraft";

    private Converters() {
    }

    public static TypeId of(ResourceLocation location) {
        if (location == null) {
            throw new NullPointerException("location 不能为 null");
        }
        return TypeId.of(location.getNamespace(), location.getPath());
    }

    public static ResourceLocation to(TypeId id) {
        if (id == null) {
            throw new NullPointerException("id 不能为 null");
        }
        return new ResourceLocation(id.toString());
    }

    public static NodePos of(ResourceLocation dimension, BlockPos pos) {
        if (dimension == null) {
            throw new NullPointerException("dimension 不能为 null");
        }
        if (pos == null) {
            throw new NullPointerException("pos 不能为 null");
        }
        return new NodePos(of(dimension), pos.getX(), pos.getY(), pos.getZ());
    }

    public static NodePos of(ServerWorld world, BlockPos pos) {
        if (world == null) {
            throw new NullPointerException("world 不能为 null");
        }
        return of(world.dimension().location(), pos);
    }

    public static BlockPos blockPosOf(NodePos pos) {
        if (pos == null) {
            throw new NullPointerException("pos 不能为 null");
        }
        return new BlockPos(pos.x(), pos.y(), pos.z());
    }

    public static TypeId dimensionOf(ServerWorld world) {
        if (world == null) {
            throw new NullPointerException("world 不能为 null");
        }
        return of(world.dimension().location());
    }

    public static ITextComponent to(LocalizedText text) {
        if (text == null) {
            throw new NullPointerException("text 不能为 null");
        }
        if (text.isLiteral() || text.argumentCount() == 0) {
            return text.isLiteral()
                    ? new StringTextComponent(text.key())
                    : new TranslationTextComponent(text.key());
        }
        Object[] args = text.arguments();
        Object[] converted = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            Object argument = args[i];
            converted[i] = argument instanceof LocalizedText
                    ? to((LocalizedText) argument) : argument;
        }
        return new TranslationTextComponent(text.key(), converted);
    }

    public static LocalizedText of(ITextComponent component) {
        if (component == null) {
            throw new NullPointerException("component 不能为 null");
        }
        if (component instanceof TranslationTextComponent) {
            TranslationTextComponent translation = (TranslationTextComponent) component;
            Object[] args = translation.getArgs();
            Object[] converted = new Object[args.length];
            for (int i = 0; i < args.length; i++) {
                Object argument = args[i];
                if (argument instanceof ITextComponent) {
                    converted[i] = of((ITextComponent) argument);
                } else if (argument instanceof String || argument instanceof Number) {
                    converted[i] = argument;
                } else {
                    converted[i] = String.valueOf(argument);
                }
            }
            return LocalizedText.translatable(translation.getKey(), converted);
        }
        return LocalizedText.literal(component.getString());
    }

    public static TypeId minecraft(String path) {
        return TypeId.of(DEFAULT_NAMESPACE, path);
    }
}
