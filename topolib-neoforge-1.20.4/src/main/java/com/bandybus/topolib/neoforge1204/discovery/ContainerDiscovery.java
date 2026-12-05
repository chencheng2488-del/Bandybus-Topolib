package com.bandybus.topolib.neoforge1204.discovery;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.neoforge1204.TopolibApi;
import com.bandybus.topolib.neoforge1204.fluid.FluidStackStorageView;
import com.bandybus.topolib.neoforge1204.stack.ContainerStackStorageView;
import com.bandybus.topolib.neoforge1204.stack.CombinedStackStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** 1.21.1 NeoForge：Container / IFluidHandler 方块自动登记为多资源节点。 */
public final class ContainerDiscovery {

    public static final TypeId CONTAINER = TypeId.of("bandybus_topolib", "container");

    private ContainerDiscovery() {
    }

    public static void init() {
        if (!TopolibApi.nodeTypes().contains(CONTAINER)) {
            TopolibApi.registerNodeType(NodeType.builder(CONTAINER,
                            LocalizedText.literal("item/fluid container"))
                    .roles(NodeRole.STORE)
                    .linkRule(com.bandybus.topolib.api.LinkRule.both(CONTAINER))
                    .build());
        }
        NodeBindings.bindResolver((level, pos) -> {
            BlockEntity blockEntity = level.getBlockEntity(pos);
            if (blockEntity instanceof Container) {
                return CONTAINER;
            }
            return level.getCapability(Capabilities.FluidHandler.BLOCK, pos, null) != null
                    ? CONTAINER : null;
        });
    }

    public static void bindStorage(Topology topology, NodePos node, ServerLevel level, BlockPos pos) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        IFluidHandler fluid = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, null);
        if (blockEntity instanceof Container container && fluid != null) {
            topology.setStackStorage(node, new CombinedStackStorage(
                    new ContainerStackStorageView(container),
                    new FluidStackStorageView(fluid),
                    LocalizedText.literal("item/fluid container")));
        } else if (blockEntity instanceof Container container) {
            topology.setStackStorage(node, new ContainerStackStorageView(container));
        } else if (fluid != null) {
            topology.setStackStorage(node, new FluidStackStorageView(fluid));
        }
    }
}
