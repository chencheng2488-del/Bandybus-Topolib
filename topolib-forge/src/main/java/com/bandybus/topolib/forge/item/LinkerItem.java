package com.bandybus.topolib.forge.item;

import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.forge.TopolibServer;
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

/**
 * 链接器：右键节点 A 再右键节点 B 建立连接；潜行右键取消选择。
 *
 * <p><b>为什么不需要网络包</b>：右键方块时服务端本来就参与（`useOn` 在服务端执行），
 * 服务端手里有全部信息，可以直接判定并连边。包只在"界面要显示状态"时才需要——
 * 少一条客户端可伪造的路径，就少一类漏洞。</p>
 *
 * <p>选择状态按玩家存在内存里，服务器重启即清空——这是刻意的：
 * 选择是瞬时交互，不该被持久化，否则玩家会莫名其妙连出上一次的选择。</p>
 */
public final class LinkerItem extends Item {

    private static final Map<UUID, NodePos> SELECTIONS = new HashMap<UUID, NodePos>();

    public LinkerItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level)) {
            // 客户端不判定，等服务端的结果
            return InteractionResult.SUCCESS;
        }
        ServerPlayer player = context.getPlayer() instanceof ServerPlayer serverPlayer
                ? serverPlayer : null;
        if (player == null) {
            return InteractionResult.PASS;
        }
        if (!TopolibServer.isReady(level.getServer())) {
            message(player, Component.translatable("topolib.linker.not_ready"));
            return InteractionResult.FAIL;
        }

        BlockPos clicked = context.getClickedPos();
        NodePos pos = TopolibServer.posOf(level, clicked);
        Topology topology = TopolibServer.topology(level.getServer());

        if (!topology.isRegistered(pos)) {
            message(player, Component.translatable("topolib.linker.not_a_node"));
            return InteractionResult.FAIL;
        }

        UUID id = player.getUUID();
        if (player.isShiftKeyDown()) {
            boolean had = SELECTIONS.remove(id) != null;
            message(player, Component.translatable(had
                    ? "topolib.linker.cancelled" : "topolib.linker.nothing_selected"));
            return InteractionResult.SUCCESS;
        }

        NodePos first = SELECTIONS.get(id);
        if (first == null) {
            SELECTIONS.put(id, pos);
            message(player, Component.translatable("topolib.linker.selected", describe(pos)));
            return InteractionResult.SUCCESS;
        }
        if (first.equals(pos)) {
            message(player, Component.translatable("topolib.linker.same_node"));
            return InteractionResult.SUCCESS;
        }

        SELECTIONS.remove(id);
        ConnectResult result = topology.connect(first, pos);
        if (result == ConnectResult.OK) {
            message(player, Component.translatable("topolib.linker.connected",
                    describe(first), describe(pos)));
        } else {
            message(player, Component.translatable("topolib.linker.rejected",
                    Component.translatable("topolib.result." + result.name().toLowerCase())));
        }
        return InteractionResult.SUCCESS;
    }

    private static String describe(NodePos pos) {
        return pos.x() + ", " + pos.y() + ", " + pos.z();
    }

    private static void message(ServerPlayer player, Component text) {
        player.displayClientMessage(text, true);
    }
}
