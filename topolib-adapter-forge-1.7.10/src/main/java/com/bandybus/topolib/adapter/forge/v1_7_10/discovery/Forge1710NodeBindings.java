package com.bandybus.topolib.adapter.forge.v1_7_10.discovery;

import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.adapter.forge.v1_7_10.Forge1710Server;
import net.minecraft.block.Block;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import java.util.ArrayList;
import java.util.List;

/** 1.7.10 的“哪种方块是哪种节点”声明表。 */
public final class Forge1710NodeBindings {

    public interface Resolver {
        TypeId resolve(World world, int x, int y, int z);
    }

    private static final List<Resolver> RESOLVERS = new ArrayList<Resolver>();

    private Forge1710NodeBindings() {
    }

    public static void bindResolver(Resolver resolver) {
        if (resolver == null) throw new NullPointerException("resolver 不能为 null");
        RESOLVERS.add(0, resolver);
    }

    public static void bindBlock(final Block block, final TypeId type) {
        if (block == null || type == null) throw new NullPointerException("block/type 不能为 null");
        RESOLVERS.add((world, x, y, z) -> world.getBlock(x, y, z) == block ? type : null);
    }

    public static void bindTileEntity(final Class<? extends TileEntity> clazz, final TypeId type) {
        if (clazz == null || type == null) throw new NullPointerException("clazz/type 不能为 null");
        RESOLVERS.add((world, x, y, z) -> clazz.isInstance(world.getTileEntity(x, y, z)) ? type : null);
    }

    public static TypeId resolve(World world, int x, int y, int z) {
        for (Resolver resolver : RESOLVERS) {
            TypeId type = resolver.resolve(world, x, y, z);
            if (type != null) return type;
        }
        return null;
    }

    public static NodePos nodePos(WorldServer world, int x, int y, int z) {
        return Forge1710Server.posOf(world, x, y, z);
    }
}
