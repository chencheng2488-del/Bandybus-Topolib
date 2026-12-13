package com.bandybus.topolib.forge.discovery;

import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.forge.TopolibApi;
import com.bandybus.topolib.forge.TopolibServer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.Map;

/**
 * 节点发现：节点集合由<b>世界事件</b>驱动，而不是"谁先访问谁注册"。
 *
 * <p>解决的实际问题：容器类方块（比如魔源之泉）没有端点方块实体，不会自我注册。
 * 之前用"被访问时补注册"，导致同一个世界两次加载可能得到不同的节点集合，
 * 而且漏掉任何一处访问点就表现为"连不上/不传输"。</p>
 *
 * <p>现在：区块加载 → 扫描其中所有绑定过的方块；放置 → 注册；拆除 → 注销。
 * 引擎未就绪时先记账，等 {@link ServerStartedEvent} 后再补。</p>
 */
public final class NodeDiscovery {

    private NodeDiscovery() {
    }

    /** 引擎就绪前加载过的区块，记下来等就绪后补扫。 */
    private static final Map<net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level>,
            java.util.Set<ChunkPos>> PENDING = new java.util.HashMap<>();

    /**
     * 等下一 tick 再解析的位置。
     *
     * <p>为什么不能当场解析：{@code ChunkEvent.Load} 是在 {@code ChunkMap} 的加载回调里
     * 同步触发的，此时区块还没进入缓存；解析器里的 {@code level.getBlockEntity(pos)}
     * 会走 {@code ServerChunkCache.getChunk(..., true)} 去"等"这个区块——而它正卡在
     * 触发本回调的那次加载里，于是服务端线程永久等待（线程栈表现为
     * BlockableEventLoop.managedBlock → Level.getBlockEntity）。</p>
     *
     * <p>所以区块加载只记账，下一 tick（区块已入缓存）再统一注册。</p>
     */
    private static final Map<ServerLevel, java.util.Set<BlockPos>> DEFERRED =
            new java.util.IdentityHashMap<>();

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (!(event.getChunk() instanceof LevelChunk chunk)) {
            return;
        }
        if (!TopolibServer.isReady(level.getServer())) {
            PENDING.computeIfAbsent(level.dimension(), key -> new java.util.LinkedHashSet<>())
                    .add(chunk.getPos());
            return;
        }
        enqueue(level, chunk);
    }

    @SubscribeEvent
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        // 归属在"放下"这一刻写入：之后再登记只会拿到 ALREADY，owner 不会变。
        // 这是权限系统（TopolibAccess）能起作用的前提——没有归属者，所有节点都是公共的。
        java.util.UUID owner = event.getEntity() instanceof net.minecraft.world.entity.player.Player
                ? event.getEntity().getUUID() : null;
        register(level, event.getPos(), owner);
    }

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        unregister(level, event.getPos());
    }

    /** 世界加载完（= 引擎就绪）后，把之前记下的区块补扫一遍。 */
    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        for (Map.Entry<net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level>,
                java.util.Set<ChunkPos>> entry : PENDING.entrySet()) {
            ServerLevel level = event.getServer().getLevel(entry.getKey());
            if (level == null) {
                continue;
            }
            for (ChunkPos pos : entry.getValue()) {
                enqueue(level, level.getChunk(pos.x, pos.z));
            }
        }
        PENDING.clear();
    }

    /** 只记账，不解析：解析推迟到下一 tick，避开区块加载回调里的自锁。 */
    private static void enqueue(ServerLevel level, LevelChunk chunk) {
        Map<BlockPos, BlockEntity> blockEntities = chunk.getBlockEntities();
        if (blockEntities.isEmpty()) {
            return;
        }
        java.util.Set<BlockPos> positions =
                DEFERRED.computeIfAbsent(level, key -> new java.util.LinkedHashSet<>());
        positions.addAll(blockEntities.keySet());
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || DEFERRED.isEmpty()) {
            return;
        }
        // register() may enqueue more positions through chunk/block callbacks. Snapshot the
        // work first so mutating DEFERRED cannot invalidate the iterator (CME, crash report
        // 2026-12-13_20.48.41-server.txt).
        java.util.List<Map.Entry<ServerLevel, java.util.Set<BlockPos>>> batch =
                new java.util.ArrayList<>();
        for (Map.Entry<ServerLevel, java.util.Set<BlockPos>> entry : DEFERRED.entrySet()) {
            batch.add(new java.util.AbstractMap.SimpleImmutableEntry<>(
                    entry.getKey(), new java.util.LinkedHashSet<>(entry.getValue())));
        }
        DEFERRED.clear();
        for (Map.Entry<ServerLevel, java.util.Set<BlockPos>> entry : batch) {
            ServerLevel level = entry.getKey();
            for (BlockPos pos : entry.getValue()) {
                if (!level.isLoaded(pos)) {
                    DEFERRED.computeIfAbsent(level, key -> new java.util.LinkedHashSet<>()).add(pos);
                    continue;
                }
                register(level, pos);
            }
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            DEFERRED.remove(level);
        }
    }

    private static void register(ServerLevel level, BlockPos pos) {
        register(level, pos, null);
    }

    private static void register(ServerLevel level, BlockPos pos, java.util.UUID owner) {
        if (!TopolibServer.isReady(level.getServer())) {
            return;
        }
        TypeId type = NodeBindings.resolve(level, pos);
        if (type == null) {
            return;
        }
        Topology topology = TopolibServer.topology(level.getServer());
        NodePos node = NodeBindings.nodePos(level, pos);
        if (topology.isRegistered(node)) {
            return;
        }
        if (TopolibApi.nodeTypes().contains(type)) {
            topology.register(node, TopolibApi.nodeTypes().require(type), owner);
            ForgeContainerDiscovery.bindStorage(topology, node, level, pos);
        }
    }

    private static void unregister(ServerLevel level, BlockPos pos) {
        if (!TopolibServer.isReady(level.getServer())) {
            return;
        }
        Topology topology = TopolibServer.topology(level.getServer());
        NodePos node = NodeBindings.nodePos(level, pos);
        if (topology.isRegistered(node)) {
            topology.unregister(node);
        }
    }

    /** 供附属查询：这个位置是不是节点（走同一套绑定表）。 */
    public static boolean isNodeAt(ServerLevel level, BlockPos pos) {
        return NodeBindings.resolve(level, pos) != null;
    }

    /** 区块坐标辅助，避免调用方各自实现。 */
    public static ChunkPos chunkOf(BlockPos pos) {
        return new ChunkPos(pos);
    }

    /** 供 LevelEvent 使用，避免未使用告警。 */
    static void unused(LevelEvent event) {
        // 保留占位：将来如果要处理世界卸载时的清理由这里挂。
    }
}
