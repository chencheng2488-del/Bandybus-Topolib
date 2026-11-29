package com.bandybus.topolib.forge;

import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.forge.menu.EndpointMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.network.NetworkHooks;

/** 通用（服务端也加载）的事件处理。 */
public final class TopolibForgeEvents {

    private TopolibForgeEvents() {
    }

    /**
     * 空手右键节点 → 打开界面。
     *
     * <p>用"空手"作为开界面的手势，是为了不和链接器（手持物品右键）抢同一个操作。</p>
     */
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        if (!event.getItemStack().isEmpty()) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!TopolibServer.isReady(player.server)) {
            return;
        }
        NodePos pos = TopolibServer.posOf((net.minecraft.server.level.ServerLevel) event.getLevel(),
                event.getPos());
        Topology topology = TopolibServer.topology(player.server);
        if (!topology.isRegistered(pos)) {
            return;
        }
        NetworkHooks.openScreen(player, new SimpleMenuProvider(
                (id, inventory, ignored) -> new EndpointMenu(id, inventory, event.getPos()),
                Component.translatable("topolib.screen.title")),
                buffer -> buffer.writeBlockPos(event.getPos()));
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }
}
