package com.bandybus.topolib.mc.convert;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.TypeId;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/**
 * Minecraft 类型与库自有类型之间的双向转换。
 *
 * <p>这是整个库里<b>唯一</b>直接触碰 Minecraft 值类型的地方。把它集中在一处，
 * 换 MC 版本时只需要改这个文件，而不是满仓库找 {@code BlockPos}。</p>
 *
 * <p><b>方向限制</b>：Minecraft → 库的转换必须无损；库 → Minecraft 只应当出现在
 * 渲染与同步路径上，不应当用于合法性判定（那会让客户端也能伪造判定结果）。</p>
 */
public final class Converters {

    private static final String DEFAULT_NAMESPACE = "minecraft";

    private Converters() {
    }

    // ------------------------------------------------------------------ 标识

    /** {@link ResourceLocation} → {@link TypeId}。 */
    public static TypeId of(ResourceLocation location) {
        if (location == null) {
            throw new NullPointerException("location 不能为 null");
        }
        return TypeId.of(location.getNamespace(), location.getPath());
    }

    /** {@link TypeId} → {@link ResourceLocation}。 */
    public static ResourceLocation to(TypeId id) {
        if (id == null) {
            throw new NullPointerException("id 不能为 null");
        }
        // 不使用 new ResourceLocation(ns, path)：那个构造器已被标记为待移除。
        // TypeId 在构造时已经校验过字符集，所以 tryParse 不可能失败；仍然显式检查，
        // 以免将来 TypeId 的规则放宽后这里静默返回 null。
        ResourceLocation parsed = ResourceLocation.tryParse(id.toString());
        if (parsed == null) {
            throw new IllegalStateException("无法转换为 ResourceLocation：" + id);
        }
        return parsed;
    }

    // ------------------------------------------------------------------ 位置

    /**
     * 维度标识 + 坐标 → {@link NodePos}。
     *
     * <p>刻意只收 {@code ResourceLocation} 而不是 {@code ResourceKey<Level>}：
     * 构造维度键要求 Minecraft 完成注册表 bootstrap，而这件事在加载器层才保证成立。
     * 调用方手上本来就有 {@code level.dimension().location()}，传进来即可。</p>
     */
    public static NodePos of(ResourceLocation dimension, BlockPos pos) {
        if (dimension == null) {
            throw new NullPointerException("dimension 不能为 null");
        }
        if (pos == null) {
            throw new NullPointerException("pos 不能为 null");
        }
        return new NodePos(of(dimension), pos.getX(), pos.getY(), pos.getZ());
    }

    /** 便捷：直接从世界与坐标构造。 */
    public static NodePos of(ServerLevel level, BlockPos pos) {
        if (level == null) {
            throw new NullPointerException("level 不能为 null");
        }
        return of(level.dimension().location(), pos);
    }

    /**
     * {@link NodePos} → 坐标。
     *
     * <p>刻意<b>不</b>提供"NodePos → ResourceKey&lt;Level&gt;"：构造维度键需要 Minecraft
     * 完成注册表 bootstrap，那是加载器层的地盘。需要拿世界的地方本来就已经有
     * {@code ServerLevel}，直接用 {@link #dimensionOf(ServerLevel)} 比对即可。</p>
     */
    public static BlockPos blockPosOf(NodePos pos) {
        if (pos == null) {
            throw new NullPointerException("pos 不能为 null");
        }
        return new BlockPos(pos.x(), pos.y(), pos.z());
    }

    /**
     * 从服务端世界推导维度标识。
     *
     * <p>不能直接把 {@link TypeId} 反推成 {@link ServerLevel}：维度需要从注册表里查，
     * 而那是调用方（加载器层）的职责。这里只提供单向的"世界 → 标识"。</p>
     */
    public static TypeId dimensionOf(ServerLevel level) {
        if (level == null) {
            throw new NullPointerException("level 不能为 null");
        }
        return of(level.dimension().location());
    }

    // ------------------------------------------------------------------ 文本

    /** 库文本 → {@link Component}。 {@code literal} 原样显示，{@code translatable} 带参数翻译。 */
    public static Component to(LocalizedText text) {
        if (text == null) {
            throw new NullPointerException("text 不能为 null");
        }
        if (text.isLiteral() || text.argumentCount() == 0) {
            return text.isLiteral()
                    ? Component.literal(text.key())
                    : Component.translatable(text.key());
        }
        Object[] args = text.arguments();
        Object[] converted = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            Object argument = args[i];
            if (argument instanceof LocalizedText) {
                converted[i] = to((LocalizedText) argument);
            } else {
                converted[i] = argument;
            }
        }
        return Component.translatable(text.key(), converted);
    }

    /**
     * {@link Component} → 库文本。
     *
     * <p>只保留"翻译键 + 参数"或"字面量"这两种能被 {@link LocalizedText} 表达的形式；
     * 带样式、点击事件、分数的组件会退化成字面量文本——富文本由消费者的界面层自行处理，
     * 库的文本类型刻意不承载这些。</p>
     */
    public static LocalizedText of(Component component) {
        if (component == null) {
            throw new NullPointerException("component 不能为 null");
        }
        if (component.getContents() instanceof TranslatableContents) {
            TranslatableContents contents = (TranslatableContents) component.getContents();
            Object[] args = contents.getArgs();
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
            return LocalizedText.translatable(contents.getKey(), converted);
        }
        if (component.getContents() instanceof PlainTextContents.LiteralContents) {
            PlainTextContents.LiteralContents contents =
                    (PlainTextContents.LiteralContents) component.getContents();
            return LocalizedText.literal(contents.text());
        }
        return LocalizedText.literal(component.getString());
    }

    /** 便捷：把库文本变成可变组件（需要追加样式时用）。 */
    public static MutableComponent toMutable(LocalizedText text) {
        Component component = to(text);
        return component.copy();
    }

    /** 便捷：取默认命名空间的标识。 */
    public static TypeId minecraft(String path) {
        return TypeId.of(DEFAULT_NAMESPACE, path);
    }
}
