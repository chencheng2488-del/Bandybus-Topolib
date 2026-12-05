package com.bandybus.topolib.fabric;

import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.core.DataStore;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.mc.convert.Converters118;
import com.bandybus.topolib.mc.storage.TopolibSavedData;
import com.bandybus.topolib.mc.world.ServerWorldAccess118;
import com.bandybus.topolib.mc.world.StorageResolver;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.util.HashMap;
import java.util.Map;

/** Fabric 服务端生命周期与存档。 */
public final class TopolibFabricServer {

    public static final String SAVE_NAME = "bandybus_topolib_topology_v1";
    public static final int SCAN_INTERVAL = 20;
    public static final int SAVE_INTERVAL = 200;

    private static final Map<MinecraftServer, State> STATES = new HashMap<MinecraftServer, State>();

    private static final StorageResolver COMPOSITE = (level, pos) -> {
        for (StorageResolver resolver : TopolibFabricApi.resolvers()) {
            ResourceStorage storage = resolver.storageAt(level, pos);
            if (storage != null) {
                return storage;
            }
        }
        return null;
    };

    private static final class State {
        final Topology topology;
        final DataStore store;
        boolean loadFailed;
        int scanTicks;
        int saveTicks;

        State(Topology topology, DataStore store) {
            this.topology = topology;
            this.store = store;
        }
    }

    private TopolibFabricServer() {
    }

    public static Topology topology(MinecraftServer server) {
        State state = STATES.get(server);
        if (state == null) {
            throw new IllegalStateException("拓扑尚未初始化");
        }
        return state.topology;
    }

    public static boolean isReady(MinecraftServer server) {
        return STATES.containsKey(server);
    }

    public static NodePos posOf(ServerLevel level, BlockPos pos) {
        return Converters118.of(level.dimension().location(), pos);
    }

    public static void onServerStarted(MinecraftServer server) {
        DataStore store = TopolibSavedData.storeFor(server.overworld(), SAVE_NAME);
        Topology topology = new Topology(TopolibFabricApi.nodeTypes(),
                DeclarativeConnectPolicy.INSTANCE,
                new ServerWorldAccess118(server, COMPOSITE),
                TopolibFabricApi.settings());
        boolean failed = false;
        try {
            topology.loadFrom(store, SAVE_NAME);
            org.apache.logging.log4j.LogManager.getLogger().info("Topolib loaded {} nodes from save", topology.nodeCount());
        } catch (RuntimeException exception) {
            failed = true;
            TopolibFabricMod.LOGGER.error(
                    "读取拓扑存档失败，本次从空状态开始，已禁止自动保存（原文件未被覆盖）", exception);
        }
        State state = new State(topology, store);
        state.loadFailed = failed;
        STATES.put(server, state);
        TopolibFabricMod.LOGGER.info("Topolib Fabric topology ready, nodes={}", topology.nodeCount());
    }

    public static void onServerTick(MinecraftServer server) {
        State state = STATES.get(server);
        if (state == null) {
            return;
        }
        state.topology.settle();
        state.scanTicks++;
        if (state.scanTicks >= SCAN_INTERVAL) {
            state.scanTicks = 0;
            state.topology.scan();
        }
        state.saveTicks++;
        if (!state.loadFailed && state.saveTicks >= SAVE_INTERVAL) {
            state.saveTicks = 0;
            state.topology.saveTo(state.store, SAVE_NAME);
        }
    }

    public static void onServerStopping(MinecraftServer server) {
        State state = STATES.remove(server);
        if (state != null) {
            try {
                if (!state.loadFailed) {
                    state.topology.saveTo(state.store, SAVE_NAME);
                }
            } catch (RuntimeException exception) {
                TopolibFabricMod.LOGGER.error("关闭时保存拓扑失败", exception);
            }
        }
    }
}
