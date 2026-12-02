package com.bandybus.topolib.forge.v1_18_2.discovery;

import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.TypeId;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.List;

/**
 * 「哪种方块是哪种节点」的声明表。
 *
 * <p>附属不用再手写注册/注销代码：只要在这里声明一次，引擎就会在区块加载、
 * 方块放置、方块拆除时自己维护节点集合。这样节点集合只由世界状态决定，
 * 和"谁先摸过这个方块"无关——这是可复现性的前提。</p>
 *
 * <p>三种声明方式，按优先级从高到低匹配：</p>
 * <ol>
 *   <li>{@link #bindResolver}：完全自定义（例如"凡是实现了某个接口的方块实体"）；</li>
 *   <li>{@link #bindBlockEntity}：按方块实体类型匹配，最常用；</li>
 *   <li>{@link #bindBlock}：按方块匹配，用于没有方块实体的节点。</li>
 * </ol>
 */
public final class NodeBindings {

    /** 判定某个位置是什么节点；不是节点返回 null。 */
    public interface Resolver {
        TypeId resolve(ServerLevel level, BlockPos pos);
    }

    private static final List<Resolver> RESOLVERS = new ArrayList<Resolver>();

    private NodeBindings() {
    }

    /** 自定义判定，优先级最高。 */
    public static void bindResolver(Resolver resolver) {
        if (resolver == null) {
            throw new NullPointerException("resolver 不能为 null");
        }
        RESOLVERS.add(0, resolver);
    }

    /** 按方块匹配。 */
    public static void bindBlock(net.minecraft.world.level.block.Block block, TypeId type) {
        if (block == null || type == null) {
            throw new NullPointerException("block/type 不能为 null");
        }
        RESOLVERS.add((level, pos) -> level.getBlockState(pos).is(block) ? type : null);
    }

    /** 按方块实体类型匹配。 */
    public static void bindBlockEntity(Class<? extends net.minecraft.world.level.block.entity.BlockEntity> clazz,
                                       TypeId type) {
        if (clazz == null || type == null) {
            throw new NullPointerException("clazz/type 不能为 null");
        }
        RESOLVERS.add((level, pos) -> clazz.isInstance(level.getBlockEntity(pos)) ? type : null);
    }

    /** 该位置如果是节点，返回它的类型。 */
    public static TypeId resolve(ServerLevel level, BlockPos pos) {
        for (int i = 0; i < RESOLVERS.size(); i++) {
            TypeId type = RESOLVERS.get(i).resolve(level, pos);
            if (type != null) {
                return type;
            }
        }
        return null;
    }

    /** 该位置在引擎坐标系里的位置。 */
    public static NodePos nodePos(ServerLevel level, BlockPos pos) {
        return com.bandybus.topolib.mc.convert.Converters118.of(
                level.dimension().location(), pos);
    }
}
