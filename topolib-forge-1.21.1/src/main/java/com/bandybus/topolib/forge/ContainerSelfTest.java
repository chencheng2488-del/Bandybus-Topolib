package com.bandybus.topolib.forge;

import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.api.StackDirection;
import com.bandybus.topolib.core.StackTransport;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.core.TopologySettings;
import com.bandybus.topolib.core.TransferReport;
import com.bandybus.topolib.core.WorldAccess;
import com.bandybus.topolib.forge.discovery.ContainerDiscovery;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public final class ContainerSelfTest {
    private ContainerSelfTest() {}
    public static void run(MinecraftServer server) {
        try {
            ServerLevel level = server.overworld();
            BlockPos a = new BlockPos(10, 100, 10); BlockPos b = new BlockPos(12, 100, 10);
            level.setBlock(a, Blocks.CHEST.defaultBlockState(), 3); level.setBlock(b, Blocks.CHEST.defaultBlockState(), 3);
            Container ca = (Container) level.getBlockEntity(a); Container cb = (Container) level.getBlockEntity(b);
            ca.clearContent(); cb.clearContent(); ca.setItem(0, new ItemStack(Items.DIAMOND, 3));
            NodePos na = TopolibServer.posOf(level, a); NodePos nb = TopolibServer.posOf(level, b);
            Topology local = new Topology(TopolibApi.nodeTypes(), DeclarativeConnectPolicy.INSTANCE, new WorldAccess() {
                @Override public boolean isLoaded(NodePos p) { return true; }
                @Override public ResourceStorage storageAt(NodePos p) { return null; }
            }, TopologySettings.DEFAULT);
            var type = TopolibApi.nodeTypes().require(ContainerDiscovery.CONTAINER);
            local.register(na, type, null); local.register(nb, type, null);
            ContainerDiscovery.bindStorage(local, na, level, a); ContainerDiscovery.bindStorage(local, nb, level, b);
            local.setStackDirection(na, StackDirection.SOURCE); local.setStackDirection(nb, StackDirection.SINK);
            local.connect(na, nb);
            TransferReport r = StackTransport.settle(local);
            org.apache.logging.log4j.LogManager.getLogger("Topolib1211").warn(
                "[STACKTEST1211] moved={} sink={}", r.moved(), cb.getItem(0).getCount());
        } catch (Throwable t) {
            org.apache.logging.log4j.LogManager.getLogger("Topolib1211").warn("[STACKTEST1211] error", t);
        }
    }
}