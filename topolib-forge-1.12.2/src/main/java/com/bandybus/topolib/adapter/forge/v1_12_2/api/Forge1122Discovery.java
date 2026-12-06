package com.bandybus.topolib.adapter.forge.v1_12_2.api;

import com.bandybus.topolib.adapter.forge.v1_12_2.Forge1122Mod;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.api.NodePos;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/** 1.12.2 的节点发现：区块加载时登记、方块拆除时注销。 */
public final class Forge1122Discovery {

    @SubscribeEvent
    public void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getWorld() instanceof WorldServer) || Forge1122Mod.instance() == null
                || Forge1122Mod.instance().topology() == null) {
            return;
        }
        WorldServer world = (WorldServer) event.getWorld();
        for (TileEntity tile : event.getChunk().getTileEntityMap().values()) {
            register(world, tile.getPos());
        }
    }

    @SubscribeEvent
    public void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.getWorld() instanceof WorldServer) || Forge1122Mod.instance() == null
                || Forge1122Mod.instance().topology() == null) {
            return;
        }
        Forge1122Api.unbind((WorldServer) event.getWorld(), event.getPos());
    }

    @SubscribeEvent
    public void onBlockPlace(BlockEvent.PlaceEvent event) {
        if (!(event.getWorld() instanceof WorldServer) || Forge1122Mod.instance() == null
                || Forge1122Mod.instance().topology() == null) {
            return;
        }
        register((WorldServer) event.getWorld(), event.getPos());
    }

    private static void register(WorldServer world, BlockPos pos) {
        TypeId type = Forge1122NodeBindings.resolve(world, pos);
        if (type == null) {
            return;
        }
        TileEntity tile = world.getTileEntity(pos);
        if (tile == null || Forge1122Mod.instance().topology().isRegistered(
                Forge1122NodeBindings.nodePos(world, pos))) {
            return;
        }
        if (Forge1122Api.nodeTypes().get(type) != null) {
            NodePos node = Forge1122NodeBindings.nodePos(world, pos);
            Forge1122Mod.instance().topology().register(node, Forge1122Api.nodeTypes().get(type), null);
            Forge1122ContainerDiscovery.bindStorage(Forge1122Mod.instance().topology(), node, world, pos);
        }
    }

    /** 供消费者在程序化放置方块后立即登记；正常路径仍由区块/放置事件驱动。 */
    public static void registerNow(WorldServer world, BlockPos pos) {
        register(world, pos);
    }
}
