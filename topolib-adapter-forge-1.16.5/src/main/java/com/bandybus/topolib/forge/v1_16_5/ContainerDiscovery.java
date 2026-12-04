package com.bandybus.topolib.forge.v1_16_5;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.forge.v1_16_5.item.ItemStackStorageView;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.server.ServerWorld;
import net.minecraftforge.items.CapabilityItemHandler;

public final class ContainerDiscovery {
    public static final TypeId CONTAINER = TypeId.of("bandybus_topolib", "container");
    private ContainerDiscovery() {}
    public static void init() {
        if (!TopolibApi.nodeTypes().contains(CONTAINER)) {
            TopolibApi.registerNodeType(NodeType.builder(CONTAINER,
                LocalizedText.literal("item container")).roles(NodeRole.STORE)
                .linkRule(com.bandybus.topolib.api.LinkRule.both(CONTAINER)).build());
        }
        NodeBindings.bindResolver((world, pos) -> {
            TileEntity be = world.getBlockEntity(pos);
            return be != null && be.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY).isPresent()
                ? CONTAINER : null;
        });
    }
    public static void bindStorage(Topology topology, NodePos node, ServerWorld world, BlockPos pos) {
        TileEntity be = world.getBlockEntity(pos);
        if (be == null) return;
        net.minecraftforge.items.IItemHandler handler = be.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY).resolve().orElse(null);
        if (handler != null) topology.setStackStorage(node, new ItemStackStorageView(handler));
    }
}