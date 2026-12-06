package com.bandybus.topolib.forge.v1_16_5;

import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.core.DataStore;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.mc.convert.Converters;
import com.bandybus.topolib.mc.storage.TopolibSavedData;
import com.bandybus.topolib.mc.world.ServerWorldAccess;
import com.bandybus.topolib.mc.world.StorageResolver;
import net.minecraft.util.math.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.server.ServerWorld;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.server.ServerLifecycleHooks;

import java.util.HashMap;
import java.util.Map;

/** 1.16.5 服务端生命周期与存档。 */
public final class TopolibServer {

    public static final String SAVE_NAME = "bandybus_topolib_topology_v1";
    public static final int SCAN_INTERVAL = 20;
    public static final int SAVE_INTERVAL = 200;

    private static final Map<MinecraftServer, State> STATES = new HashMap<MinecraftServer, State>();

    private static final StorageResolver COMPOSITE = (level, pos) -> {
        for (StorageResolver resolver : TopolibApi.resolvers()) {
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

    private TopolibServer() {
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

    public static NodePos posOf(ServerWorld level, BlockPos pos) {
        return Converters.of(level.dimension().location(), pos);
    }

    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        ensureStarted(server);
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
        NodeDiscovery.tick();
        state.saveTicks++;
        if (!state.loadFailed && state.saveTicks >= SAVE_INTERVAL) {
            state.saveTicks = 0;
            state.topology.saveTo(state.store, SAVE_NAME);
        }
    }

    public static void ensureStarted(MinecraftServer server) {
        if (server == null || STATES.containsKey(server)) {
            return;
        }
        ServerWorld overworld = server.getLevel(World.OVERWORLD);
        if (overworld == null) {
            return;
        }
        DataStore store = TopolibSavedData.storeFor(overworld, SAVE_NAME);
        Topology topology = new Topology(TopolibApi.nodeTypes(),
                DeclarativeConnectPolicy.INSTANCE,
                new ServerWorldAccess(server, COMPOSITE),
                TopolibApi.settings());
        boolean failed = false;
        try {
            topology.loadFrom(store, SAVE_NAME);
            org.apache.logging.log4j.LogManager.getLogger().info("Topolib loaded {} nodes from save", topology.nodeCount());
        } catch (RuntimeException exception) {
            failed = true;
            org.apache.logging.log4j.LogManager.getLogger().error(
                    "读取拓扑存档失败，本次从空状态开始，已禁止自动保存（原文件未被覆盖）", exception);
        }
        State state = new State(topology, store);
        state.loadFailed = failed;
        STATES.put(server, state);
    }

    public static void onRegisterCommands(RegisterCommandsEvent event) {
        TopolibCommand.register(event.getDispatcher());
    }
}
