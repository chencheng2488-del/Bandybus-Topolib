package com.bandybus.topolib.neoforge12111.item;

import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.neoforge12111.TopolibAccess;
import com.bandybus.topolib.neoforge12111.TopolibServer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 链接器：右键 A 再右键 B 连接；潜行右键取消选择。 */
public final class TopolibLinkerItem extends Item {

    private static final Map<UUID, NodePos> SELECTIONS = new HashMap<UUID, NodePos>();

    public TopolibLinkerItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level)) {
            return InteractionResult.SUCCESS;
        }
        if (!(context.getPlayer() instanceof ServerPlayer player)) {
            return InteractionResult.PASS;
        }
        if (!TopolibServer.isReady(level.getServer())) {
            message(player, "拓扑尚未初始化");
            return InteractionResult.FAIL;
        }
        BlockPos clicked = context.getClickedPos();
        NodePos pos = TopolibServer.posOf(level, clicked);
        Topology topology = TopolibServer.topology(level.getServer());
        if (!topology.isRegistered(pos)) {
            message(player, "这里不是已登记节点");
            return InteractionResult.FAIL;
        }
        UUID id = player.getUUID();
        if (player.isShiftKeyDown()) {
            boolean had = SELECTIONS.remove(id) != null;
            message(player, had ? "已取消选择" : "没有选择");
            return InteractionResult.SUCCESS;
        }
        NodePos first = SELECTIONS.get(id);
        if (first == null) {
            SELECTIONS.put(id, pos);
            message(player, "已选择 " + describe(pos));
            return InteractionResult.SUCCESS;
        }
        if (first.equals(pos)) {
            message(player, "同一个节点");
            return InteractionResult.SUCCESS;
        }
        SELECTIONS.remove(id);
        if (!TopolibAccess.canModifyBoth(topology, first, pos, player)) {
            message(player, "没有权限");
            return InteractionResult.SUCCESS;
        }
        if (topology.isDirectlyLinked(first, pos)) {
            boolean removed = topology.disconnect(first, pos);
            message(player, removed ? "已断开" : "没有连接");
            return InteractionResult.SUCCESS;
        }
        ConnectResult result = topology.connect(first, pos);
        message(player, result.isSuccess() ? "已连接" : "连接失败：" + result);
        return InteractionResult.SUCCESS;
    }

    private static String describe(NodePos pos) {
        return pos.x() + ", " + pos.y() + ", " + pos.z();
    }

    private static void message(ServerPlayer player, String text) {
        player.displayClientMessage(Component.literal(text), true);
    }
}
