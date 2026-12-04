package com.bandybus.topolib.forge.discovery;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.forge.TopolibApi;
import com.bandybus.topolib.forge.item.ContainerStackStorageView;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class ContainerDiscovery {
    public static final TypeId CONTAINER = TypeId.of("bandybus_topolib", "container");
    private ContainerDiscovery() {}
    public static void init() {
        if (!TopolibApi.nodeTypes().contains(CONTAINER)) {
            TopolibApi.registerNodeType(NodeType.builder(CONTAINER,
                LocalizedText.literal("item container")).roles(NodeRole.STORE)
                .linkRule(com.bandybus.topolib.api.LinkRule.both(CONTAINER)).build());
        }
        NodeBindings.bindResolver((level, pos) -> {
            BlockEntity be = level.getBlockEntity(pos);
            return be instanceof Container ? CONTAINER : null;
        });
    }
    public static void bindStorage(Topology topology, NodePos node, ServerLevel level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof Container container) {
            topology.setStackStorage(node, new ContainerStackStorageView(container));
        }
    }
}