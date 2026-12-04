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
import com.bandybus.topolib.core.DataStore;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.mc.storage.TopolibSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.util.HashMap;
import java.util.Map;

/** Fabric 无头服务端自测。 */
public final class FabricSelfTest {

    private static final String PREFIX = "[SELFTESTFABRIC] ";
    private static final TypeId SOURCE = TypeId.of("bandybus_topolib_test", "source");
    private static final TypeId SINK = TypeId.of("bandybus_topolib_test", "sink");
    private static final ResourceKey KEY = ResourceKey.of("bandybus_topolib_test", "unit");
    private static final Map<BlockPos, TestStorage> STORAGES = new HashMap<BlockPos, TestStorage>();
    private static boolean finished;

    private FabricSelfTest() {
    }

    public static void onTick(MinecraftServer server) {
        if (finished || !Boolean.getBoolean("topolib.selftest") || server.getTickCount() < 40) {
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
        ServerLevel level = server.overworld();
        BlockPos base = level.getSharedSpawnPos();
        BlockPos sourcePos = base.offset(0, 0, 1);
        BlockPos sinkPos = base.offset(2, 0, 1);
        STORAGES.put(sourcePos, new TestStorage(100L, 100L));
        STORAGES.put(sinkPos, new TestStorage(100L, 0L));
        TopolibFabricApi.addStorageResolver((lvl, pos) -> STORAGES.get(pos));
        ensureTypes();
        Topology topology = TopolibFabricServer.topology(server);
        for (NodePos node : topology.nodes()) {
            topology.unregister(node);
        }
        NodePos source = TopolibFabricServer.posOf(level, sourcePos);
        NodePos sink = TopolibFabricServer.posOf(level, sinkPos);
        failures += check("register_source", topology.register(source,
                TopolibFabricApi.nodeTypes().require(SOURCE), null));
        failures += check("register_sink", topology.register(sink,
                TopolibFabricApi.nodeTypes().require(SINK), null));
        failures += check("connect", topology.connect(source, sink).name().equals("OK"));
        topology.settle();
        failures += check("sink_buffer=" + topology.nodeBuffer(sink),
                topology.nodeBuffer(sink) == 100L);
        failures += check("source_empty=" + STORAGES.get(sourcePos).amount(),
                STORAGES.get(sourcePos).amount() == 0L);
        DataStore store = TopolibSavedData.storeFor(level, TopolibFabricServer.SAVE_NAME);
        topology.saveTo(store, TopolibFabricServer.SAVE_NAME);
        failures += check("reload", topology.loadFrom(store, TopolibFabricServer.SAVE_NAME));
        failures += check("nodes_after_reload=" + topology.nodeCount(), topology.nodeCount() >= 2);
        try {
            BlockPos a = new BlockPos(10, 100, 10); BlockPos b = new BlockPos(12, 100, 10);
            level.setBlockAndUpdate(a, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
            level.setBlockAndUpdate(b, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
            net.minecraft.world.Container ca = (net.minecraft.world.Container) level.getBlockEntity(a);
            net.minecraft.world.Container cb = (net.minecraft.world.Container) level.getBlockEntity(b);
            ca.clearContent(); cb.clearContent();
            ca.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 3));
            NodePos na = TopolibFabricServer.posOf(level, a); NodePos nb = TopolibFabricServer.posOf(level, b);
            Topology local = new Topology(TopolibFabricApi.nodeTypes(),
                com.bandybus.topolib.api.DeclarativeConnectPolicy.INSTANCE,
                new com.bandybus.topolib.core.WorldAccess() {
                    @Override public boolean isLoaded(NodePos p) { return true; }
                    @Override public com.bandybus.topolib.api.ResourceStorage storageAt(NodePos p) { return null; }
                }, com.bandybus.topolib.core.TopologySettings.DEFAULT);
            var type = TopolibFabricApi.nodeTypes().require(FabricContainerDiscovery.CONTAINER);
            local.register(na, type, null); local.register(nb, type, null);
            FabricContainerDiscovery.bindStorage(local, na, level, a);
            FabricContainerDiscovery.bindStorage(local, nb, level, b);
            local.setStackDirection(na, com.bandybus.topolib.api.StackDirection.SOURCE);
            local.setStackDirection(nb, com.bandybus.topolib.api.StackDirection.SINK);
            local.connect(na, nb);
            var r = com.bandybus.topolib.core.StackTransport.settle(local);
            boolean ok = r.moved() == 3L && cb.getItem(0).getCount() == 3;
            log("container_discovery=" + ok + " moved=" + r.moved());
            if (!ok) failures++;
        } catch (Throwable t) { log("container_discovery_error=" + t); failures++; }
        boolean fluidOk = false;
        try {
            var fa = net.fabricmc.fabric.api.transfer.v1.fluid.base.SingleFluidStorage.withFixedCapacity(1000L, () -> { });
            var fb = net.fabricmc.fabric.api.transfer.v1.fluid.base.SingleFluidStorage.withFixedCapacity(1000L, () -> { });
            try (var tx = net.fabricmc.fabric.api.transfer.v1.transaction.Transaction.openOuter()) {
                fa.insert(net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant.of(net.minecraft.world.level.material.Fluids.WATER), 3L, tx);
                tx.commit();
            }
            com.bandybus.topolib.api.NodePos fna = TopolibFabricServer.posOf(level, new net.minecraft.core.BlockPos(20, 100, 10));
            com.bandybus.topolib.api.NodePos fnb = TopolibFabricServer.posOf(level, new net.minecraft.core.BlockPos(22, 100, 10));
            com.bandybus.topolib.core.Topology flocal = new com.bandybus.topolib.core.Topology(TopolibFabricApi.nodeTypes(),
                com.bandybus.topolib.api.DeclarativeConnectPolicy.INSTANCE, new com.bandybus.topolib.core.WorldAccess() {
                    @Override public boolean isLoaded(com.bandybus.topolib.api.NodePos p) { return true; }
                    @Override public com.bandybus.topolib.api.ResourceStorage storageAt(com.bandybus.topolib.api.NodePos p) { return null; }
                }, com.bandybus.topolib.core.TopologySettings.DEFAULT);
            var ftype = TopolibFabricApi.nodeTypes().require(FabricContainerDiscovery.CONTAINER);
            flocal.register(fna, ftype, null); flocal.register(fnb, ftype, null);
            flocal.setStackStorage(fna, new com.bandybus.topolib.fabric.fluid.FluidStackStorageView(fa));
            flocal.setStackStorage(fnb, new com.bandybus.topolib.fabric.fluid.FluidStackStorageView(fb));
            flocal.setStackDirection(fna, com.bandybus.topolib.api.StackDirection.SOURCE);
            flocal.setStackDirection(fnb, com.bandybus.topolib.api.StackDirection.SINK);
            flocal.connect(fna, fnb);
            var fr = com.bandybus.topolib.core.StackTransport.settle(flocal);
            fluidOk = fr.moved() == 3L && fb.getAmount() == 3L;
            log("fluid_transport=" + fluidOk + " moved=" + fr.moved());
        } catch (Throwable t) { log("fluid_error=" + t); }
        log("fluid_ok=" + fluidOk);
        boolean tankOk = false;
        try {
            var tp = new net.minecraft.core.BlockPos(44, 100, 10);
            level.setBlockAndUpdate(tp, com.bandybus.topolib.fabric.testtank.FabricTestTank.BLOCK.defaultBlockState());
            var be = (com.bandybus.topolib.fabric.testtank.TestTankBlockEntity) level.getBlockEntity(tp);
            new com.bandybus.topolib.fabric.fluid.FluidStackStorageView(be.storage).insert(
                new com.bandybus.topolib.api.ResourceStack(com.bandybus.topolib.api.ResourceKey.of("minecraft", "water"), "", 3L), false);
            log("tank_amount=" + be.storage.getAmount() + " fluid=" + be.storage.getResource());
            log("tank_sided=" + net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage.SIDED.find(level, tp, null));
            var tna = TopolibFabricServer.posOf(level, tp);
            var ttopo = new com.bandybus.topolib.core.Topology(TopolibFabricApi.nodeTypes(),
                com.bandybus.topolib.api.DeclarativeConnectPolicy.INSTANCE, new com.bandybus.topolib.core.WorldAccess() {
                    @Override public boolean isLoaded(com.bandybus.topolib.api.NodePos p) { return true; }
                    @Override public com.bandybus.topolib.api.ResourceStorage storageAt(com.bandybus.topolib.api.NodePos p) { return null; }
                }, com.bandybus.topolib.core.TopologySettings.DEFAULT);
            ttopo.register(tna, TopolibFabricApi.nodeTypes().require(FabricContainerDiscovery.CONTAINER), null);
            FabricContainerDiscovery.bindStorage(ttopo, tna, level, tp);
            java.util.List<com.bandybus.topolib.api.ResourceStack> contents = ttopo.stackStorageAt(tna) == null ? java.util.Collections.<com.bandybus.topolib.api.ResourceStack>emptyList() : ttopo.stackStorageAt(tna).contents();
            tankOk = !contents.isEmpty() && contents.get(0).key().equals(com.bandybus.topolib.api.ResourceKey.of("minecraft", "water"));
            log("tank_discovery=" + tankOk + " contents=" + contents);
        } catch (Throwable t) { log("tank_error=" + t); }
        log("tank_ok=" + tankOk);
        boolean tankTransport = false;
        try {
            var p1 = new net.minecraft.core.BlockPos(48, 100, 10); var p2 = new net.minecraft.core.BlockPos(50, 100, 10);
            level.setBlockAndUpdate(p1, com.bandybus.topolib.fabric.testtank.FabricTestTank.BLOCK.defaultBlockState());
            level.setBlockAndUpdate(p2, com.bandybus.topolib.fabric.testtank.FabricTestTank.BLOCK.defaultBlockState());
            var b1 = (com.bandybus.topolib.fabric.testtank.TestTankBlockEntity) level.getBlockEntity(p1);
            var b2 = (com.bandybus.topolib.fabric.testtank.TestTankBlockEntity) level.getBlockEntity(p2);
            new com.bandybus.topolib.fabric.fluid.FluidStackStorageView(b1.storage).insert(new com.bandybus.topolib.api.ResourceStack(com.bandybus.topolib.api.ResourceKey.of("minecraft", "water"), "", 3L), false);
            var n1 = TopolibFabricServer.posOf(level, p1); var n2 = TopolibFabricServer.posOf(level, p2);
            var tt = new com.bandybus.topolib.core.Topology(TopolibFabricApi.nodeTypes(),
                com.bandybus.topolib.api.DeclarativeConnectPolicy.INSTANCE, new com.bandybus.topolib.core.WorldAccess() {
                    @Override public boolean isLoaded(com.bandybus.topolib.api.NodePos p) { return true; }
                    @Override public com.bandybus.topolib.api.ResourceStorage storageAt(com.bandybus.topolib.api.NodePos p) { return null; }
                }, com.bandybus.topolib.core.TopologySettings.DEFAULT);
            var ct = TopolibFabricApi.nodeTypes().require(FabricContainerDiscovery.CONTAINER);
            tt.register(n1, ct, null); tt.register(n2, ct, null);
            FabricContainerDiscovery.bindStorage(tt, n1, level, p1); FabricContainerDiscovery.bindStorage(tt, n2, level, p2);
            tt.setStackDirection(n1, com.bandybus.topolib.api.StackDirection.SOURCE); tt.setStackDirection(n2, com.bandybus.topolib.api.StackDirection.SINK);
            tt.connect(n1, n2);
            var tr = com.bandybus.topolib.core.StackTransport.settle(tt);
            tankTransport = tr.moved() == 3L && b2.storage.getAmount() == 3L;
            log("tank_transport=" + tankTransport + " moved=" + tr.moved());
        } catch (Throwable t) { log("tank_transport_error=" + t); }
        log("tank_transport_ok=" + tankTransport);
        boolean commandStackmode = false;
        try {
            var cp = new net.minecraft.core.BlockPos(60, 100, 10);
            level.setBlockAndUpdate(cp, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
            var gtopo = TopolibFabricServer.topology(server);
            var cnode = TopolibFabricServer.posOf(level, cp);
            gtopo.register(cnode, TopolibFabricApi.nodeTypes().require(FabricContainerDiscovery.CONTAINER), null);
            var profile = new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "stackmode_test");
            var fake = new net.minecraft.server.level.ServerPlayer(server, level, profile);
            fake.setPos(cp.getX() + 0.5, cp.getY(), cp.getZ() + 0.5);
            int result = server.getCommands().getDispatcher().execute("topolib stackmode source", fake.createCommandSourceStack().withSuppressedOutput());
            commandStackmode = result > 0 && gtopo.stackDirectionAt(cnode) == com.bandybus.topolib.api.StackDirection.SOURCE;
            log("command_stackmode=" + commandStackmode + " dir=" + gtopo.stackDirectionAt(cnode));
        } catch (Throwable t) { log("command_stackmode_error=" + t); }
        log("command_stackmode_ok=" + commandStackmode);
        return failures;
    }

    private static void ensureTypes() {
        if (TopolibFabricApi.nodeTypes().get(SOURCE) == null) {
            TopolibFabricApi.registerNodeType(NodeType.builder(SOURCE, LocalizedText.literal("selftest source"))
                    .roles(NodeRole.OFFER)
                    .linkRule(LinkRule.outbound(SINK))
                    .defaultSettings(NodeSettings.DEFAULT)
                    .build());
        }
        if (TopolibFabricApi.nodeTypes().get(SINK) == null) {
            TopolibFabricApi.registerNodeType(NodeType.builder(SINK, LocalizedText.literal("selftest sink"))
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
        org.apache.logging.log4j.LogManager.getLogger("TopolibSelfTestFabric").warn(PREFIX + message);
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
