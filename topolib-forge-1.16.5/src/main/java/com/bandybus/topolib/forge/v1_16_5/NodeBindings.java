package com.bandybus.topolib.forge.v1_16_5;

import com.bandybus.topolib.api.TypeId;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.server.ServerWorld;

import java.util.ArrayList;
import java.util.List;

/** 1.16.5 方块/方块实体 → 节点类型。 */
public final class NodeBindings {

    public interface Resolver {
        TypeId resolve(ServerWorld world, BlockPos pos);
    }

    private static final List<Resolver> RESOLVERS = new ArrayList<Resolver>();

    private NodeBindings() {
    }

    public static void bindResolver(Resolver resolver) {
        if (resolver == null) {
            throw new NullPointerException("resolver 不能为 null");
        }
        RESOLVERS.add(0, resolver);
    }

    public static void bindBlock(net.minecraft.block.Block block, TypeId type) {
        RESOLVERS.add((world, pos) -> world.getBlockState(pos).getBlock() == block ? type : null);
    }

    public static void bindBlockEntity(Class<? extends TileEntity> clazz, TypeId type) {
        RESOLVERS.add((world, pos) -> clazz.isInstance(world.getBlockEntity(pos)) ? type : null);
    }

    public static TypeId resolve(ServerWorld world, BlockPos pos) {
        for (Resolver resolver : RESOLVERS) {
            TypeId type = resolver.resolve(world, pos);
            if (type != null) {
                return type;
            }
        }
        return null;
    }
}
