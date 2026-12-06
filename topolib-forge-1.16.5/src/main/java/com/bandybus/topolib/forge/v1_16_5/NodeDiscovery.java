package com.bandybus.topolib.forge.v1_16_5;

import com.bandybus.topolib.api.TypeId;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IWorld;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.server.ServerWorld;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.ChunkEvent;

import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** 1.16.5 节点发现：区块加载/放置登记，拆除注销。 */
public final class NodeDiscovery {

    private static final Map<ServerWorld, Set<BlockPos>> DEFERRED =
            new IdentityHashMap<ServerWorld, Set<BlockPos>>();

    private NodeDiscovery() {
    }

    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getChunk() instanceof Chunk)
                || !(event.getChunk().getWorldForge() instanceof ServerWorld)) {
            return;
        }
        Chunk chunk = (Chunk) event.getChunk();
        ServerWorld world = (ServerWorld) chunk.getWorldForge();
        if (!TopolibServer.isReady(world.getServer())) {
            return;
        }
        Set<BlockPos> positions = DEFERRED.computeIfAbsent(world,
                ignored -> new LinkedHashSet<BlockPos>());
        positions.addAll(chunk.getBlockEntities().keySet());
    }

    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        IWorld iworld = event.getWorld();
        if (iworld instanceof ServerWorld) {
            unregister((ServerWorld) iworld, event.getPos());
        }
    }

    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        IWorld iworld = event.getWorld();
        if (iworld instanceof ServerWorld) {
            enqueue((ServerWorld) iworld, event.getPos());
        }
    }

    private static void unregister(ServerWorld world, BlockPos pos) {
        if (TopolibServer.isReady(world.getServer())) {
            TopolibServer.topology(world.getServer())
                    .unregister(TopolibServer.posOf(world, pos));
        }
    }

    private static void enqueue(ServerWorld world, BlockPos pos) {
        if (!TopolibServer.isReady(world.getServer())) {
            return;
        }
        DEFERRED.computeIfAbsent(world, ignored -> new LinkedHashSet<BlockPos>()).add(pos);
    }

    public static void tick() {
        if (DEFERRED.isEmpty()) {
            return;
        }
        Map<ServerWorld, Set<BlockPos>> copy = new IdentityHashMap<ServerWorld, Set<BlockPos>>(DEFERRED);
        DEFERRED.clear();
        for (Map.Entry<ServerWorld, Set<BlockPos>> entry : copy.entrySet()) {
            ServerWorld world = entry.getKey();
            if (!TopolibServer.isReady(world.getServer())) {
                continue;
            }
            for (BlockPos pos : entry.getValue()) {
                TypeId type = NodeBindings.resolve(world, pos);
                if (type == null || world.getBlockEntity(pos) == null) {
                    continue;
                }
                if (TopolibApi.nodeTypes().get(type) != null) {
                    TopolibServer.topology(world.getServer()).register(
                            TopolibServer.posOf(world, pos),
                            TopolibApi.nodeTypes().get(type), null);
                }
            }
        }
    }
}
