package com.bandybus.topolib.neoforge12111.discovery;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.neoforge12111.TopolibApi;
import com.bandybus.topolib.neoforge12111.item.ContainerStackStorageView;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.entity.BlockEntity;

/** 1.21.1 NeoForge：带 Container 的方块实体自动登记为多资源节点。 */
public final class ContainerDiscovery {

    public static final TypeId CONTAINER = TypeId.of("bandybus_topolib", "container");

    private ContainerDiscovery() {
    }

    public static void init() {
        if (!TopolibApi.nodeTypes().contains(CONTAINER)) {
            TopolibApi.registerNodeType(NodeType.builder(CONTAINER,
                            LocalizedText.literal("item container"))
                    .roles(NodeRole.STORE)
                    .linkRule(com.bandybus.topolib.api.LinkRule.both(CONTAINER))
                    .build());
        }
        NodeBindings.bindResolver((level, pos) -> {
            BlockEntity blockEntity = level.getBlockEntity(pos);
            return blockEntity instanceof Container ? CONTAINER : null;
        });
    }

    public static void bindStorage(Topology topology, NodePos node, ServerLevel level, BlockPos pos) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity instanceof Container container) {
            topology.setStackStorage(node, new ContainerStackStorageView(container));
        }
    }
}
