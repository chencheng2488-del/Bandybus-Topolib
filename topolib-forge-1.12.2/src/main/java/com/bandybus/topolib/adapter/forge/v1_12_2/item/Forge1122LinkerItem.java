package com.bandybus.topolib.adapter.forge.v1_12_2.item;

import com.bandybus.topolib.adapter.forge.v1_12_2.Forge1122Mod;
import com.bandybus.topolib.adapter.forge.v1_12_2.api.Forge1122NodeBindings;
import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.core.Topology;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 1.12.2 链接器：右键节点 A，再右键节点 B 连接/断开；潜行右键取消。 */
public final class Forge1122LinkerItem extends Item {

    private static final Map<UUID, NodePos> SELECTIONS = new HashMap<UUID, NodePos>();

    public Forge1122LinkerItem() {
        setMaxStackSize(1);
        setTranslationKey("bandybus_topolib.linker");
        setRegistryName("bandybus_topolib", "linker");
        setCreativeTab(net.minecraft.creativetab.CreativeTabs.MISC);
    }

    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos,
                                      EnumHand hand, EnumFacing facing,
                                      float hitX, float hitY, float hitZ) {
        if (!(world instanceof WorldServer) || player == null) {
            return EnumActionResult.SUCCESS;
        }
        if (Forge1122Mod.instance() == null || Forge1122Mod.instance().topology() == null) {
            message(player, "Topolib 尚未就绪");
            return EnumActionResult.FAIL;
        }
        WorldServer server = (WorldServer) world;
        Topology topology = Forge1122Mod.instance().topology();
        NodePos node = Forge1122NodeBindings.nodePos(server, pos);
        if (!topology.isRegistered(node)) {
            message(player, "这里不是已登记节点");
            return EnumActionResult.FAIL;
        }
        UUID id = player.getUniqueID();
        if (player.isSneaking()) {
            boolean had = SELECTIONS.remove(id) != null;
            message(player, had ? "已取消选择" : "当前没有选择");
            return EnumActionResult.SUCCESS;
        }
        NodePos first = SELECTIONS.get(id);
        if (first == null) {
            SELECTIONS.put(id, node);
            message(player, "已选择 " + coords(node));
            return EnumActionResult.SUCCESS;
        }
        if (first.equals(node)) {
            message(player, "不能连接自己");
            return EnumActionResult.SUCCESS;
        }
        SELECTIONS.remove(id);
        if (topology.isDirectlyLinked(first, node)) {
            boolean removed = topology.disconnect(first, node);
            message(player, removed ? "已断开" : "没有连接");
            return EnumActionResult.SUCCESS;
        }
        ConnectResult result = topology.connect(first, node);
        message(player, result.isSuccess() ? "已连接" : "连接失败：" + result);
        return EnumActionResult.SUCCESS;
    }

    private static String coords(NodePos pos) {
        return pos.x() + ", " + pos.y() + ", " + pos.z();
    }

    private static void message(EntityPlayer player, String text) {
        player.sendStatusMessage(new TextComponentString(text), true);
    }
}
