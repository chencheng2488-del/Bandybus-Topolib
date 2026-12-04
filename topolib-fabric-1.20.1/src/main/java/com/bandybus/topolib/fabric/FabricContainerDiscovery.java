package com.bandybus.topolib.fabric;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.fabric.item.ContainerStackStorageView;
import com.bandybus.topolib.fabric.fluid.FluidStackStorageView;
import com.bandybus.topolib.fabric.stack.CombinedStackStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class FabricContainerDiscovery {
    public static final TypeId CONTAINER = TypeId.of("bandybus_topolib", "container");
    private FabricContainerDiscovery() {}
    public static void init() {
        if (!TopolibFabricApi.nodeTypes().contains(CONTAINER)) {
            TopolibFabricApi.registerNodeType(NodeType.builder(CONTAINER,
                    LocalizedText.literal("item container")).roles(NodeRole.STORE)
                    .linkRule(com.bandybus.topolib.api.LinkRule.both(CONTAINER)).build());
        }
        FabricNodeBindings.bindResolver((level, pos) -> {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof Container) return CONTAINER;
            return FluidStorage.SIDED.find(level, pos, null) != null ? CONTAINER : null;
        });
    }
    public static void bindStorage(Topology topology, NodePos node, ServerLevel level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        Storage<FluidVariant> fluid = FluidStorage.SIDED.find(level, pos, null);
        if (be instanceof Container container && fluid != null) {
            topology.setStackStorage(node, new CombinedStackStorage(new ContainerStackStorageView(container), new FluidStackStorageView(fluid), com.bandybus.topolib.api.LocalizedText.literal("container")));
        } else if (be instanceof Container container) {
            topology.setStackStorage(node, new ContainerStackStorageView(container));
        } else if (fluid != null) {
            topology.setStackStorage(node, new FluidStackStorageView(fluid));
        }
    }
}