package com.bandybus.topolib.neoforge.selftest;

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
import com.bandybus.topolib.neoforge.TopolibApi;
import com.bandybus.topolib.neoforge.TopolibServer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashMap;
import java.util.Map;

/** 1.21.1 NeoForge 无头服务端自测。只有 {@code -Dtopolib.selftest=true} 时运行。 */
public final class TopolibSelfTest {

    private static final String PREFIX = "[SELFTEST1211] ";
    private static final TypeId SOURCE = TypeId.of("bandybus_topolib_test", "source");
    private static final TypeId SINK = TypeId.of("bandybus_topolib_test", "sink");
    private static final ResourceKey KEY = ResourceKey.of("bandybus_topolib_test", "unit");
    private static final Map<BlockPos, TestStorage> STORAGES = new HashMap<BlockPos, TestStorage>();

    private static boolean finished;

    private TopolibSelfTest() {
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        if (finished || !Boolean.getBoolean("topolib.selftest")) {
            return;
        }
        MinecraftServer server = event.getServer();
        if (server.getTickCount() < 40) {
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
        boolean loaded = topology.loadFrom(store, TopolibServer.SAVE_NAME);
        failures += check("reload=" + loaded, loaded);
        failures += check("nodes_after_reload=" + topology.nodeCount(),
                topology.nodeCount() >= 2);
        if (!ContainerDiscoverySelfTest.run(level)) {
            failures++;
        }
        try {
            net.neoforged.neoforge.fluids.capability.templates.FluidTank fa = new net.neoforged.neoforge.fluids.capability.templates.FluidTank(1000);
            net.neoforged.neoforge.fluids.capability.templates.FluidTank fb = new net.neoforged.neoforge.fluids.capability.templates.FluidTank(1000);
            fa.fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 3),
                net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            com.bandybus.topolib.api.NodePos na = com.bandybus.topolib.neoforge.TopolibServer.posOf(level, new net.minecraft.core.BlockPos(20, 100, 10));
            com.bandybus.topolib.api.NodePos nb = com.bandybus.topolib.neoforge.TopolibServer.posOf(level, new net.minecraft.core.BlockPos(22, 100, 10));
            com.bandybus.topolib.core.Topology local = new com.bandybus.topolib.core.Topology(
                com.bandybus.topolib.neoforge.TopolibApi.nodeTypes(), com.bandybus.topolib.api.DeclarativeConnectPolicy.INSTANCE,
                new com.bandybus.topolib.core.WorldAccess() {
                    @Override public boolean isLoaded(com.bandybus.topolib.api.NodePos p) { return true; }
                    @Override public com.bandybus.topolib.api.ResourceStorage storageAt(com.bandybus.topolib.api.NodePos p) { return null; }
                }, com.bandybus.topolib.core.TopologySettings.DEFAULT);
            com.bandybus.topolib.api.NodeType type = com.bandybus.topolib.neoforge.TopolibApi.nodeTypes().require(
                com.bandybus.topolib.neoforge.discovery.ContainerDiscovery.CONTAINER);
            local.register(na, type, null); local.register(nb, type, null);
            local.setStackStorage(na, new com.bandybus.topolib.neoforge.fluid.FluidStackStorageView(fa));
            local.setStackStorage(nb, new com.bandybus.topolib.neoforge.fluid.FluidStackStorageView(fb));
            local.setStackDirection(na, com.bandybus.topolib.api.StackDirection.SOURCE);
            local.setStackDirection(nb, com.bandybus.topolib.api.StackDirection.SINK);
            local.connect(na, nb);
            com.bandybus.topolib.core.TransferReport r = com.bandybus.topolib.core.StackTransport.settle(local);
            failures += check("fluid_transport=" + r.moved(), r.moved() == 3L && fb.getFluidAmount() == 3);
        } catch (Throwable t) { log("fluid_error=" + t); failures++; }
        boolean commandStackmode = false;
        try {
            net.minecraft.core.BlockPos cp = new net.minecraft.core.BlockPos(60, 100, 10);
            level.setBlockAndUpdate(cp, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
            var gtopo = com.bandybus.topolib.neoforge.TopolibServer.topology(level.getServer());
            var cnode = com.bandybus.topolib.neoforge.TopolibServer.posOf(level, cp);
            gtopo.register(cnode, com.bandybus.topolib.neoforge.TopolibApi.nodeTypes().require(com.bandybus.topolib.neoforge.discovery.ContainerDiscovery.CONTAINER), null);
            var profile = new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "stackmode_test");
            var fake = new net.minecraft.server.level.ServerPlayer(level.getServer(), level, profile,
                net.minecraft.server.level.ClientInformation.createDefault());
            fake.setPos(cp.getX() + 0.5, cp.getY(), cp.getZ() + 0.5);
            int result = level.getServer().getCommands().getDispatcher().execute("topolib stackmode source", fake.createCommandSourceStack().withSuppressedOutput());
            commandStackmode = result > 0 && gtopo.stackDirectionAt(cnode) == com.bandybus.topolib.api.StackDirection.SOURCE;
            log("command_stackmode=" + commandStackmode + " dir=" + gtopo.stackDirectionAt(cnode));
        } catch (Throwable t) { log("command_stackmode_error=" + t); }
        log("command_stackmode_ok=" + commandStackmode);
        boolean fluidDiscovery = false;
        try {
            net.minecraft.core.BlockPos fa = new net.minecraft.core.BlockPos(70, 100, 10);
            net.minecraft.core.BlockPos fb = new net.minecraft.core.BlockPos(72, 100, 10);
            level.setBlockAndUpdate(fa, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
            level.setBlockAndUpdate(fb, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
            var bea = level.getBlockEntity(fa);
            var beb = level.getBlockEntity(fb);
            var ta = TestFluidCapability.TANKS.computeIfAbsent(bea, ignored -> new net.neoforged.neoforge.fluids.capability.templates.FluidTank(1000));
            var tb = TestFluidCapability.TANKS.computeIfAbsent(beb, ignored -> new net.neoforged.neoforge.fluids.capability.templates.FluidTank(1000));
            ta.fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 3), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            com.bandybus.topolib.api.NodePos na = TopolibServer.posOf(level, fa);
            com.bandybus.topolib.api.NodePos nb = TopolibServer.posOf(level, fb);
            com.bandybus.topolib.core.Topology local = new com.bandybus.topolib.core.Topology(TopolibApi.nodeTypes(),
                com.bandybus.topolib.api.DeclarativeConnectPolicy.INSTANCE, new com.bandybus.topolib.core.WorldAccess() {
                    @Override public boolean isLoaded(com.bandybus.topolib.api.NodePos p) { return true; }
                    @Override public com.bandybus.topolib.api.ResourceStorage storageAt(com.bandybus.topolib.api.NodePos p) { return null; }
                }, com.bandybus.topolib.core.TopologySettings.DEFAULT);
            var type = TopolibApi.nodeTypes().require(com.bandybus.topolib.neoforge.discovery.ContainerDiscovery.CONTAINER);
            local.register(na, type, null); local.register(nb, type, null);
            com.bandybus.topolib.neoforge.discovery.ContainerDiscovery.bindStorage(local, na, level, fa);
            com.bandybus.topolib.neoforge.discovery.ContainerDiscovery.bindStorage(local, nb, level, fb);
            local.setStackDirection(na, com.bandybus.topolib.api.StackDirection.SOURCE);
            local.setStackDirection(nb, com.bandybus.topolib.api.StackDirection.SINK);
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
        log(name + "   " + (ok ? "[OK]" : "[FAIL]"));
        return ok ? 0 : 1;
    }

    private static void log(String message) {
        org.apache.logging.log4j.LogManager.getLogger("TopolibSelfTest1211").warn(PREFIX + message);
    }

    private static final class TestStorage implements ResourceStorage {
        private final long capacity;
        private long amount;

        private TestStorage(long capacity, long amount) {
            this.capacity = capacity;
            this.amount = amount;
        }

        @Override
        public ResourceKey key() {
            return KEY;
        }

        @Override
        public long amount() {
            return amount;
        }

        @Override
        public long capacity() {
            return capacity;
        }

        @Override
        public long space() {
            return capacity - amount;
        }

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

        @Override
        public boolean valid() {
            return true;
        }

        @Override
        public boolean creative() {
            return false;
        }

        @Override
        public LocalizedText label() {
            return LocalizedText.literal("selftest storage");
        }
    }
}
