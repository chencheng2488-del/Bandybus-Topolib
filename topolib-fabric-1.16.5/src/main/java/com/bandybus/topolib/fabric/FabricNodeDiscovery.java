package com.bandybus.topolib.fabric;

import com.bandybus.topolib.api.TypeId;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.BlockState;
import net.minecraft.world.chunk.WorldChunk;

import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Fabric 节点发现：区块加载登记，拆除注销。 */
public final class FabricNodeDiscovery {

    private static final Map<ServerWorld, Set<BlockPos>> DEFERRED =
            new IdentityHashMap<ServerWorld, Set<BlockPos>>();

    private FabricNodeDiscovery() {
    }

    public static void register() {
        ServerChunkEvents.CHUNK_LOAD.register(new ServerChunkEvents.Load() {
            @Override
            public void onChunkLoad(ServerWorld level, WorldChunk chunk) {
                FabricNodeDiscovery.onChunkLoad(level, chunk);
            }
        });
        PlayerBlockBreakEvents.AFTER.register(FabricNodeDiscovery::afterBlockBreak);
    }

    private static void onChunkLoad(ServerWorld level, WorldChunk chunk) {
        if (!TopolibFabricServer.isReady(level.getServer())) {
            return;
        }
        Set<BlockPos> positions = DEFERRED.computeIfAbsent(level,
                ignored -> new LinkedHashSet<BlockPos>());
        for (BlockEntity tile : chunk.getBlockEntities().values()) {
            positions.add(tile.getPos());
        }
    }

    private static void afterBlockBreak(World world, PlayerEntity player, BlockPos pos,
                                        BlockState state, BlockEntity tile) {
        if (!(world instanceof ServerWorld) || !TopolibFabricServer.isReady(((ServerWorld) world).getServer())) {
            return;
        }
        ServerWorld level = (ServerWorld) world;
        TopolibFabricServer.topology(level.getServer())
                .unregister(TopolibFabricServer.posOf(level, pos));
    }

    /** 区块加载回调里不解析，下一 tick 再登记，避免 ServerChunkCache 自锁。 */
    public static void tick() {
        if (DEFERRED.isEmpty()) {
            return;
        }
        Map<ServerWorld, Set<BlockPos>> copy = new IdentityHashMap<ServerWorld, Set<BlockPos>>(DEFERRED);
        DEFERRED.clear();
        for (Map.Entry<ServerWorld, Set<BlockPos>> entry : copy.entrySet()) {
            ServerWorld level = entry.getKey();
            if (!TopolibFabricServer.isReady(level.getServer())) {
                continue;
            }
            for (BlockPos pos : entry.getValue()) {
                TypeId type = FabricNodeBindings.resolve(level, pos);
                if (type == null || level.getBlockEntity(pos) == null) {
                    continue;
                }
                if (TopolibFabricApi.nodeTypes().get(type) != null) {
                    com.bandybus.topolib.api.NodePos node = TopolibFabricServer.posOf(level, pos);
                    TopolibFabricServer.topology(level.getServer()).register(
                            node, TopolibFabricApi.nodeTypes().get(type), null);
                    FabricContainerDiscovery.bindStorage(
                            TopolibFabricServer.topology(level.getServer()), node, level, pos);
                }
            }
        }
    }
}
