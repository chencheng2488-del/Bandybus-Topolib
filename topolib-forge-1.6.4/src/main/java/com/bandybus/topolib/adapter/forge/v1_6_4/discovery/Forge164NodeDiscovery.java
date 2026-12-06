package com.bandybus.topolib.adapter.forge.v1_6_4.discovery;

import com.bandybus.topolib.adapter.forge.v1_6_4.Forge164Runtime;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.TypeId;
import net.minecraftforge.event.ForgeSubscribe;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.ChunkEvent;

import java.util.Map;

/** 1.6.4 自动发现：区块加载扫描 TileEntity，放置/拆除事件维护节点。 */
public final class Forge164NodeDiscovery {

    private Forge164NodeDiscovery() {
    }

    @ForgeSubscribe
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.world instanceof WorldServer)) {
            return;
        }
        WorldServer world = (WorldServer) event.world;
        Map<?, ?> tiles = event.getChunk().chunkTileEntityMap;
        for (Object value : tiles.values()) {
            if (!(value instanceof TileEntity)) {
                continue;
            }
            TileEntity tile = (TileEntity) value;
            register(world, tile.xCoord, tile.yCoord, tile.zCoord);
        }
    }

    @ForgeSubscribe
    public static void onInteract(PlayerInteractEvent event) {
        if (event.action == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK
                && event.entityPlayer != null
                && event.entityPlayer.worldObj instanceof WorldServer) {
            register((WorldServer) event.entityPlayer.worldObj, event.x, event.y, event.z);
        }
    }

    @ForgeSubscribe
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.world instanceof WorldServer)) {
            return;
        }
        Forge164Runtime.unregisterAt((WorldServer) event.world, event.x, event.y, event.z);
    }

    public static boolean register(World world, int x, int y, int z) {
        TypeId type = resolve(world, x, y, z);
        if (type == null) {
            return false;
        }
        NodeType resolved = Forge164Runtime.type(type);
        if (resolved == null) {
            return false;
        }
        NodePos pos = Forge164Runtime.nodePos(world, x, y, z);
        if (Forge164Runtime.topology().isRegistered(pos)) {
            return false;
        }
        return Forge164Runtime.topology().register(pos, resolved, null);
    }

    private static TypeId resolve(World world, int x, int y, int z) {
        TileEntity tile = world.getBlockTileEntity(x, y, z);
        return tile == null ? null : TypeId.of("bandybus_topolib_test", "source");
    }
}
