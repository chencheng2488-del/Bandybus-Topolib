package com.bandybus.topolib.adapter.forge.v1_12_2.api;

import com.bandybus.topolib.adapter.forge.v1_12_2.item.Forge1122StackStorageView;
import com.bandybus.topolib.adapter.forge.v1_12_2.fluid.Forge1122FluidStackStorageView;
import com.bandybus.topolib.adapter.forge.v1_12_2.CombinedStackStorage;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Topology;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.items.CapabilityItemHandler;

public final class Forge1122ContainerDiscovery {
    public static final TypeId CONTAINER = TypeId.of("bandybus_topolib", "container");
    private Forge1122ContainerDiscovery() {}
    public static void init() {
        if (!Forge1122Api.nodeTypes().contains(CONTAINER)) {
            Forge1122Api.registerNodeType(NodeType.builder(CONTAINER,
                LocalizedText.literal("item/fluid container")).roles(NodeRole.STORE)
                .linkRule(com.bandybus.topolib.api.LinkRule.both(CONTAINER)).build());
        }
        Forge1122NodeBindings.bindResolver((world, pos) -> {
            TileEntity tile = world.getTileEntity(pos);
            if (tile == null) return null;
            return tile.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null)
                || tile.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null)
                ? CONTAINER : null;
        });
    }
    public static void bindStorage(Topology topology, NodePos node, WorldServer world, BlockPos pos) {
        TileEntity tile = world.getTileEntity(pos);
        if (tile == null) return;
        net.minecraftforge.items.IItemHandler handler = tile.getCapability(
            CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        IFluidHandler fluid = tile.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
        if (handler != null && fluid != null) {
            topology.setStackStorage(node, new CombinedStackStorage(new Forge1122StackStorageView(handler), new Forge1122FluidStackStorageView(fluid), LocalizedText.literal("item/fluid container")));
        } else if (handler != null) {
            topology.setStackStorage(node, new Forge1122StackStorageView(handler));
        } else if (fluid != null) {
            topology.setStackStorage(node, new Forge1122FluidStackStorageView(fluid));
        }
    }
}