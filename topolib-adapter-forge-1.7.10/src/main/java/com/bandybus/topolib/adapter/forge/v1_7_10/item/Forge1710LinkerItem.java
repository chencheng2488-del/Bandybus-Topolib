package com.bandybus.topolib.adapter.forge.v1_7_10.item;

import com.bandybus.topolib.adapter.forge.v1_7_10.Forge1710Api;
import com.bandybus.topolib.adapter.forge.v1_7_10.Forge1710Server;
import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.core.Topology;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentText;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 链接器：右键 A 再右键 B 连接；潜行右键取消选择。 */
public final class Forge1710LinkerItem extends Item {

    private static final Map<UUID, NodePos> SELECTIONS = new HashMap<UUID, NodePos>();

    public Forge1710LinkerItem() {
        setUnlocalizedName("bandybus_topolib.linker");
        setTextureName("bandybus_topolib:linker");
        setMaxStackSize(1);
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world,
                             int x, int y, int z, int side, float hitX, float hitY, float hitZ) {
        if (world.isRemote) return true;
        if (!Forge1710Server.isReady(net.minecraft.server.MinecraftServer.getServer())) {
            message(player, "拓扑尚未初始化");
            return true;
        }
        NodePos pos = Forge1710Server.posOf((net.minecraft.world.WorldServer) world, x, y, z);
        Topology topology = Forge1710Server.topology(net.minecraft.server.MinecraftServer.getServer());
        if (!topology.isRegistered(pos)) {
            message(player, "这里不是已登记节点");
            return true;
        }
        UUID id = player.getUniqueID();
        if (player.isSneaking()) {
            boolean had = SELECTIONS.remove(id) != null;
            message(player, had ? "已取消选择" : "没有选择");
            return true;
        }
        NodePos first = SELECTIONS.get(id);
        if (first == null) {
            SELECTIONS.put(id, pos);
            message(player, "已选择 " + describe(pos));
            return true;
        }
        if (first.equals(pos)) {
            message(player, "同一个节点");
            return true;
        }
        SELECTIONS.remove(id);
        if (topology.isDirectlyLinked(first, pos)) {
            boolean removed = topology.disconnect(first, pos);
            message(player, removed ? "已断开" : "没有连接");
            return true;
        }
        ConnectResult result = topology.connect(first, pos);
        message(player, result.isSuccess() ? "已连接" : "连接失败：" + result);
        System.out.println("[SELFTEST1710] linker " + first + " -> " + pos
                + " result=" + result.name());
        return true;
    }

    private static String describe(NodePos pos) {
        return pos.x() + ", " + pos.y() + ", " + pos.z();
    }

    private static void message(EntityPlayer player, String text) {
        player.addChatMessage(new ChatComponentText(text));
    }
}
