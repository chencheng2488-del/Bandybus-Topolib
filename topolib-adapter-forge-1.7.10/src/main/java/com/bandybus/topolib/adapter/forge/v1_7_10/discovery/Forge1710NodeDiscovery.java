package com.bandybus.topolib.adapter.forge.v1_7_10.discovery;

import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.adapter.forge.v1_7_10.Forge1710Api;
import com.bandybus.topolib.adapter.forge.v1_7_10.Forge1710Server;
import com.bandybus.topolib.core.Topology;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.ChunkEvent;

import java.util.Map;

/** 1.7.10 节点发现：区块加载扫 TileEntity，放置/拆除事件维护节点。 */
public final class Forge1710NodeDiscovery {

    private Forge1710NodeDiscovery() {
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.world instanceof WorldServer)) return;
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null || !Forge1710Server.isReady(server)) return;
        WorldServer world = (WorldServer) event.world;
        Topology topology = Forge1710Server.topology(server);
        Map<?, ?> tileEntities = event.getChunk().chunkTileEntityMap;
        for (Object value : tileEntities.values()) {
            if (!(value instanceof TileEntity)) continue;
            TileEntity tile = (TileEntity) value;
            TypeId type = Forge1710NodeBindings.resolve(world, tile.xCoord, tile.yCoord, tile.zCoord);
            register(world, topology, tile.xCoord, tile.yCoord, tile.zCoord, type, null);
        }
    }

    @SubscribeEvent
    public static void onBlockPlace(BlockEvent.PlaceEvent event) {
        if (!(event.world instanceof WorldServer)) return;
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null || !Forge1710Server.isReady(server)) return;
        handlePlace((WorldServer) event.world, event.x, event.y, event.z, event.player);
    }

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.world instanceof WorldServer)) return;
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null || !Forge1710Server.isReady(server)) return;
        Topology topology = Forge1710Server.topology(server);
        NodePos node = Forge1710NodeBindings.nodePos((WorldServer) event.world,
                event.x, event.y, event.z);
        if (topology.isRegistered(node)) topology.unregister(node);
    }

    public static boolean handlePlace(WorldServer world, int x, int y, int z,
                                   net.minecraft.entity.player.EntityPlayer player) {
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null || !Forge1710Server.isReady(server)) return false;
        TypeId type = Forge1710NodeBindings.resolve(world, x, y, z);
        java.util.UUID owner = player == null ? null : player.getUniqueID();
        return register(world, Forge1710Server.topology(server), x, y, z, type, owner);
    }

    public static boolean register(WorldServer world, Topology topology,
                                   int x, int y, int z, TypeId type, java.util.UUID owner) {
        if (type == null) return false;
        NodeType resolved = Forge1710Api.nodeTypes().get(type);
        if (resolved == null) return false;
        NodePos node = Forge1710NodeBindings.nodePos(world, x, y, z);
        if (topology.isRegistered(node)) return false;
        if (!topology.register(node, resolved, owner)) return false;
        bindStack(world, topology, node, x, y, z);
        return true;
    }
    private static void bindStack(WorldServer world, Topology topology, NodePos node, int x, int y, int z) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile == null) return;
        com.bandybus.topolib.api.StackStorage items = tile instanceof net.minecraft.inventory.IInventory
                ? new com.bandybus.topolib.adapter.forge.v1_7_10.stack.InventoryStackStorageView((net.minecraft.inventory.IInventory) tile) : null;
        com.bandybus.topolib.api.StackStorage fluids = tile instanceof net.minecraftforge.fluids.IFluidHandler
                ? new com.bandybus.topolib.adapter.forge.v1_7_10.stack.FluidStackStorageView((net.minecraftforge.fluids.IFluidHandler) tile) : null;
        if (items != null && fluids != null) {
            topology.setStackStorage(node, new com.bandybus.topolib.adapter.forge.v1_7_10.stack.CombinedStackStorage(items, fluids, com.bandybus.topolib.api.LocalizedText.literal("item/fluid container")));
        } else if (items != null) {
            topology.setStackStorage(node, items);
        } else if (fluids != null) {
            topology.setStackStorage(node, fluids);
        }
    }
}
