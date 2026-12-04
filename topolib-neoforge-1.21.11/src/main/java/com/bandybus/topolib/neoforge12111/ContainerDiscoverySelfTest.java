package com.bandybus.topolib.neoforge12111;

import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.api.StackDirection;
import com.bandybus.topolib.core.StackTransport;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.core.TopologySettings;
import com.bandybus.topolib.core.TransferReport;
import com.bandybus.topolib.core.WorldAccess;
import com.bandybus.topolib.neoforge12111.TopolibApi;
import com.bandybus.topolib.neoforge12111.discovery.ContainerDiscovery;
import com.bandybus.topolib.neoforge12111.discovery.NodeBindings;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** 1.21.1 NeoForge：真实箱子自动发现 + 多资源搬运。 */
final class ContainerDiscoverySelfTest {

    private ContainerDiscoverySelfTest() {
    }

    static boolean run(ServerLevel level) {
        try {
            BlockPos a = new BlockPos(10, 100, 10);
            BlockPos b = new BlockPos(12, 100, 10);
            level.setBlock(a, Blocks.CHEST.defaultBlockState(), 3);
            level.setBlock(b, Blocks.CHEST.defaultBlockState(), 3);
            Container source = (Container) level.getBlockEntity(a);
            Container sink = (Container) level.getBlockEntity(b);
            if (source == null || sink == null) {
                return false;
            }
            source.clearContent();
            sink.clearContent();
            source.setItem(0, new ItemStack(Items.DIAMOND, 3));
            NodePos nodeA = NodeBindings.nodePos(level, a);
            NodePos nodeB = NodeBindings.nodePos(level, b);
            Topology topology = new Topology(TopolibApi.nodeTypes(),
                    DeclarativeConnectPolicy.INSTANCE, new WorldAccess() {
                        @Override public boolean isLoaded(NodePos pos) { return true; }
                        @Override public ResourceStorage storageAt(NodePos pos) { return null; }
                    }, TopologySettings.DEFAULT);
            topology.register(nodeA, TopolibApi.nodeTypes().require(ContainerDiscovery.CONTAINER), null);
            topology.register(nodeB, TopolibApi.nodeTypes().require(ContainerDiscovery.CONTAINER), null);
            ContainerDiscovery.bindStorage(topology, nodeA, level, a);
            ContainerDiscovery.bindStorage(topology, nodeB, level, b);
            topology.setStackDirection(nodeA, StackDirection.SOURCE);
            topology.setStackDirection(nodeB, StackDirection.SINK);
            topology.connect(nodeA, nodeB);
            TransferReport report = StackTransport.settle(topology);
            boolean ok = report.moved() == 3L && sink.getItem(0).getCount() == 3;
            System.out.println("[STACKTEST1211] moved=" + report.moved()
                    + " sink=" + sink.getItem(0).getCount() + " ok=" + ok);
            return ok;
        } catch (Throwable throwable) {
            System.out.println("[STACKTEST1211] error=" + throwable);
            return false;
        }
    }
}
