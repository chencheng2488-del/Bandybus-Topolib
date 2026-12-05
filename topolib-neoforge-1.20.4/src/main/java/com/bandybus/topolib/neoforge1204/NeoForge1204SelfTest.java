package com.bandybus.topolib.neoforge1204;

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
import com.bandybus.topolib.neoforge1204.discovery.NodeBindings;
import com.bandybus.topolib.neoforge1204.discovery.NodeDiscovery;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.event.TickEvent;



import java.util.HashMap;
import java.util.Map;

/** NeoForge 1.20.1 无头服务端自测。 */
public final class NeoForge1204SelfTest {

    private static final String PREFIX = "[SELFTESTNEO1204] ";
    private static final TypeId SOURCE = TypeId.of("bandybus_topolib_test", "source");
    private static final TypeId SINK = TypeId.of("bandybus_topolib_test", "sink");
    private static final TypeId UI_TYPE = TypeId.of("bandybus_topolib_test", "discovery");
    private static final ResourceKey KEY = ResourceKey.of("bandybus_topolib_test", "unit");
    private static final Map<BlockPos, TestStorage> STORAGES = new HashMap<>();
    private static int ticks;
    private static boolean finished;

    private NeoForge1204SelfTest() {
    }

        public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || finished
                || !Boolean.getBoolean("topolib.selftest")) {
            return;
        }
        if (++ticks < 40 || !TopolibServer.isReady(event.getServer())) {
            return;
        }
        finished = true;
        int failures;
        try {
            failures = run(event.getServer().overworld());
        } catch (RuntimeException exception) {
            exception.printStackTrace();
            log("exception=" + exception);
            failures = 1;
        }
        log("failures=" + failures);
        log("DONE");
        if (!Boolean.getBoolean("topolib.keepserver")) {
            event.getServer().halt(false);
        }
    }

    private static int run(ServerLevel level) {
        BlockPos base = level.getSharedSpawnPos();
        BlockPos sourcePos = base.offset(0, 0, 1);
        BlockPos sinkPos = base.offset(2, 0, 1);
        STORAGES.put(sourcePos, new TestStorage(100L, 100L));
        STORAGES.put(sinkPos, new TestStorage(100L, 0L));
        TopolibApi.addStorageResolver((world, pos) -> STORAGES.get(pos));
        ensureTypes();
        Topology topology = TopolibServer.topology(level.getServer());
        for (NodePos node : topology.nodes()) {
            topology.unregister(node);
        }
        NodePos source = TopolibServer.posOf(level, sourcePos);
        NodePos sink = TopolibServer.posOf(level, sinkPos);
        int failures = 0;
        failures += check("register_source", topology.register(source,
                TopolibApi.nodeTypes().require(SOURCE), null));
        failures += check("register_sink", topology.register(sink,
                TopolibApi.nodeTypes().require(SINK), null));
        failures += check("connect", topology.connect(source, sink).isSuccess());
        topology.settle();
        failures += check("sink_buffer=" + topology.nodeBuffer(sink), topology.nodeBuffer(sink) == 100L);
        failures += check("nodes_after_settle=" + topology.nodeCount(), topology.nodeCount() == 2);
        DataStore store = TopolibSavedData.storeFor(level, TopolibServer.SAVE_NAME);
        topology.saveTo(store, TopolibServer.SAVE_NAME);
        failures += check("reload", topology.loadFrom(store, TopolibServer.SAVE_NAME));
        failures += check("nodes_after_reload=" + topology.nodeCount(), topology.nodeCount() >= 2);
        if (TopolibApi.nodeTypes().get(UI_TYPE) == null) {
            TopolibApi.registerNodeType(NodeType.builder(UI_TYPE, LocalizedText.literal("discovery test"))
                    .roles(NodeRole.ACCEPT).build());
        }
        NodeBindings.bindBlock(Blocks.CHEST, UI_TYPE);
        BlockPos chestPos = base.offset(4, 0, 1);
        level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
        NodeDiscovery.onBlockPlace(new BlockEvent.EntityPlaceEvent(
                BlockSnapshot.create(level.dimension(), level, chestPos),
                Blocks.STONE.defaultBlockState(), null));
        failures += check("discovery_place", topology.isRegistered(TopolibServer.posOf(level, chestPos)));
        int commandResult;
        try {
            commandResult = level.getServer().getCommands().getDispatcher().execute(
                    "topolib stats", level.getServer().createCommandSourceStack());
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException exception) {
            commandResult = 0;
        }
        failures += check("linker_item", com.bandybus.topolib.neoforge1204.item.TopolibItems.LINKER.get() != null);
        failures += check("command_stats=" + commandResult, commandResult > 0);
        try {
            net.minecraft.core.BlockPos a = new net.minecraft.core.BlockPos(10, 100, 10);
            net.minecraft.core.BlockPos b = new net.minecraft.core.BlockPos(12, 100, 10);
            level.setBlockAndUpdate(a, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
            level.setBlockAndUpdate(b, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
            net.minecraft.world.Container ca = (net.minecraft.world.Container) level.getBlockEntity(a);
            net.minecraft.world.Container cb = (net.minecraft.world.Container) level.getBlockEntity(b);
            ca.clearContent(); cb.clearContent(); ca.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 3));
            com.bandybus.topolib.api.NodePos na = TopolibServer.posOf(level, a); com.bandybus.topolib.api.NodePos nb = TopolibServer.posOf(level, b);
            com.bandybus.topolib.core.Topology local = new com.bandybus.topolib.core.Topology(TopolibApi.nodeTypes(), com.bandybus.topolib.api.DeclarativeConnectPolicy.INSTANCE,
                new com.bandybus.topolib.core.WorldAccess() {
                    @Override public boolean isLoaded(com.bandybus.topolib.api.NodePos p) { return true; }
                    @Override public com.bandybus.topolib.api.ResourceStorage storageAt(com.bandybus.topolib.api.NodePos p) { return null; }
                }, com.bandybus.topolib.core.TopologySettings.DEFAULT);
            com.bandybus.topolib.api.NodeType type = TopolibApi.nodeTypes().require(com.bandybus.topolib.neoforge1204.discovery.ContainerDiscovery.CONTAINER);
            local.register(na, type, null); local.register(nb, type, null);
            com.bandybus.topolib.neoforge1204.discovery.ContainerDiscovery.bindStorage(local, na, level, a);
            com.bandybus.topolib.neoforge1204.discovery.ContainerDiscovery.bindStorage(local, nb, level, b);
            local.setStackDirection(na, com.bandybus.topolib.api.StackDirection.SOURCE); local.setStackDirection(nb, com.bandybus.topolib.api.StackDirection.SINK);
            local.connect(na, nb);
            com.bandybus.topolib.core.TransferReport r = com.bandybus.topolib.core.StackTransport.settle(local);
            failures += check("container_discovery=" + r.moved(), r.moved() == 3L && cb.getItem(0).getCount() == 3);
        } catch (Throwable t) { log("container_error=" + t); failures++; }
        try {
            net.neoforged.neoforge.fluids.capability.templates.FluidTank fa = new net.neoforged.neoforge.fluids.capability.templates.FluidTank(1000);
            net.neoforged.neoforge.fluids.capability.templates.FluidTank fb = new net.neoforged.neoforge.fluids.capability.templates.FluidTank(1000);
            fa.fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 3), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            com.bandybus.topolib.api.NodePos na = TopolibServer.posOf(level, new net.minecraft.core.BlockPos(20, 100, 10));
            com.bandybus.topolib.api.NodePos nb = TopolibServer.posOf(level, new net.minecraft.core.BlockPos(22, 100, 10));
            com.bandybus.topolib.core.Topology local = new com.bandybus.topolib.core.Topology(TopolibApi.nodeTypes(), com.bandybus.topolib.api.DeclarativeConnectPolicy.INSTANCE,
                new com.bandybus.topolib.core.WorldAccess() {
                    @Override public boolean isLoaded(com.bandybus.topolib.api.NodePos p) { return true; }
                    @Override public com.bandybus.topolib.api.ResourceStorage storageAt(com.bandybus.topolib.api.NodePos p) { return null; }
                }, com.bandybus.topolib.core.TopologySettings.DEFAULT);
            com.bandybus.topolib.api.NodeType type = TopolibApi.nodeTypes().require(com.bandybus.topolib.neoforge1204.discovery.ContainerDiscovery.CONTAINER);
            local.register(na, type, null); local.register(nb, type, null);
            local.setStackStorage(na, new com.bandybus.topolib.neoforge1204.fluid.FluidStackStorageView(fa));
            local.setStackStorage(nb, new com.bandybus.topolib.neoforge1204.fluid.FluidStackStorageView(fb));
            local.setStackDirection(na, com.bandybus.topolib.api.StackDirection.SOURCE); local.setStackDirection(nb, com.bandybus.topolib.api.StackDirection.SINK);
            local.connect(na, nb);
            com.bandybus.topolib.core.TransferReport r = com.bandybus.topolib.core.StackTransport.settle(local);
            failures += check("fluid_transport=" + r.moved(), r.moved() == 3L && fb.getFluidAmount() == 3);
        } catch (Throwable t) { log("fluid_error=" + t); failures++; }
        boolean fluidDiscovery = false;
        try {
            net.minecraft.core.BlockPos fa = new net.minecraft.core.BlockPos(70, 100, 10); net.minecraft.core.BlockPos fb = new net.minecraft.core.BlockPos(72, 100, 10);
            level.setBlockAndUpdate(fa, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState()); level.setBlockAndUpdate(fb, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
            var bea = level.getBlockEntity(fa); var beb = level.getBlockEntity(fb);
            var ta = com.bandybus.topolib.neoforge1204.selftest.TestFluidCapability.TANKS.computeIfAbsent(bea, ignored -> new net.neoforged.neoforge.fluids.capability.templates.FluidTank(1000));
            var tb = com.bandybus.topolib.neoforge1204.selftest.TestFluidCapability.TANKS.computeIfAbsent(beb, ignored -> new net.neoforged.neoforge.fluids.capability.templates.FluidTank(1000));
            ta.fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 3), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            var na = TopolibServer.posOf(level, fa); var nb = TopolibServer.posOf(level, fb);
            var local = new com.bandybus.topolib.core.Topology(TopolibApi.nodeTypes(), com.bandybus.topolib.api.DeclarativeConnectPolicy.INSTANCE,
                new com.bandybus.topolib.core.WorldAccess() {
                    @Override public boolean isLoaded(com.bandybus.topolib.api.NodePos p) { return true; }
                    @Override public com.bandybus.topolib.api.ResourceStorage storageAt(com.bandybus.topolib.api.NodePos p) { return null; }
                }, com.bandybus.topolib.core.TopologySettings.DEFAULT);
            var type = TopolibApi.nodeTypes().require(com.bandybus.topolib.neoforge1204.discovery.ContainerDiscovery.CONTAINER);
            local.register(na, type, null); local.register(nb, type, null);
            com.bandybus.topolib.neoforge1204.discovery.ContainerDiscovery.bindStorage(local, na, level, fa); com.bandybus.topolib.neoforge1204.discovery.ContainerDiscovery.bindStorage(local, nb, level, fb);
            local.setStackDirection(na, com.bandybus.topolib.api.StackDirection.SOURCE); local.setStackDirection(nb, com.bandybus.topolib.api.StackDirection.SINK);
            local.connect(na, nb);
            var r = com.bandybus.topolib.core.StackTransport.settle(local);
            fluidDiscovery = r.moved() == 3L && tb.getFluidAmount() == 3 && local.stackStorageAt(na) != null;
            log("fluid_discovery=" + fluidDiscovery + " moved=" + r.moved());
        } catch (Throwable t) { log("fluid_discovery_error=" + t); failures++; }
        log("fluid_discovery_ok=" + fluidDiscovery);
        return failures;
    }

    private static void ensureTypes() {
        if (TopolibApi.nodeTypes().get(SOURCE) == null) {
            TopolibApi.registerNodeType(NodeType.builder(SOURCE,
                            LocalizedText.literal("selftest source"))
                    .roles(NodeRole.OFFER)
                    .linkRule(LinkRule.outbound(SINK))
                    .defaultSettings(NodeSettings.DEFAULT)
                    .build());
        }
        if (TopolibApi.nodeTypes().get(SINK) == null) {
            TopolibApi.registerNodeType(NodeType.builder(SINK,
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
        org.apache.logging.log4j.LogManager.getLogger("NeoForge1204SelfTest").warn(PREFIX + message);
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
