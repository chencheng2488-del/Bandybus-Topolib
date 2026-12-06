package com.bandybus.topolib.mc.convert;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.TypeId;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/** 1.18.2 的 MC 值类型转换（文本系统尚未进入 ComponentContents 时代）。 */
public final class Converters118 {

    private static final String DEFAULT_NAMESPACE = "minecraft";

    private Converters118() {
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

    public static NodePos of(ServerLevel level, BlockPos pos) {
        if (level == null) {
            throw new NullPointerException("level 不能为 null");
        }
        return of(level.dimension().location(), pos);
    }

    public static BlockPos blockPosOf(NodePos pos) {
        if (pos == null) {
            throw new NullPointerException("pos 不能为 null");
        }
        return new BlockPos(pos.x(), pos.y(), pos.z());
    }

    public static TypeId dimensionOf(ServerLevel level) {
        if (level == null) {
            throw new NullPointerException("level 不能为 null");
        }
        return of(level.dimension().location());
    }

    public static Component to(LocalizedText text) {
        if (text == null) {
            throw new NullPointerException("text 不能为 null");
        }
        if (text.isLiteral() || text.argumentCount() == 0) {
            return text.isLiteral()
                    ? new TextComponent(text.key())
                    : new TranslatableComponent(text.key());
        }
        Object[] args = text.arguments();
        Object[] converted = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            Object argument = args[i];
            converted[i] = argument instanceof LocalizedText
                    ? to((LocalizedText) argument) : argument;
        }
        return new TranslatableComponent(text.key(), converted);
    }

    public static LocalizedText of(Component component) {
        if (component == null) {
            throw new NullPointerException("component 不能为 null");
        }
        if (component instanceof TranslatableComponent) {
            TranslatableComponent translation = (TranslatableComponent) component;
            Object[] args = translation.getArgs();
            Object[] converted = new Object[args.length];
            for (int i = 0; i < args.length; i++) {
                Object argument = args[i];
                if (argument instanceof Component) {
                    converted[i] = of((Component) argument);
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
