package com.bandybus.topolib.adapter.forge.v1_7_10;

import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.adapter.forge.v1_7_10.data.Forge1710SavedData;
import com.bandybus.topolib.adapter.forge.v1_7_10.world.Forge1710StorageResolver;
import com.bandybus.topolib.adapter.forge.v1_7_10.world.Forge1710WorldAccess;
import com.bandybus.topolib.core.DataStore;
import com.bandybus.topolib.core.Topology;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

import java.util.HashMap;
import java.util.Map;

/** 1.7.10 服务端生命周期与存档。 */
public final class Forge1710Server {

    public static final String SAVE_NAME = "bandybus_topolib_topology_v1";

    private static final Map<MinecraftServer, State> STATES =
            new HashMap<MinecraftServer, State>();

    private static final Forge1710StorageResolver COMPOSITE =
            new Forge1710StorageResolver() {
                @Override
                public ResourceStorage storageAt(WorldServer world, int x, int y, int z) {
                    for (Forge1710StorageResolver resolver : Forge1710Api.resolvers()) {
                        ResourceStorage storage = resolver.storageAt(world, x, y, z);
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

    /** 事件总线按实例注册（静态方法不会被扫描到）。 */
    public static final Forge1710Server INSTANCE = new Forge1710Server();

    private Forge1710Server() {
    }

    public static Topology topology(MinecraftServer server) {
        State state = STATES.get(server);
        if (state == null) throw new IllegalStateException("拓扑尚未初始化");
        return state.topology;
    }

    public static boolean isReady(MinecraftServer server) {
        return STATES.containsKey(server);
    }

    public static NodePos posOf(WorldServer world, int x, int y, int z) {
        return new NodePos(Forge1710WorldAccess.dimensionOf(world), x, y, z);
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null) return;
        ensureStarted(server);
        State state = STATES.get(server);
        if (state == null) return;
        state.topology.settle();
        state.scanTicks++;
        if (state.scanTicks >= 20) {
            state.scanTicks = 0;
            state.topology.scan();
        }
        state.saveTicks++;
        if (!state.loadFailed && state.saveTicks >= 200) {
            state.saveTicks = 0;
            state.topology.saveTo(state.store, SAVE_NAME);
        }
    }

    public static void ensureStarted(MinecraftServer server) {
        if (server == null || STATES.containsKey(server)) return;
        WorldServer overworld = server.worldServerForDimension(0);
        if (overworld == null) return;
        DataStore store = Forge1710SavedData.get(overworld);
        Topology topology = new Topology(Forge1710Api.nodeTypes(),
                DeclarativeConnectPolicy.INSTANCE,
                new Forge1710WorldAccess(server, COMPOSITE),
                Forge1710Api.settings());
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

    public static void onServerStarting(FMLServerStartingEvent event) {
        event.registerServerCommand(new Forge1710Command());
    }
}
