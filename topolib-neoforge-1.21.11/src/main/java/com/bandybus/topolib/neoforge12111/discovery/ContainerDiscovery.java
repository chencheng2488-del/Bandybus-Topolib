package com.bandybus.topolib.neoforge12111.discovery;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.neoforge12111.TopolibApi;
import com.bandybus.topolib.neoforge12111.fluid.FluidStackStorageView;
import com.bandybus.topolib.neoforge12111.item.ContainerStackStorageView;
import com.bandybus.topolib.neoforge12111.stack.CombinedStackStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

public final class ContainerDiscovery {
    public static final TypeId CONTAINER = TypeId.of("bandybus_topolib", "container");
    private ContainerDiscovery() {}
    public static void init() {
        if (!TopolibApi.nodeTypes().contains(CONTAINER)) {
            TopolibApi.registerNodeType(NodeType.builder(CONTAINER,
                LocalizedText.literal("item/fluid container")).roles(NodeRole.STORE)
                .linkRule(com.bandybus.topolib.api.LinkRule.both(CONTAINER)).build());
        }
        NodeBindings.bindResolver((level, pos) -> {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof Container) return CONTAINER;
            return level.getCapability(Capabilities.Fluid.BLOCK, pos, null) != null ? CONTAINER : null;
        });
    }
    public static void bindStorage(Topology topology, NodePos node, ServerLevel level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        ResourceHandler<FluidResource> fluid = level.getCapability(Capabilities.Fluid.BLOCK, pos, null);
        if (be instanceof Container container && fluid != null) {
            topology.setStackStorage(node, new CombinedStackStorage(new ContainerStackStorageView(container), new FluidStackStorageView(fluid), LocalizedText.literal("item/fluid container")));
        } else if (be instanceof Container container) {
            topology.setStackStorage(node, new ContainerStackStorageView(container));
        } else if (fluid != null) {
            topology.setStackStorage(node, new FluidStackStorageView(fluid));
        }
    }
}