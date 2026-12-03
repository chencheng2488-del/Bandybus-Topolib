package com.bandybus.topolib.fabric;

import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.TypeId;
import net.minecraft.util.math.BlockPos;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.List;

/** Fabric 的方块/方块实体 → 节点类型声明表。 */
public final class FabricNodeBindings {

    public interface Resolver {
        TypeId resolve(ServerWorld level, BlockPos pos);
    }

    private static final List<Resolver> RESOLVERS = new ArrayList<Resolver>();

    private FabricNodeBindings() {
    }

    public static void bindResolver(Resolver resolver) {
        if (resolver == null) {
            throw new NullPointerException("resolver 不能为 null");
        }
        RESOLVERS.add(0, resolver);
    }

    public static void bindBlock(Block block, TypeId type) {
        if (block == null || type == null) {
            throw new NullPointerException("block/type 不能为 null");
        }
        RESOLVERS.add((level, pos) -> level.getBlockState(pos).getBlock() == block ? type : null);
    }

    public static void bindBlockEntity(Class<? extends BlockEntity> clazz, TypeId type) {
        if (clazz == null || type == null) {
            throw new NullPointerException("clazz/type 不能为 null");
        }
        RESOLVERS.add((level, pos) -> clazz.isInstance(level.getBlockEntity(pos)) ? type : null);
    }

    public static TypeId resolve(ServerWorld level, BlockPos pos) {
        for (Resolver resolver : RESOLVERS) {
            TypeId type = resolver.resolve(level, pos);
            if (type != null) {
                return type;
            }
        }
        return null;
    }

    public static NodePos nodePos(ServerWorld level, BlockPos pos) {
        return TopolibFabricServer.posOf(level, pos);
    }
}
