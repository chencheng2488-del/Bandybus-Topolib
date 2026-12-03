package com.bandybus.topolib.mc.convert;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.TypeId;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.text.Text;
import net.minecraft.text.LiteralText;
import net.minecraft.text.TranslatableText;
import net.minecraft.server.world.ServerWorld;

/** 1.16.5 的 MC 值类型转换。 */
public final class Converters {

    private static final String DEFAULT_NAMESPACE = "minecraft";

    private Converters() {
    }

    public static TypeId of(Identifier location) {
        if (location == null) {
            throw new NullPointerException("location 不能为 null");
        }
        return TypeId.of(location.getNamespace(), location.getPath());
    }

    public static Identifier to(TypeId id) {
        if (id == null) {
            throw new NullPointerException("id 不能为 null");
        }
        return new Identifier(id.toString());
    }

    public static NodePos of(Identifier dimension, BlockPos pos) {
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
        return of(world.getRegistryKey().getValue(), pos);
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
        return of(world.getRegistryKey().getValue());
    }

    public static Text to(LocalizedText text) {
        if (text == null) {
            throw new NullPointerException("text 不能为 null");
        }
        if (text.isLiteral() || text.argumentCount() == 0) {
            return text.isLiteral()
                    ? new LiteralText(text.key())
                    : new TranslatableText(text.key());
        }
        Object[] args = text.arguments();
        Object[] converted = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            Object argument = args[i];
            converted[i] = argument instanceof LocalizedText
                    ? to((LocalizedText) argument) : argument;
        }
        return new TranslatableText(text.key(), converted);
    }

    public static LocalizedText of(Text component) {
        if (component == null) {
            throw new NullPointerException("component 不能为 null");
        }
        if (component instanceof TranslatableText) {
            TranslatableText translation = (TranslatableText) component;
            Object[] args = translation.getArgs();
            Object[] converted = new Object[args.length];
            for (int i = 0; i < args.length; i++) {
                Object argument = args[i];
                if (argument instanceof Text) {
                    converted[i] = of((Text) argument);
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
