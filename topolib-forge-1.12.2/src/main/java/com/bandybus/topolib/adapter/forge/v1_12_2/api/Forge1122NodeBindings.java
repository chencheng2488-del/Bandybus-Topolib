package com.bandybus.topolib.adapter.forge.v1_12_2.api;

import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.TypeId;
import net.minecraft.block.Block;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

import java.util.ArrayList;
import java.util.List;

/** 1.12.2 的“哪种方块/方块实体是哪种节点”声明表。 */
public final class Forge1122NodeBindings {

    public interface Resolver {
        TypeId resolve(WorldServer world, BlockPos pos);
    }

    private static final List<Resolver> RESOLVERS = new ArrayList<Resolver>();

    private Forge1122NodeBindings() {
    }

    public static void bindResolver(Resolver resolver) {
        if (resolver == null) {
            throw new NullPointerException("resolver 不能为 null");
        }
        RESOLVERS.add(0, resolver);
    }

    public static void bindBlock(final Block block, final TypeId type) {
        if (block == null || type == null) {
            throw new NullPointerException("block/type 不能为 null");
        }
        RESOLVERS.add((world, pos) -> world.getBlockState(pos).getBlock() == block ? type : null);
    }

    public static void bindBlockEntity(final Class<? extends TileEntity> clazz, final TypeId type) {
        if (clazz == null || type == null) {
            throw new NullPointerException("clazz/type 不能为 null");
        }
        RESOLVERS.add((world, pos) -> clazz.isInstance(world.getTileEntity(pos)) ? type : null);
    }

    public static TypeId resolve(WorldServer world, BlockPos pos) {
        for (int i = 0; i < RESOLVERS.size(); i++) {
            TypeId type = RESOLVERS.get(i).resolve(world, pos);
            if (type != null) {
                return type;
            }
        }
        return null;
    }

    public static NodePos nodePos(WorldServer world, BlockPos pos) {
        String dimension = world.provider.getDimensionType().getName();
        if (dimension.indexOf(':') < 0) {
            dimension = "minecraft:" + dimension;
        }
        return new NodePos(TypeId.parse(dimension), pos.getX(), pos.getY(), pos.getZ());
    }
}
