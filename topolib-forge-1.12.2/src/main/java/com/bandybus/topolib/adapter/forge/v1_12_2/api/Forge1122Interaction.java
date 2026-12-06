package com.bandybus.topolib.adapter.forge.v1_12_2.api;

import com.bandybus.topolib.adapter.forge.v1_12_2.Forge1122Mod;
import com.bandybus.topolib.adapter.forge.v1_12_2.net.Forge1122Network;
import com.bandybus.topolib.api.NodePos;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.EnumHand;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/** 空手右键节点 → 通知客户端打开界面。 */
public final class Forge1122Interaction {

    @SubscribeEvent
    public void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (event.getWorld().isRemote || !event.getItemStack().isEmpty()
                || event.getHand() != EnumHand.MAIN_HAND
                || Forge1122Mod.instance() == null
                || Forge1122Mod.instance().topology() == null
                || !(event.getEntityPlayer() instanceof EntityPlayerMP)) {
            return;
        }
        WorldServer world = (WorldServer) event.getWorld();
        NodePos node = Forge1122NodeBindings.nodePos(world, event.getPos());
        if (!Forge1122Mod.instance().topology().isRegistered(node)) {
            return;
        }
        Forge1122Network.CHANNEL.sendTo(new Forge1122Network.OpenGui(event.getPos()),
                (EntityPlayerMP) event.getEntityPlayer());
        event.setCanceled(true);
    }
}
