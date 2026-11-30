package com.bandybus.topolib.forge.v1_16_5;

import com.bandybus.topolib.api.LinkRule;
import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.DataStore;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.mc.storage.TopolibSavedData;
import net.minecraft.util.math.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.server.ServerWorld;
import net.minecraftforge.event.TickEvent;

import java.util.HashMap;
import java.util.Map;

/** 1.16.5 无头自测。 */
public final class TopolibSelfTest {

    private static final String PREFIX = "[SELFTEST1165] ";
    private static final TypeId SOURCE = TypeId.of("bandybus_topolib_test", "source");
    private static final TypeId SINK = TypeId.of("bandybus_topolib_test", "sink");
    private static final ResourceKey KEY = ResourceKey.of("bandybus_topolib_test", "unit");
    private static final Map<BlockPos, TestStorage> STORAGES = new HashMap<BlockPos, TestStorage>();
    private static boolean finished;

    private TopolibSelfTest() {
    }

    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (finished || event.phase != TickEvent.Phase.END
                || !Boolean.getBoolean("topolib.selftest")) {
            return;
        }
        net.minecraft.server.MinecraftServer server =
                net.minecraftforge.fml.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null || server.getTickCount() < 40) {
            return;
        }
        finished = true;
        int failures;
        try {
            failures = run(server);
        } catch (RuntimeException exception) {
            exception.printStackTrace();
            log("exception=" + exception);
            failures = 1;
        }
        log("failures=" + failures);
        log("DONE");
        server.halt(false);
    }

    private static int run(MinecraftServer server) {
        int failures = 0;
        ServerWorld level = server.getLevel(net.minecraft.world.World.OVERWORLD);
        if (level == null) {
            return 1;
        }
        BlockPos base = level.getSharedSpawnPos();
        BlockPos sourcePos = base.offset(0, 0, 1);
        BlockPos sinkPos = base.offset(2, 0, 1);
        STORAGES.put(sourcePos, new TestStorage(100L, 100L));
        STORAGES.put(sinkPos, new TestStorage(100L, 0L));
        TopolibApi.addStorageResolver((lvl, pos) -> STORAGES.get(pos));
        ensureTypes();
        Topology topology = TopolibServer.topology(server);
        for (NodePos node : topology.nodes()) {
            topology.unregister(node);
        }
        NodePos source = TopolibServer.posOf(level, sourcePos);
        NodePos sink = TopolibServer.posOf(level, sinkPos);
        failures += check("register_source", topology.register(source,
                TopolibApi.nodeTypes().require(SOURCE), null));
        failures += check("register_sink", topology.register(sink,
                TopolibApi.nodeTypes().require(SINK), null));
        failures += check("connect", topology.connect(source, sink).name().equals("OK"));
        topology.settle();
        failures += check("sink_buffer=" + topology.nodeBuffer(sink),
                topology.nodeBuffer(sink) == 100L);
        failures += check("source_empty=" + STORAGES.get(sourcePos).amount(),
                STORAGES.get(sourcePos).amount() == 0L);
        DataStore store = TopolibSavedData.storeFor(level, TopolibServer.SAVE_NAME);
        topology.saveTo(store, TopolibServer.SAVE_NAME);
        failures += check("reload", topology.loadFrom(store, TopolibServer.SAVE_NAME));
        failures += check("nodes_after_reload=" + topology.nodeCount(), topology.nodeCount() >= 2);
        return failures;
    }

    private static void ensureTypes() {
        if (TopolibApi.nodeTypes().get(SOURCE) == null) {
            TopolibApi.registerNodeType(NodeType.builder(SOURCE, LocalizedText.literal("selftest source"))
                    .roles(NodeRole.OFFER)
                    .linkRule(LinkRule.outbound(SINK))
                    .defaultSettings(NodeSettings.DEFAULT)
                    .build());
        }
        if (TopolibApi.nodeTypes().get(SINK) == null) {
            TopolibApi.registerNodeType(NodeType.builder(SINK, LocalizedText.literal("selftest sink"))
                    .roles(NodeRole.ACCEPT)
                    .linkRule(LinkRule.inbound(SOURCE))
                    .build());
        }
    }

    private static int check(String name, boolean ok) {
        log(name + "   " + (ok ? "[OK]" : "[FAIL]"));
        return ok ? 0 : 1;
    }

    private static void log(String message) {
        org.apache.logging.log4j.LogManager.getLogger("TopolibSelfTest1165").warn(PREFIX + message);
    }

    private static final class TestStorage implements ResourceStorage {
        private final long capacity;
        private long amount;

        private TestStorage(long capacity, long amount) {
            this.capacity = capacity;
            this.amount = amount;
        }

        @Override public ResourceKey key() { return KEY; }
        @Override public long amount() { return amount; }
        @Override public long capacity() { return capacity; }
        @Override public long space() { return capacity - amount; }

        @Override
        public long insert(long requested, boolean simulate) {
            long accepted = Math.min(Math.max(0L, requested), space());
            if (!simulate) {
                amount += accepted;
            }
            return accepted;
        }

        @Override
        public long extract(long requested, boolean simulate) {
            long taken = Math.min(Math.max(0L, requested), amount);
            if (!simulate) {
                amount -= taken;
            }
            return taken;
        }

        @Override public boolean valid() { return true; }
        @Override public boolean creative() { return false; }
        @Override public LocalizedText label() { return LocalizedText.literal("selftest storage"); }
    }
}
