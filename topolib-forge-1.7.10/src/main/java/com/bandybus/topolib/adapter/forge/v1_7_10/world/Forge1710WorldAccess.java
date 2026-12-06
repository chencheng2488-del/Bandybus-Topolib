package com.bandybus.topolib.adapter.forge.v1_7_10.world;

import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.WorldAccess;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

import java.util.HashMap;
import java.util.Map;

/** 1.7.10 的服务端跨维度访问。 */
public final class Forge1710WorldAccess implements WorldAccess {

    private final MinecraftServer server;
    private final Forge1710StorageResolver resolver;
    private final Map<TypeId, WorldServer> worlds = new HashMap<TypeId, WorldServer>();

    public Forge1710WorldAccess(MinecraftServer server, Forge1710StorageResolver resolver) {
        if (server == null || resolver == null) {
            throw new NullPointerException("server/resolver 不能为 null");
        }
        this.server = server;
        this.resolver = resolver;
    }

    @Override
    public boolean isLoaded(NodePos pos) {
        WorldServer world = worldOf(pos);
        return world != null && world.blockExists(pos.x(), pos.y(), pos.z());
    }

    @Override
    public ResourceStorage storageAt(NodePos pos) {
        WorldServer world = worldOf(pos);
        if (world == null || !world.blockExists(pos.x(), pos.y(), pos.z())) {
            return null;
        }
        return resolver.storageAt(world, pos.x(), pos.y(), pos.z());
    }

    private WorldServer worldOf(NodePos pos) {
        if (pos == null) {
            return null;
        }
        WorldServer cached = worlds.get(pos.dimension());
        if (cached != null) {
            return cached;
        }
        for (WorldServer world : server.worldServers) {
            if (world == null) {
                continue;
            }
            if (pos.dimension().equals(dimensionOf(world))) {
                worlds.put(pos.dimension(), world);
                return world;
            }
        }
        return null;
    }

    public static TypeId dimensionOf(WorldServer world) {
        int id = world.provider.dimensionId;
        if (id == 0) return TypeId.of("minecraft", "overworld");
        if (id == -1) return TypeId.of("minecraft", "the_nether");
        if (id == 1) return TypeId.of("minecraft", "the_end");
        return TypeId.of("minecraft", "dim_" + id);
    }
}
