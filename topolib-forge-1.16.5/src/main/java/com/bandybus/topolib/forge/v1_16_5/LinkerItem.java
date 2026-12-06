package com.bandybus.topolib.forge.v1_16_5;

import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.core.Topology;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemUseContext;
import net.minecraft.util.ActionResultType;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.world.server.ServerWorld;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 1.16.5 链接器。 */
public final class LinkerItem extends Item {

    private static final Map<UUID, NodePos> SELECTIONS = new HashMap<UUID, NodePos>();

    public LinkerItem(Properties properties) {
        super(properties);
    }

    @Override
    public ActionResultType useOn(ItemUseContext context) {
        if (!(context.getLevel() instanceof ServerWorld)) {
            return ActionResultType.SUCCESS;
        }
        ServerWorld world = (ServerWorld) context.getLevel();
        PlayerEntity raw = context.getPlayer();
        if (!(raw instanceof ServerPlayerEntity)) {
            return ActionResultType.PASS;
        }
        ServerPlayerEntity player = (ServerPlayerEntity) raw;
        if (!TopolibServer.isReady(world.getServer())) {
            message(player, "拓扑尚未初始化");
            return ActionResultType.FAIL;
        }
        BlockPos clicked = context.getClickedPos();
        NodePos pos = TopolibServer.posOf(world, clicked);
        Topology topology = TopolibServer.topology(world.getServer());
        if (!topology.isRegistered(pos)) {
            message(player, "这里不是已登记节点");
            return ActionResultType.FAIL;
        }
        UUID id = player.getUUID();
        if (player.isShiftKeyDown()) {
            boolean had = SELECTIONS.remove(id) != null;
            message(player, had ? "已取消选择" : "没有选择");
            return ActionResultType.SUCCESS;
        }
        NodePos first = SELECTIONS.get(id);
        if (first == null) {
            SELECTIONS.put(id, pos);
            message(player, "已选择 " + describe(pos));
            return ActionResultType.SUCCESS;
        }
        if (first.equals(pos)) {
            message(player, "同一个节点");
            return ActionResultType.SUCCESS;
        }
        SELECTIONS.remove(id);
        if (topology.isDirectlyLinked(first, pos)) {
            boolean removed = topology.disconnect(first, pos);
            message(player, removed ? "已断开" : "没有连接");
            return ActionResultType.SUCCESS;
        }
        ConnectResult result = topology.connect(first, pos);
        message(player, result.isSuccess() ? "已连接" : "连接失败：" + result);
        return ActionResultType.SUCCESS;
    }

    private static String describe(NodePos pos) {
        return pos.x() + ", " + pos.y() + ", " + pos.z();
    }

    private static void message(ServerPlayerEntity player, String text) {
        player.sendMessage(new StringTextComponent(text), player.getUUID());
    }
}
