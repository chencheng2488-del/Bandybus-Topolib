package com.bandybus.topolib.fabric;

import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.core.DataStore;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.mc.convert.Converters;
import com.bandybus.topolib.mc.storage.TopolibSavedData;
import com.bandybus.topolib.mc.world.ServerWorldAccess;
import com.bandybus.topolib.mc.world.StorageResolver;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

import java.util.HashMap;
import java.util.Map;

/** Fabric 1.16.5 服务端生命周期。 */
public final class TopolibFabricServer {

    public static final String SAVE_NAME = "bandybus_topolib_topology_v1";

    private static final Map<MinecraftServer, State> STATES =
            new HashMap<MinecraftServer, State>();

    private static final StorageResolver COMPOSITE = new StorageResolver() {
        @Override
        public ResourceStorage storageAt(ServerWorld world, BlockPos pos) {
            for (StorageResolver resolver : TopolibFabricApi.resolvers()) {
                ResourceStorage storage = resolver.storageAt(world, pos);
                if (storage != null) return storage;
            }
            return null;
        }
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
        if (state == null) throw new IllegalStateException("拓扑尚未初始化");
        return state.topology;
    }

    public static boolean isReady(MinecraftServer server) {
        return STATES.containsKey(server);
    }

    public static NodePos posOf(ServerWorld world, BlockPos pos) {
        return Converters.of(world.getRegistryKey().getValue(), pos);
    }

    public static void onServerStarted(MinecraftServer server) {
        ServerWorld overworld = server.getOverworld();
        DataStore store = TopolibSavedData.storeFor(overworld, SAVE_NAME);
        Topology topology = new Topology(TopolibFabricApi.nodeTypes(),
                DeclarativeConnectPolicy.INSTANCE,
                new ServerWorldAccess(server, COMPOSITE),
                TopolibFabricApi.settings());
        boolean failed = false;
        try {
            topology.loadFrom(store, SAVE_NAME);
            org.apache.logging.log4j.LogManager.getLogger().info("Topolib loaded {} nodes from save", topology.nodeCount());
        } catch (RuntimeException exception) {
            failed = true;
            TopolibFabricMod.LOGGER.error("读取拓扑存档失败，已禁止自动保存", exception);
        }
        State state = new State(topology, store);
        state.loadFailed = failed;
        STATES.put(server, state);
        TopolibFabricMod.LOGGER.info("Topolib Fabric 1.16.5 ready, nodes={}", topology.nodeCount());
    }

    public static void onServerTick(MinecraftServer server) {
        State state = STATES.get(server);
        if (state == null) return;
        state.topology.settle();
        if (++state.scanTicks >= 20) {
            state.scanTicks = 0;
            state.topology.scan();
        }
        if (!state.loadFailed && ++state.saveTicks >= 200) {
            state.saveTicks = 0;
            state.topology.saveTo(state.store, SAVE_NAME);
        }
    }

    public static void onServerStopping(MinecraftServer server) {
        State state = STATES.remove(server);
        if (state != null && !state.loadFailed) {
            state.topology.saveTo(state.store, SAVE_NAME);
        }
    }
}
