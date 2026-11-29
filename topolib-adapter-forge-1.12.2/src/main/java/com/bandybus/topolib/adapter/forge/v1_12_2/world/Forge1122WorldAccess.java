package com.bandybus.topolib.adapter.forge.v1_12_2.world;

import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.WorldAccess;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

import java.util.HashMap;
import java.util.Map;

/** {@link WorldAccess} 的 1.12.2 实现，支持跨维度。 */
public final class Forge1122WorldAccess implements WorldAccess {

    private final MinecraftServer server;
    private final Forge1122StorageResolver resolver;
    private final Map<TypeId, WorldServer> worlds = new HashMap<TypeId, WorldServer>();

    public Forge1122WorldAccess(MinecraftServer server, Forge1122StorageResolver resolver) {
        if (server == null) {
            throw new NullPointerException("server 不能为 null");
        }
        if (resolver == null) {
            throw new NullPointerException("resolver 不能为 null");
        }
        this.server = server;
        this.resolver = resolver;
    }

    @Override
    public boolean isLoaded(NodePos pos) {
        WorldServer world = worldOf(pos);
        return world != null && world.isBlockLoaded(blockPos(pos));
    }

    @Override
    public ResourceStorage storageAt(NodePos pos) {
        WorldServer world = worldOf(pos);
        if (world == null) {
            return null;
        }
        BlockPos blockPos = blockPos(pos);
        if (!world.isBlockLoaded(blockPos)) {
            return null;
        }
        return resolver.storageAt(world, blockPos);
    }

    private WorldServer worldOf(NodePos pos) {
        if (pos == null) {
            return null;
        }
        WorldServer cached = worlds.get(pos.dimension());
        if (cached != null) {
            return cached;
        }
        // 1.12.2 的维度名由 provider 提供；先按注册名匹配，再退回数字维度。
        for (WorldServer world : server.worlds) {
            String name = world.provider.getDimensionType().getName();
            if (pos.dimension().toString().equals(name)) {
                worlds.put(pos.dimension(), world);
                return world;
            }
        }
        int legacy = legacyDimension(pos.dimension());
        if (legacy != Integer.MIN_VALUE) {
            WorldServer world = server.getWorld(legacy);
            if (world != null) {
                worlds.put(pos.dimension(), world);
            }
            return world;
        }
        return null;
    }

    private static int legacyDimension(TypeId dimension) {
        if (TypeId.of("minecraft", "overworld").equals(dimension)) {
            return 0;
        }
        if (TypeId.of("minecraft", "the_nether").equals(dimension)) {
            return -1;
        }
        if (TypeId.of("minecraft", "the_end").equals(dimension)) {
            return 1;
        }
        return Integer.MIN_VALUE;
    }

    private static BlockPos blockPos(NodePos pos) {
        return new BlockPos(pos.x(), pos.y(), pos.z());
    }
}
