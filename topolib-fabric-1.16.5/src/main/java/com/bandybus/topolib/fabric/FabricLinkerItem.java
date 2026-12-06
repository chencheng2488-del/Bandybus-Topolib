package com.bandybus.topolib.fabric;

import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.core.Topology;
import net.minecraft.util.math.BlockPos;
import net.minecraft.text.Text;
import net.minecraft.text.LiteralText;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.item.Item;
import net.minecraft.item.ItemUsageContext;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Fabric 链接器：右键 A 再右键 B。 */
public final class FabricLinkerItem extends Item {

    private static final Map<UUID, NodePos> SELECTIONS = new HashMap<UUID, NodePos>();

    public FabricLinkerItem(Item.Settings properties) {
        super(properties);
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        if (!(context.getWorld() instanceof ServerWorld)) {
            return ActionResult.SUCCESS;
        }
        ServerWorld level = (ServerWorld) context.getWorld();
        if (!(context.getPlayer() instanceof ServerPlayerEntity)) {
            return ActionResult.PASS;
        }
        ServerPlayerEntity player = (ServerPlayerEntity) context.getPlayer();
        if (!TopolibFabricServer.isReady(level.getServer())) {
            message(player, "拓扑尚未初始化");
            return ActionResult.FAIL;
        }
        BlockPos clicked = context.getBlockPos();
        NodePos pos = TopolibFabricServer.posOf(level, clicked);
        Topology topology = TopolibFabricServer.topology(level.getServer());
        if (!topology.isRegistered(pos)) {
            message(player, "这里不是已登记节点");
            return ActionResult.FAIL;
        }
        if (player.isSneaking()) {
            FabricNetwork.sendOpen(player, clicked);
            return ActionResult.SUCCESS;
        }
        UUID id = player.getUuid();
        NodePos first = SELECTIONS.get(id);
        if (first == null) {
            SELECTIONS.put(id, pos);
            message(player, "已选择 " + describe(pos));
            return ActionResult.SUCCESS;
        }
        if (first.equals(pos)) {
            message(player, "同一个节点");
            return ActionResult.SUCCESS;
        }
        SELECTIONS.remove(id);
        if (topology.isDirectlyLinked(first, pos)) {
            boolean removed = topology.disconnect(first, pos);
            message(player, removed ? "已断开" : "没有连接");
            return ActionResult.SUCCESS;
        }
        ConnectResult result = topology.connect(first, pos);
        System.out.println("[SELFTESTFABRIC] linker " + first + " -> " + pos + " result=" + result.name());
        message(player, result.isSuccess() ? "已连接" : "连接失败：" + result);
        return ActionResult.SUCCESS;
    }

    private static String describe(NodePos pos) {
        return pos.x() + ", " + pos.y() + ", " + pos.z();
    }

    private static void message(ServerPlayerEntity player, String text) {
        player.sendMessage(new LiteralText(text), true);
    }
}
