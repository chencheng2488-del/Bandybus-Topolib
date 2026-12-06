package com.bandybus.topolib.adapter.forge.v1_12_2.selftest;

import com.bandybus.topolib.adapter.forge.v1_12_2.api.Forge1122Api;
import com.bandybus.topolib.adapter.forge.v1_12_2.data.Forge1122NbtDataView;
import com.bandybus.topolib.adapter.forge.v1_12_2.data.Forge1122SavedData;
import com.bandybus.topolib.adapter.forge.v1_12_2.world.Forge1122WorldAccess;
import com.bandybus.topolib.api.DataView;
import com.bandybus.topolib.api.LinkRule;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Topology;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

import java.util.HashMap;
import java.util.Map;

/** 无头服务端自测：验证 1.12.2 的适配层和引擎整条链路。 */
public final class Forge1122SelfTest {

    private static final String PREFIX = "[SELFTEST1122] ";

    private Forge1122SelfTest() {
    }

    public static void run(MinecraftServer server, Topology topology,
                           Forge1122SavedData savedData, Forge1122WorldAccess worldAccess) {
        int failures = 0;
        try {
            failures += nbtRoundTrip(savedData);
            failures += topologyRoundTrip(topology, savedData);
            failures += worldAccessCheck(server, worldAccess);
            failures += transferScenario(server, topology, worldAccess);
            failures += containerScenario(server);
            failures += fluidDiscovery(server);
            failures += fluidScenario(server);
        } catch (RuntimeException exception) {
            log("exception=" + exception);
            exception.printStackTrace();
            failures++;
        }
        log("failures=" + failures);
        log("DONE");
    }

    private static int containerScenario(MinecraftServer server) {
        int failures = 0;
        try {
            WorldServer world = server.getWorld(0);
            BlockPos a = new BlockPos(10, 100, 10); BlockPos b = new BlockPos(12, 100, 10);
            world.setBlockState(a, net.minecraft.init.Blocks.CHEST.getDefaultState(), 3);
            world.setBlockState(b, net.minecraft.init.Blocks.CHEST.getDefaultState(), 3);
            net.minecraftforge.items.IItemHandler ha = world.getTileEntity(a).getCapability(net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
            net.minecraftforge.items.IItemHandler hb = world.getTileEntity(b).getCapability(net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
            for (int i = 0; i < ha.getSlots(); i++) ha.extractItem(i, Integer.MAX_VALUE, false);
            for (int i = 0; i < hb.getSlots(); i++) hb.extractItem(i, Integer.MAX_VALUE, false);
            ha.insertItem(0, new net.minecraft.item.ItemStack(net.minecraft.init.Items.DIAMOND, 3), false);
            NodePos na = com.bandybus.topolib.adapter.forge.v1_12_2.api.Forge1122NodeBindings.nodePos(world, a);
            NodePos nb = com.bandybus.topolib.adapter.forge.v1_12_2.api.Forge1122NodeBindings.nodePos(world, b);
            Topology local = new Topology(Forge1122Api.nodeTypes(), com.bandybus.topolib.api.DeclarativeConnectPolicy.INSTANCE,
                new com.bandybus.topolib.core.WorldAccess() {
                    @Override public boolean isLoaded(NodePos p) { return true; }
                    @Override public ResourceStorage storageAt(NodePos p) { return null; }
                }, com.bandybus.topolib.core.TopologySettings.DEFAULT);
            NodeType type = Forge1122Api.nodeTypes().require(com.bandybus.topolib.adapter.forge.v1_12_2.api.Forge1122ContainerDiscovery.CONTAINER);
            local.register(na, type, null); local.register(nb, type, null);
            com.bandybus.topolib.adapter.forge.v1_12_2.api.Forge1122ContainerDiscovery.bindStorage(local, na, world, a);
            com.bandybus.topolib.adapter.forge.v1_12_2.api.Forge1122ContainerDiscovery.bindStorage(local, nb, world, b);
            local.setStackDirection(na, com.bandybus.topolib.api.StackDirection.SOURCE);
            local.setStackDirection(nb, com.bandybus.topolib.api.StackDirection.SINK);
            local.connect(na, nb);
            com.bandybus.topolib.core.TransferReport report = com.bandybus.topolib.core.StackTransport.settle(local);
            failures += check("container_discovery", report.moved() == 3L && hb.getStackInSlot(0).getCount() == 3);
        } catch (Throwable t) { log("container_error=" + t); failures++; }
        return failures;
    }

    private static int fluidScenario(MinecraftServer server) {
        int failures = 0;
        try {
            WorldServer world = server.getWorld(0);
            net.minecraftforge.fluids.FluidTank fa = new net.minecraftforge.fluids.FluidTank(1000);
            net.minecraftforge.fluids.FluidTank fb = new net.minecraftforge.fluids.FluidTank(1000);
            fa.fill(new net.minecraftforge.fluids.FluidStack(net.minecraftforge.fluids.FluidRegistry.WATER, 3), true);
            NodePos na = com.bandybus.topolib.adapter.forge.v1_12_2.api.Forge1122NodeBindings.nodePos(world, new BlockPos(20, 100, 10));
            NodePos nb = com.bandybus.topolib.adapter.forge.v1_12_2.api.Forge1122NodeBindings.nodePos(world, new BlockPos(22, 100, 10));
            Topology local = new Topology(Forge1122Api.nodeTypes(), com.bandybus.topolib.api.DeclarativeConnectPolicy.INSTANCE,
                new com.bandybus.topolib.core.WorldAccess() {
                    @Override public boolean isLoaded(NodePos p) { return true; }
                    @Override public ResourceStorage storageAt(NodePos p) { return null; }
                }, com.bandybus.topolib.core.TopologySettings.DEFAULT);
            NodeType type = Forge1122Api.nodeTypes().require(com.bandybus.topolib.adapter.forge.v1_12_2.api.Forge1122ContainerDiscovery.CONTAINER);
            local.register(na, type, null); local.register(nb, type, null);
            local.setStackStorage(na, new com.bandybus.topolib.adapter.forge.v1_12_2.fluid.Forge1122FluidStackStorageView(fa));
            local.setStackStorage(nb, new com.bandybus.topolib.adapter.forge.v1_12_2.fluid.Forge1122FluidStackStorageView(fb));
            local.setStackDirection(na, com.bandybus.topolib.api.StackDirection.SOURCE);
            local.setStackDirection(nb, com.bandybus.topolib.api.StackDirection.SINK);
            local.connect(na, nb);
            com.bandybus.topolib.core.TransferReport report = com.bandybus.topolib.core.StackTransport.settle(local);
            failures += check("fluid_transport", report.moved() == 3L && fb.getFluidAmount() == 3);
        } catch (Throwable t) { log("fluid_error=" + t); failures++; }
        return failures;
    }

    private static int nbtRoundTrip(Forge1122SavedData savedData) {
        int failures = 0;
        NBTTagCompound root = new NBTTagCompound();
        Forge1122NbtDataView view = new Forge1122NbtDataView(root);
        view.putString("name", "topolib");
        view.putInt("count", 42);
        view.putBoolean("enabled", true);
        view.putLongs("longs", new long[]{1L, 2L, 3L});
        DataView child = view.createChild("child");
        child.putString("nested", "yes");
        view.appendChild("list").putString("v", "entry");

        savedData.save("selftest", view);
        DataView loaded = savedData.load("selftest");
        failures += check("nbt_name", loaded != null
                && "topolib".equals(loaded.getString("name", "")));
        failures += check("nbt_int", loaded != null && loaded.getInt("count", -1) == 42);
        failures += check("nbt_bool", loaded != null && loaded.getBoolean("enabled", false));
        failures += check("nbt_longs", loaded != null
                && loaded.getLongs("longs", new long[0]).length == 3);
        failures += check("nbt_child", loaded != null
                && "yes".equals(loaded.child("child").getString("nested", "")));
        failures += check("nbt_list", loaded != null && loaded.childCount("list") == 1);
        return failures;
    }

    private static int topologyRoundTrip(Topology topology, Forge1122SavedData savedData) {
        int failures = 0;
        topology.saveTo(savedData, "topology_selftest");
        boolean loaded = topology.loadFrom(savedData, "topology_selftest");
        failures += check("topology_load", loaded);
        failures += check("topology_nodes", topology.nodeCount() == 0);
        return failures;
    }

    private static int worldAccessCheck(MinecraftServer server, Forge1122WorldAccess worldAccess) {
        BlockPos spawn = server.getWorld(0).getSpawnPoint();
        NodePos pos = new NodePos(TypeId.of("minecraft", "overworld"),
                spawn.getX(), spawn.getY(), spawn.getZ());
        return check("world_loaded", worldAccess.isLoaded(pos));
    }

    /** 假容器 + 真实 WorldAccess/DataStore，把注册→连接→结算整条链路跑一遍。 */
    private static int transferScenario(MinecraftServer server, Topology topology,
                                        Forge1122WorldAccess worldAccess) {
        int failures = 0;
        WorldServer world = server.getWorld(0);
        BlockPos base = world.getSpawnPoint();
        BlockPos sourcePos = base.add(0, 0, 1);
        BlockPos sinkPos = base.add(2, 0, 1);
        final ResourceKey key = ResourceKey.of("topolib_test", "unit");
        final Map<BlockPos, TestStorage> storages = new HashMap<BlockPos, TestStorage>();
        final TestStorage source = new TestStorage(key, 100L, 100L);
        final TestStorage sink = new TestStorage(key, 100L, 0L);
        storages.put(sourcePos, source);
        storages.put(sinkPos, sink);
        Forge1122Api.addStorageResolver((level, pos) -> storages.get(pos));

        TypeId sourceId = TypeId.of("topolib_test", "source");
        TypeId sinkId = TypeId.of("topolib_test", "sink");
        if (Forge1122Api.nodeTypes().get(sourceId) == null) {
            Forge1122Api.registerNodeType(NodeType.builder(sourceId,
                            com.bandybus.topolib.api.LocalizedText.literal("自测源"))
                    .roles(NodeRole.OFFER)
                    .linkRule(LinkRule.outbound(sinkId))
                    .defaultSettings(NodeSettings.DEFAULT)
                    .build());
        }
        if (Forge1122Api.nodeTypes().get(sinkId) == null) {
            Forge1122Api.registerNodeType(NodeType.builder(sinkId,
                            com.bandybus.topolib.api.LocalizedText.literal("自测汇"))
                    .roles(NodeRole.ACCEPT)
                    .linkRule(LinkRule.inbound(sourceId))
                    .build());
        }
        NodePos sourceNode = Forge1122Api.nodePosOf(world, sourcePos);
        NodePos sinkNode = Forge1122Api.nodePosOf(world, sinkPos);
        topology.register(sourceNode, Forge1122Api.nodeTypes().get(sourceId), null);
        topology.register(sinkNode, Forge1122Api.nodeTypes().get(sinkId), null);
        failures += check("transfer_connect",
                topology.connect(sourceNode, sinkNode).isSuccess());
        topology.settle();
        failures += check("transfer_source_empty", source.amount() == 0L);
        failures += check("transfer_sink_buffer", topology.nodeBuffer(sinkNode) == 100L);
        return failures;
    }

    private static int check(String name, boolean condition) {
        log(name + (condition ? "   [OK]" : "   [FAIL]"));
        return condition ? 0 : 1;
    }

    private static void log(String message) {
        org.apache.logging.log4j.LogManager.getLogger("TopolibSelfTest1122")
                .info(PREFIX + message);
    }

    private static final class TestStorage implements ResourceStorage {
        private final ResourceKey key;
        private final long capacity;
        private long amount;

        private TestStorage(ResourceKey key, long capacity, long amount) {
            this.key = key;
            this.capacity = capacity;
            this.amount = amount;
        }

        @Override
        public ResourceKey key() {
            return key;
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
        public com.bandybus.topolib.api.LocalizedText label() {
            return com.bandybus.topolib.api.LocalizedText.literal("自测容器");
        }
    }
    private static int fluidDiscovery(MinecraftServer server) {
        int failures = 0;
        try {
            net.minecraft.block.Block block = net.minecraftforge.fml.common.registry.ForgeRegistries.BLOCKS.getValue(new net.minecraft.util.ResourceLocation("infwhat", "inf_fluid_generator"));
            if (block == null) { log("fluid_discovery_skip=infwhat_missing"); return 0; }
            net.minecraft.world.WorldServer world = server.getWorld(0);
            net.minecraft.util.math.BlockPos fa = new net.minecraft.util.math.BlockPos(70, 100, 10);
            net.minecraft.util.math.BlockPos fb = new net.minecraft.util.math.BlockPos(72, 100, 10);
            world.setBlockState(fa, block.getDefaultState()); world.setBlockState(fb, block.getDefaultState());
            net.minecraft.tileentity.TileEntity ta = world.getTileEntity(fa); net.minecraft.tileentity.TileEntity tb = world.getTileEntity(fb);
            net.minecraftforge.fluids.capability.IFluidHandler ha = ta.getCapability(net.minecraftforge.fluids.capability.CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
            ha.fill(new net.minecraftforge.fluids.FluidStack(net.minecraftforge.fluids.FluidRegistry.WATER, 3), true);
            NodePos na = com.bandybus.topolib.adapter.forge.v1_12_2.api.Forge1122NodeBindings.nodePos(world, fa);
            NodePos nb = com.bandybus.topolib.adapter.forge.v1_12_2.api.Forge1122NodeBindings.nodePos(world, fb);
            Topology local = new Topology(Forge1122Api.nodeTypes(), com.bandybus.topolib.api.DeclarativeConnectPolicy.INSTANCE,
                new com.bandybus.topolib.core.WorldAccess() {
                    @Override public boolean isLoaded(NodePos p) { return true; }
                    @Override public ResourceStorage storageAt(NodePos p) { return null; }
                }, com.bandybus.topolib.core.TopologySettings.DEFAULT);
            NodeType type = Forge1122Api.nodeTypes().require(com.bandybus.topolib.adapter.forge.v1_12_2.api.Forge1122ContainerDiscovery.CONTAINER);
            local.register(na, type, null); local.register(nb, type, null);
            com.bandybus.topolib.adapter.forge.v1_12_2.api.Forge1122ContainerDiscovery.bindStorage(local, na, world, fa);
            com.bandybus.topolib.adapter.forge.v1_12_2.api.Forge1122ContainerDiscovery.bindStorage(local, nb, world, fb);
            local.setStackDirection(na, com.bandybus.topolib.api.StackDirection.SOURCE); local.setStackDirection(nb, com.bandybus.topolib.api.StackDirection.SINK);
            local.connect(na, nb);
            com.bandybus.topolib.core.TransferReport r = com.bandybus.topolib.core.StackTransport.settle(local);
            failures += check("fluid_discovery=" + r.moved(), r.moved() > 0L);
        } catch (Throwable t) { log("fluid_discovery_error=" + t); failures++; }
        return failures;
}
}
