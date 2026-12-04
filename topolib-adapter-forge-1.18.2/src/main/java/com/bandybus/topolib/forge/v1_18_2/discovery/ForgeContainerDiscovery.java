package com.bandybus.topolib.forge.v1_18_2.discovery;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.StackStorage;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.forge.v1_18_2.TopolibApi;
import com.bandybus.topolib.forge.v1_18_2.fluid.FluidStackStorageView;
import com.bandybus.topolib.forge.v1_18_2.item.ItemStackStorageView;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;

/** 把带 Forge 物品/流体 capability 的方块实体自动登记为多资源容器节点。 */
public final class ForgeContainerDiscovery {

    public static final TypeId CONTAINER = TypeId.of("bandybus_topolib", "container");

    private ForgeContainerDiscovery() {
    }

    public static void init() {
        if (!TopolibApi.nodeTypes().contains(CONTAINER)) {
            TopolibApi.registerNodeType(NodeType.builder(CONTAINER,
                            LocalizedText.literal("item/fluid container"))
                    .roles(NodeRole.STORE)
                    .linkRule(com.bandybus.topolib.api.LinkRule.both(CONTAINER))
                    .build());
        }
        NodeBindings.bindResolver((level, pos) -> hasContainer(level, pos) ? CONTAINER : null);
    }

    private static boolean hasContainer(ServerLevel level, BlockPos pos) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity == null) {
            return false;
        }
        return blockEntity.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY).isPresent()
                || blockEntity.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY).isPresent();
    }

    public static void bindStorage(Topology topology, NodePos node, ServerLevel level, BlockPos pos) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity == null) {
            return;
        }
        IItemHandler items = blockEntity.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY)
                .resolve().orElse(null);
        IFluidHandler fluids = blockEntity.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY)
                .resolve().orElse(null);
        StackStorage storage;
        if (items != null && fluids != null) {
            storage = new CombinedStackStorage(
                    new ItemStackStorageView(items),
                    new FluidStackStorageView(fluids),
                    LocalizedText.literal("item/fluid container"));
        } else if (items != null) {
            storage = new ItemStackStorageView(items);
        } else if (fluids != null) {
            storage = new FluidStackStorageView(fluids);
        } else {
            return;
        }
        topology.setStackStorage(node, storage);
    }
}
