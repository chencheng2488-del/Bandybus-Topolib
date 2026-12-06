package com.bandybus.topolib.adapter.forge.v1_6_4.item;

import com.bandybus.topolib.adapter.forge.v1_6_4.Forge164Runtime;
import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.NodePos;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;

/** 1.6.4 链接器：右键两次把两个位置连起来。 */
public final class Forge164LinkerItem extends Item {

    private static final Map<String, NodePos> SELECTIONS = new HashMap<String, NodePos>();

    public Forge164LinkerItem() {
        super(4000);
        setUnlocalizedName("bandybus_topolib.linker");
        setTextureName("bandybus_topolib:linker");
        setMaxStackSize(1);
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world,
                             int x, int y, int z, int side,
                             float hitX, float hitY, float hitZ) {
        if (world.isRemote) {
            return true;
        }
        Forge164Runtime.bind(world);
        NodePos pos = Forge164Runtime.nodePos(world, x, y, z);
        if (!Forge164Runtime.topology().isRegistered(pos)) {
            Forge164Runtime.topology().register(pos, com.bandybus.topolib.adapter.forge.v1_6_4.Forge164Core.sourceType(), null);
            Forge164Runtime.persist();
        }
        String key = player.getCommandSenderName();
        NodePos first = SELECTIONS.get(key);
        if (first == null) {
            SELECTIONS.put(key, pos);
            player.addChatMessage("[topolib] 已选择 " + pos);
            return true;
        }
        if (first.equals(pos)) {
            player.addChatMessage("[topolib] 同一个节点");
            return true;
        }
        SELECTIONS.remove(key);
        if (Forge164Runtime.topology().isDirectlyLinked(first, pos)) {
            boolean removed = Forge164Runtime.topology().disconnect(first, pos);
            player.addChatMessage(removed ? "[topolib] 已断开" : "[topolib] 没有连接");
        } else {
            ConnectResult result = Forge164Runtime.topology().connect(first, pos);
            player.addChatMessage(result.isSuccess() ? "[topolib] 已连接" : "[topolib] 连接失败：" + result);
            System.out.println("[SELFTEST164] linker " + first + " -> " + pos
                    + " result=" + result.name());
        }
        Forge164Runtime.persist();
        return true;
    }
}
