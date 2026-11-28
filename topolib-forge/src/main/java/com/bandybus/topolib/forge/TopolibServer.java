package com.bandybus.topolib.forge;

import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.core.DataStore;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.core.TopologySettings;
import com.bandybus.topolib.mc.convert.Converters;
import com.bandybus.topolib.mc.storage.TopolibSavedData;
import com.bandybus.topolib.mc.world.ServerWorldAccess;
import com.bandybus.topolib.mc.world.StorageResolver;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;

import java.util.HashMap;
import java.util.Map;

/**
 * 服务端生命周期：每个存档一份 {@link Topology}，每 tick 结算，定期落盘。
 *
 * <p>存档数据挂在主世界的数据存储上（跨维度共享），名字带 modid 前缀。</p>
 *
 * <p><b>未验证</b>：本类只在编译层面验证过，运行时行为需要实机或 gametest 才能确认。</p>
 */
public final class TopolibServer {

    /** 存档数据名；必须带 modid 前缀，否则会和别的模组撞车。 */
    public static final String SAVE_NAME = "bandybus_topolib_topology_v1";

    /** 落盘间隔（tick）的默认值；配置里可改。 */
    public static final int DEFAULT_SAVE_INTERVAL_TICKS = 200;

    /** 自动扫描间隔（tick）的默认值；扫描比结算贵得多，不能每 tick 做。 */
    public static final int DEFAULT_SCAN_INTERVAL_TICKS = 20;

    private static final Map<MinecraftServer, ServerState> STATES =
            new HashMap<MinecraftServer, ServerState>();

    private static final StorageResolver COMPOSITE_RESOLVER = new StorageResolver() {
        @Override
        public ResourceStorage storageAt(ServerLevel level, BlockPos pos) {
            for (StorageResolver resolver : TopolibApi.resolvers()) {
                ResourceStorage storage = resolver.storageAt(level, pos);
                if (storage != null) {
                    return storage;
                }
            }
            return null;
        }
    };

    private static final class ServerState {

        final Topology topology;
        final DataStore store;
        int ticksSinceSave;
        int ticksSinceScan;

        ServerState(Topology topology, DataStore store) {
            this.topology = topology;
            this.store = store;
        }
    }

    private TopolibServer() {
    }

    /** 取该服务器的拓扑；未初始化时抛出，避免静默返回一个空实例把数据写丢。 */
    public static Topology topology(MinecraftServer server) {
        ServerState state = STATES.get(server);
        if (state == null) {
            throw new IllegalStateException("拓扑尚未初始化：服务端还没触发 ServerStartedEvent");
        }
        return state.topology;
    }

    /** 该服务器是否已经初始化。 */
    public static boolean isReady(MinecraftServer server) {
        return STATES.containsKey(server);
    }

    /** 把方块位置转换成引擎使用的位置。 */
    public static NodePos posOf(ServerLevel level, BlockPos pos) {
        return Converters.of(level.dimension().location(), pos);
    }

    static void onServerStarted(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        DataStore store = TopolibSavedData.storeFor(server.overworld(), SAVE_NAME);
        Topology topology = new Topology(
                TopolibApi.nodeTypes(),
                DeclarativeConnectPolicy.INSTANCE,
                new ServerWorldAccess(server, COMPOSITE_RESOLVER),
                TopolibApi.engineSettingsOrDefault());
        try {
            topology.loadFrom(store, SAVE_NAME);
        } catch (RuntimeException exception) {
            // 读档失败不能把服务器拖垮，也不能覆盖玩家的原文件：
            // 这里只记录，让本次会话从空拓扑开始，下一次保存前由人工介入。
            org.apache.logging.log4j.LogManager.getLogger().error(
                    "读取拓扑存档失败，本次会话从空状态开始（原文件未被覆盖）", exception);
        }
        STATES.put(server, new ServerState(topology, store));
    }

    static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        ServerState state = STATES.get(event.getServer());
        if (state == null) {
            return;
        }
        // 总开关在加载器层也判一次：核心会返回空报告，但每 tick 遍历全部网络仍然是白烧 CPU
        boolean engineEnabled = TopolibConfig.enabled();
        if (engineEnabled) {
            state.topology.settle();

            state.ticksSinceScan++;
            if (state.ticksSinceScan >= TopolibConfig.scanIntervalTicks()) {
                state.ticksSinceScan = 0;
                state.topology.scan();
            }
        }

        state.ticksSinceSave++;
        if (state.ticksSinceSave >= TopolibConfig.saveIntervalTicks()) {
            state.ticksSinceSave = 0;
            long startedAt = System.nanoTime();
            state.topology.saveTo(state.store, SAVE_NAME);
            org.apache.logging.log4j.LogManager.getLogger("topolib-probe").info(
                    "[probe] periodic topology save took {} ms (nodes={})",
                    (System.nanoTime() - startedAt) / 1_000_000L, state.topology.nodeCount());
        }
    }

    static void onServerStopping(ServerStoppingEvent event) {
        ServerState state = STATES.remove(event.getServer());
        if (state == null) {
            return;
        }
        try {
            long startedAt = System.nanoTime();
            org.apache.logging.log4j.LogManager.getLogger("topolib-probe").info(
                    "[probe] server stopping: topology save begin (nodes={})",
                    state.topology.nodeCount());
            state.topology.saveTo(state.store, SAVE_NAME);
            org.apache.logging.log4j.LogManager.getLogger("topolib-probe").info(
                    "[probe] server stopping: topology save done in {} ms",
                    (System.nanoTime() - startedAt) / 1_000_000L);
        } catch (RuntimeException exception) {
            org.apache.logging.log4j.LogManager.getLogger().error("关闭时保存拓扑失败", exception);
        }
        TopolibApi.onServerStopping(event.getServer());
    }
}
