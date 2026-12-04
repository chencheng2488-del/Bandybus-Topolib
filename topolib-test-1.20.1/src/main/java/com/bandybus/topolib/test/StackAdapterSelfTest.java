package com.bandybus.topolib.test;

import com.bandybus.topolib.api.ResourceStack;
import com.bandybus.topolib.forge.fluid.FluidStackStorageView;
import com.bandybus.topolib.forge.item.ItemStackStorageView;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import net.minecraftforge.items.ItemStackHandler;

/** 1.20.1 真实 Forge 容器适配器自测：ItemStackHandler + FluidTank。 */
final class StackAdapterSelfTest {

    private StackAdapterSelfTest() {
    }

    static void run(net.minecraft.server.level.ServerLevel level) {
        boolean itemOk = false;
        boolean fluidOk = false;
        try {
            ItemStackHandler items = new ItemStackHandler(2);
            items.setStackInSlot(0, new ItemStack(Items.DIAMOND, 3));
            items.setStackInSlot(1, new ItemStack(Items.EMERALD, 2));
            ItemStackStorageView view = new ItemStackStorageView(items);
            itemOk = view.contents().size() == 2
                    && view.extract(com.bandybus.topolib.api.ResourceKey.of("minecraft", "diamond"),
                    "", 2L, false).amount() == 2L
                    && view.extract(com.bandybus.topolib.api.ResourceKey.of("minecraft", "emerald"),
                    "", 2L, false).amount() == 2L;
            for (ResourceStack stack : view.contents()) {
                if (stack.amount() <= 0L) {
                    itemOk = false;
                }
            }
        } catch (Throwable throwable) {
            System.out.println("[STACKTEST] item_error " + throwable);
        }
        try {
            FluidTank tank = new FluidTank(1000);
            tank.fill(new FluidStack(Fluids.WATER, 500), net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            FluidStackStorageView view = new FluidStackStorageView(tank);
            fluidOk = view.contents().size() == 1
                    && view.extract(com.bandybus.topolib.api.ResourceKey.of("minecraft", "water"),
                    "", 200L, false).amount() == 200L
                    && tank.getFluidAmount() == 300;
        } catch (Throwable throwable) {
            System.out.println("[STACKTEST] fluid_error " + throwable);
        }
        boolean discoveryOk = false;
        try {
            net.minecraft.core.BlockPos sourcePos = new net.minecraft.core.BlockPos(0, 100, 0);
            net.minecraft.core.BlockPos sinkPos = new net.minecraft.core.BlockPos(2, 100, 0);
            level.setBlock(sourcePos, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState(), 3);
            level.setBlock(sinkPos, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState(), 3);
            com.bandybus.topolib.api.TypeId type = com.bandybus.topolib.forge.discovery.NodeBindings.resolve(level, sourcePos);
            com.bandybus.topolib.api.NodeTypes types = com.bandybus.topolib.forge.TopolibApi.nodeTypes();
            com.bandybus.topolib.core.Topology topology = new com.bandybus.topolib.core.Topology(types,
                    com.bandybus.topolib.api.DeclarativeConnectPolicy.INSTANCE,
                    new com.bandybus.topolib.core.WorldAccess() {
                        @Override public boolean isLoaded(com.bandybus.topolib.api.NodePos pos) { return true; }
                        @Override public com.bandybus.topolib.api.ResourceStorage storageAt(com.bandybus.topolib.api.NodePos pos) { return null; }
                    }, com.bandybus.topolib.core.TopologySettings.DEFAULT);
            com.bandybus.topolib.api.NodePos sourceNode = com.bandybus.topolib.forge.discovery.NodeBindings.nodePos(level, sourcePos);
            com.bandybus.topolib.api.NodePos sinkNode = com.bandybus.topolib.forge.discovery.NodeBindings.nodePos(level, sinkPos);
            boolean r1 = topology.register(sourceNode, types.require(type), null);
            boolean r2 = topology.register(sinkNode, types.require(type), null);
            System.out.println("[STACKTEST] register=" + r1 + "/" + r2
                    + " networkAt=" + topology.networkAt(sourceNode)
                    + " nodes=" + topology.nodes().size());
            com.bandybus.topolib.forge.discovery.ForgeContainerDiscovery.bindStorage(topology, sourceNode, level, sourcePos);
            com.bandybus.topolib.forge.discovery.ForgeContainerDiscovery.bindStorage(topology, sinkNode, level, sinkPos);
            net.minecraftforge.items.IItemHandler sourceItems = level.getBlockEntity(sourcePos)
                    .getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER).resolve().orElse(null);
            if (sourceItems != null) {
                for (int slot = 0; slot < sourceItems.getSlots(); slot++) {
                    sourceItems.extractItem(slot, Integer.MAX_VALUE, false);
                }
                net.minecraftforge.items.IItemHandler sinkClean = level.getBlockEntity(sinkPos)
                        .getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER).resolve().orElse(null);
                if (sinkClean != null) {
                    for (int slot = 0; slot < sinkClean.getSlots(); slot++) {
                        sinkClean.extractItem(slot, Integer.MAX_VALUE, false);
                    }
                }
                topology.setStackDirection(sourceNode, com.bandybus.topolib.api.StackDirection.SOURCE);
                topology.setStackDirection(sinkNode, com.bandybus.topolib.api.StackDirection.SINK);
                sourceItems.insertItem(0, new ItemStack(Items.DIAMOND, 3), false);
                System.out.println("[STACKTEST] storage=" + topology.stackStorageAt(sourceNode)
                        + " contents=" + (topology.stackStorageAt(sourceNode) == null ? "null"
                        : topology.stackStorageAt(sourceNode).contents()));
                com.bandybus.topolib.api.ConnectResult connected = topology.connect(sourceNode, sinkNode);
                System.out.println("[STACKTEST] edgeTo=" + topology.linksFrom(sourceNode).get(0).to);
                System.out.println("[STACKTEST] directInsert=" + topology.stackStorageAt(sinkNode).insert(
                        new com.bandybus.topolib.api.ResourceStack(
                                com.bandybus.topolib.api.ResourceKey.of("minecraft", "diamond"), "", 1L), true));
                System.out.println("[STACKTEST] registered=" + topology.isRegistered(sourceNode)
                        + "/" + topology.isRegistered(sinkNode) + " nodes=" + topology.nodes().size()
                        + " networkAt=" + topology.networkAt(sourceNode));
                System.out.println("[STACKTEST] sinkStorage=" + topology.stackStorageAt(sinkNode)
                        + " sinkContents=" + (topology.stackStorageAt(sinkNode) == null ? "null"
                        : topology.stackStorageAt(sinkNode).contents())
                        + " links=" + topology.linksFrom(sourceNode).size());
                com.bandybus.topolib.core.TransferReport report = com.bandybus.topolib.core.StackTransport.settle(topology);
                net.minecraftforge.items.IItemHandler sinkItems = level.getBlockEntity(sinkPos)
                        .getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER).resolve().orElse(null);
                System.out.println("[STACKTEST] debug type=" + type + " connected=" + connected
                        + " moved=" + report.moved()
                        + " sinkCount=" + (sinkItems == null ? -1 : sinkItems.getStackInSlot(0).getCount()));
                discoveryOk = type != null && connected == com.bandybus.topolib.api.ConnectResult.OK
                        && report.moved() == 3L && sinkItems != null
                        && sinkItems.getStackInSlot(0).getCount() == 3;
            }
        } catch (Throwable throwable) {
            System.out.println("[STACKTEST] discovery_error " + throwable);
        }
        boolean fluidDiscoveryOk = false;
        try {
            net.minecraft.core.BlockPos a = new net.minecraft.core.BlockPos(4, 100, 0);
            net.minecraft.core.BlockPos b = new net.minecraft.core.BlockPos(6, 100, 0);
            level.setBlock(a, TestMod.TANK_BLOCK.get().defaultBlockState(), 3);
            level.setBlock(b, TestMod.TANK_BLOCK.get().defaultBlockState(), 3);
            var src = level.getBlockEntity(a).getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER).resolve().orElse(null);
            var dst = level.getBlockEntity(b).getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER).resolve().orElse(null);
            if (src != null && dst != null) {
                src.fill(new net.minecraftforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 3),
                        net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
                var nodeA = com.bandybus.topolib.forge.discovery.NodeBindings.nodePos(level, a);
                var nodeB = com.bandybus.topolib.forge.discovery.NodeBindings.nodePos(level, b);
                var fluidTopology = new com.bandybus.topolib.core.Topology(com.bandybus.topolib.forge.TopolibApi.nodeTypes(),
                        com.bandybus.topolib.api.DeclarativeConnectPolicy.INSTANCE, new com.bandybus.topolib.core.WorldAccess() {
                            @Override public boolean isLoaded(com.bandybus.topolib.api.NodePos pos) { return true; }
                            @Override public com.bandybus.topolib.api.ResourceStorage storageAt(com.bandybus.topolib.api.NodePos pos) { return null; }
                        }, com.bandybus.topolib.core.TopologySettings.DEFAULT);
                var type = com.bandybus.topolib.forge.discovery.ForgeContainerDiscovery.CONTAINER;
                fluidTopology.register(nodeA, com.bandybus.topolib.forge.TopolibApi.nodeTypes().require(type), null);
                fluidTopology.register(nodeB, com.bandybus.topolib.forge.TopolibApi.nodeTypes().require(type), null);
                com.bandybus.topolib.forge.discovery.ForgeContainerDiscovery.bindStorage(fluidTopology, nodeA, level, a);
                com.bandybus.topolib.forge.discovery.ForgeContainerDiscovery.bindStorage(fluidTopology, nodeB, level, b);
                fluidTopology.setStackDirection(nodeA, com.bandybus.topolib.api.StackDirection.SOURCE);
                fluidTopology.setStackDirection(nodeB, com.bandybus.topolib.api.StackDirection.SINK);
                fluidTopology.connect(nodeA, nodeB);
                com.bandybus.topolib.core.TransferReport r = com.bandybus.topolib.core.StackTransport.settle(fluidTopology);
                fluidDiscoveryOk = r.moved() == 3L && dst.getFluidInTank(0).getAmount() == 3;
            }
        } catch (Throwable throwable) {
            System.out.println("[STACKTEST] fluid_discovery_error " + throwable);
        }
        boolean filterOk = false;
        try {
            net.minecraftforge.items.ItemStackHandler sa = new net.minecraftforge.items.ItemStackHandler(1);
            net.minecraftforge.items.ItemStackHandler sb = new net.minecraftforge.items.ItemStackHandler(1);
            sa.setStackInSlot(0, new ItemStack(Items.DIAMOND, 3));
            com.bandybus.topolib.api.NodePos na = com.bandybus.topolib.forge.discovery.NodeBindings.nodePos(level, new net.minecraft.core.BlockPos(30, 100, 0));
            com.bandybus.topolib.api.NodePos nb = com.bandybus.topolib.forge.discovery.NodeBindings.nodePos(level, new net.minecraft.core.BlockPos(32, 100, 0));
            com.bandybus.topolib.core.Topology local = new com.bandybus.topolib.core.Topology(
                com.bandybus.topolib.forge.TopolibApi.nodeTypes(), com.bandybus.topolib.api.DeclarativeConnectPolicy.INSTANCE,
                new com.bandybus.topolib.core.WorldAccess() {
                    @Override public boolean isLoaded(com.bandybus.topolib.api.NodePos p) { return true; }
                    @Override public com.bandybus.topolib.api.ResourceStorage storageAt(com.bandybus.topolib.api.NodePos p) { return null; }
                }, com.bandybus.topolib.core.TopologySettings.DEFAULT);
            var type = com.bandybus.topolib.forge.TopolibApi.nodeTypes().require(com.bandybus.topolib.forge.discovery.ForgeContainerDiscovery.CONTAINER);
            local.register(na, type, null); local.register(nb, type, null);
            local.setStackStorage(na, new ItemStackStorageView(sa)); local.setStackStorage(nb, new ItemStackStorageView(sb));
            local.setStackDirection(na, com.bandybus.topolib.api.StackDirection.SOURCE); local.setStackDirection(nb, com.bandybus.topolib.api.StackDirection.SINK);
            local.setNodeFilter(na, com.bandybus.topolib.api.NodeFilterSpec.builder().denyResource(com.bandybus.topolib.api.ResourceKey.of("minecraft", "diamond")).build());
            local.connect(na, nb);
            var r = com.bandybus.topolib.core.StackTransport.settle(local);
            filterOk = r.moved() == 0L && sb.getStackInSlot(0).isEmpty();
            System.out.println("[STACKTEST] source_filter_moved=" + r.moved() + " ok=" + filterOk);
        } catch (Throwable throwable) { System.out.println("[STACKTEST] filter_error " + throwable); }
        System.out.println("[STACKTEST] filter_ok=" + filterOk);
        boolean targetFilter = false;
        try {
            net.minecraftforge.items.ItemStackHandler ta = new net.minecraftforge.items.ItemStackHandler(1);
            net.minecraftforge.items.ItemStackHandler tb = new net.minecraftforge.items.ItemStackHandler(1);
            ta.setStackInSlot(0, new ItemStack(Items.DIAMOND, 3));
            com.bandybus.topolib.api.NodePos na = com.bandybus.topolib.forge.discovery.NodeBindings.nodePos(level, new net.minecraft.core.BlockPos(34, 100, 0));
            com.bandybus.topolib.api.NodePos nb = com.bandybus.topolib.forge.discovery.NodeBindings.nodePos(level, new net.minecraft.core.BlockPos(36, 100, 0));
            com.bandybus.topolib.core.Topology local = new com.bandybus.topolib.core.Topology(com.bandybus.topolib.forge.TopolibApi.nodeTypes(),
                com.bandybus.topolib.api.DeclarativeConnectPolicy.INSTANCE, new com.bandybus.topolib.core.WorldAccess() {
                    @Override public boolean isLoaded(com.bandybus.topolib.api.NodePos p) { return true; }
                    @Override public com.bandybus.topolib.api.ResourceStorage storageAt(com.bandybus.topolib.api.NodePos p) { return null; }
                }, com.bandybus.topolib.core.TopologySettings.DEFAULT);
            var type = com.bandybus.topolib.forge.TopolibApi.nodeTypes().require(com.bandybus.topolib.forge.discovery.ForgeContainerDiscovery.CONTAINER);
            local.register(na, type, null); local.register(nb, type, null);
            local.setStackStorage(na, new ItemStackStorageView(ta)); local.setStackStorage(nb, new ItemStackStorageView(tb));
            local.setStackDirection(na, com.bandybus.topolib.api.StackDirection.SOURCE); local.setStackDirection(nb, com.bandybus.topolib.api.StackDirection.SINK);
            local.setNodeFilter(nb, com.bandybus.topolib.api.NodeFilterSpec.builder().denyResource(com.bandybus.topolib.api.ResourceKey.of("minecraft", "diamond")).build());
            local.connect(na, nb);
            var r = com.bandybus.topolib.core.StackTransport.settle(local);
            targetFilter = r.moved() == 0L && tb.getStackInSlot(0).isEmpty();
            System.out.println("[STACKTEST] target_filter_moved=" + r.moved() + " ok=" + targetFilter);
        } catch (Throwable throwable) { System.out.println("[STACKTEST] target_filter_error " + throwable); }
        System.out.println("[STACKTEST] target_filter_ok=" + targetFilter);
        System.out.println("[STACKTEST] item_ok=" + itemOk + " fluid_ok=" + fluidOk + " discovery_ok=" + discoveryOk
                + " fluid_discovery_ok=" + fluidDiscoveryOk);
    }
}
