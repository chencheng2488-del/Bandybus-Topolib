package com.bandybus.topolib.fabric;

import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.core.Topology;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Fabric 链接器：右键 A 再右键 B。 */
public final class FabricLinkerItem extends Item {

    private static final Map<UUID, NodePos> SELECTIONS = new HashMap<UUID, NodePos>();

    public FabricLinkerItem(Properties properties) {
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
        if (!TopolibFabricServer.isReady(level.getServer())) {
            message(player, "拓扑尚未初始化");
            return InteractionResult.FAIL;
        }
        BlockPos clicked = context.getClickedPos();
        NodePos pos = TopolibFabricServer.posOf(level, clicked);
        Topology topology = TopolibFabricServer.topology(level.getServer());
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
        if (topology.isDirectlyLinked(first, pos)) {
            boolean removed = topology.disconnect(first, pos);
            message(player, removed ? "已断开" : "没有连接");
            return InteractionResult.SUCCESS;
        }
        ConnectResult result = topology.connect(first, pos);
        System.out.println("[SELFTESTFABRIC] linker " + first + " -> " + pos + " result=" + result.name());
        message(player, result.isSuccess() ? "已连接" : "连接失败：" + result);
        return InteractionResult.SUCCESS;
    }

    private static String describe(NodePos pos) {
        return pos.x() + ", " + pos.y() + ", " + pos.z();
    }

    private static void message(ServerPlayer player, String text) {
        player.displayClientMessage(new TextComponent(text), true);
    }
}
