package com.bandybus.topolib.mc.world;

import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.WorldAccess;
import com.bandybus.topolib.mc.convert.Converters;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.registry.RegistryKey;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.World;
import net.minecraft.server.world.ServerWorld;

import java.util.HashMap;
import java.util.Map;

/** 1.16.5 跨维度 WorldAccess。 */
public final class ServerWorldAccess implements WorldAccess {

    private final MinecraftServer server;
    private final StorageResolver resolver;
    private final Map<TypeId, RegistryKey<World>> dimensionKeys =
            new HashMap<TypeId, RegistryKey<World>>();
    private final Map<TypeId, ServerWorld> worlds = new HashMap<TypeId, ServerWorld>();

    public ServerWorldAccess(MinecraftServer server, StorageResolver resolver) {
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
        if (pos == null) {
            return false;
        }
        ServerWorld world = worldOf(pos.dimension());
        return world != null && world.isChunkLoaded(Converters.blockPosOf(pos));
    }

    @Override
    public ResourceStorage storageAt(NodePos pos) {
        if (pos == null) {
            return null;
        }
        ServerWorld world = worldOf(pos.dimension());
        if (world == null) {
            return null;
        }
        BlockPos blockPos = Converters.blockPosOf(pos);
        if (!world.isChunkLoaded(blockPos)) {
            return null;
        }
        return resolver.storageAt(world, blockPos);
    }

    public void invalidate() {
        worlds.clear();
    }

    private ServerWorld worldOf(TypeId dimension) {
        ServerWorld cached = worlds.get(dimension);
        if (cached != null) {
            return cached;
        }
        RegistryKey<World> key = dimensionKeys.get(dimension);
        if (key == null) {
            if (TypeId.of("minecraft", "overworld").equals(dimension)) {
                key = World.OVERWORLD;
            } else if (TypeId.of("minecraft", "the_nether").equals(dimension)) {
                key = World.NETHER;
            } else if (TypeId.of("minecraft", "the_end").equals(dimension)) {
                key = World.END;
            } else {
                key = RegistryKey.of(Registry.WORLD_KEY, Converters.to(dimension));
            }
            dimensionKeys.put(dimension, key);
        }
        ServerWorld world = server.getWorld(key);
        if (world != null) {
            worlds.put(dimension, world);
        }
        return world;
    }
}
