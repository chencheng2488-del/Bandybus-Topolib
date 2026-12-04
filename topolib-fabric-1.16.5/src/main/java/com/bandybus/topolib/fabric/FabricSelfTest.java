package com.bandybus.topolib.fabric;

import com.bandybus.topolib.api.LinkRule;
import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Topology;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

import java.util.HashMap;
import java.util.Map;

/** Fabric 1.16.5 无头服务端自测。 */
public final class FabricSelfTest {

    private static final String PREFIX = "[SELFTESTFABRIC1165] ";
    private static final TypeId SOURCE = TypeId.of("bandybus_topolib_test", "source");
    private static final TypeId SINK = TypeId.of("bandybus_topolib_test", "sink");
    private static final ResourceKey KEY = ResourceKey.of("bandybus_topolib_test", "unit");
    private static final Map<BlockPos, TestStorage> STORAGES = new HashMap<BlockPos, TestStorage>();
    private static boolean finished;

    private FabricSelfTest() {
    }

    public static void onTick(MinecraftServer server) {
        if (finished || server.getTicks() < 40
                || !"true".equalsIgnoreCase(System.getenv("TOPOLIB_SELFTEST"))) {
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
        server.stop(false);
    }

    private static int run(MinecraftServer server) {
        ServerWorld level = server.getOverworld();
        BlockPos base = level.getSpawnPos();
        BlockPos source = base.add(0, 0, 1);
        BlockPos sink = base.add(2, 0, 1);
        STORAGES.put(source, new TestStorage(100L, 100L));
        STORAGES.put(sink, new TestStorage(100L, 0L));
        TopolibFabricApi.addStorageResolver((world, pos) -> STORAGES.get(pos));
        ensureTypes();
        Topology topology = TopolibFabricServer.topology(server);
        for (NodePos node : topology.nodes()) topology.unregister(node);
        NodePos a = TopolibFabricServer.posOf(level, source);
        NodePos b = TopolibFabricServer.posOf(level, sink);
        int failures = 0;
        failures += check("register_source", topology.register(a,
                TopolibFabricApi.nodeTypes().require(SOURCE), null));
        failures += check("register_sink", topology.register(b,
                TopolibFabricApi.nodeTypes().require(SINK), null));
        failures += check("connect", topology.connect(a, b).isSuccess());
        topology.settle();
        failures += check("sink_buffer=" + topology.nodeBuffer(b), topology.nodeBuffer(b) == 100L);
        failures += check("nodes_after_settle=2", topology.nodeCount() == 2);
        try {
            net.minecraft.util.math.BlockPos chestA = new net.minecraft.util.math.BlockPos(10, 100, 10);
            net.minecraft.util.math.BlockPos chestB = new net.minecraft.util.math.BlockPos(12, 100, 10);
            level.setBlockState(chestA, net.minecraft.block.Blocks.CHEST.getDefaultState(), 3);
            level.setBlockState(chestB, net.minecraft.block.Blocks.CHEST.getDefaultState(), 3);
            net.minecraft.inventory.Inventory ca = (net.minecraft.inventory.Inventory) level.getBlockEntity(chestA);
            net.minecraft.inventory.Inventory cb = (net.minecraft.inventory.Inventory) level.getBlockEntity(chestB);
            ca.clear(); cb.clear();
            ca.setStack(0, new net.minecraft.item.ItemStack(net.minecraft.item.Items.DIAMOND, 3));
            NodePos na = TopolibFabricServer.posOf(level, chestA); NodePos nb = TopolibFabricServer.posOf(level, chestB);
            Topology local = new Topology(TopolibFabricApi.nodeTypes(), com.bandybus.topolib.api.DeclarativeConnectPolicy.INSTANCE,
                new com.bandybus.topolib.core.WorldAccess() {
                    @Override public boolean isLoaded(NodePos p) { return true; }
                    @Override public com.bandybus.topolib.api.ResourceStorage storageAt(NodePos p) { return null; }
                }, com.bandybus.topolib.core.TopologySettings.DEFAULT);
            com.bandybus.topolib.api.NodeType type = TopolibFabricApi.nodeTypes().require(FabricContainerDiscovery.CONTAINER);
            local.register(na, type, null); local.register(nb, type, null);
            FabricContainerDiscovery.bindStorage(local, na, level, chestA); FabricContainerDiscovery.bindStorage(local, nb, level, chestB);
            local.setStackDirection(na, com.bandybus.topolib.api.StackDirection.SOURCE);
            local.setStackDirection(nb, com.bandybus.topolib.api.StackDirection.SINK);
            local.connect(na, nb);
            com.bandybus.topolib.core.TransferReport r = com.bandybus.topolib.core.StackTransport.settle(local);
            log("container_discovery=" + (r.moved() == 3L && cb.getStack(0).getCount() == 3) + " moved=" + r.moved());
        } catch (Throwable t) { log("container_error=" + t); }
        return failures;
    }

    private static void ensureTypes() {
        if (TopolibFabricApi.nodeTypes().get(SOURCE) == null) {
            TopolibFabricApi.registerNodeType(NodeType.builder(SOURCE,
                            LocalizedText.literal("selftest source"))
                    .roles(NodeRole.OFFER)
                    .linkRule(LinkRule.outbound(SINK))
                    .defaultSettings(NodeSettings.DEFAULT)
                    .build());
        }
        if (TopolibFabricApi.nodeTypes().get(SINK) == null) {
            TopolibFabricApi.registerNodeType(NodeType.builder(SINK,
                            LocalizedText.literal("selftest sink"))
                    .roles(NodeRole.ACCEPT)
                    .linkRule(LinkRule.inbound(SOURCE))
                    .build());
        }
    }

    private static int check(String name, boolean ok) {
        log(name + "   [" + (ok ? "OK" : "FAIL") + "]");
        return ok ? 0 : 1;
    }

    private static void log(String message) {
        TopolibFabricMod.LOGGER.warn(PREFIX + message);
    }

    private static final class TestStorage implements ResourceStorage {
        private final long capacity;
        private long amount;

        TestStorage(long capacity, long amount) {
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
            if (!simulate) amount += accepted;
            return accepted;
        }

        @Override
        public long extract(long requested, boolean simulate) {
            long taken = Math.min(Math.max(0L, requested), amount());
            if (!simulate) amount -= taken;
            return taken;
        }

        @Override public boolean valid() { return true; }
        @Override public boolean creative() { return false; }
        @Override public LocalizedText label() { return LocalizedText.literal("selftest storage"); }
    }
}
