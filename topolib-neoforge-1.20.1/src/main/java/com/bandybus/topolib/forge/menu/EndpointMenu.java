package com.bandybus.topolib.forge.menu;

import com.bandybus.topolib.forge.TopolibServer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/**
 * 节点界面容器。
 *
 * <p>刻意<b>不做任何逻辑</b>：它只携带位置，并在服务端校验玩家是否还够得着。
 * 所有状态都由服务端通过 {@code StateSnapshot} 推送给客户端——
 * 容器里放逻辑会让"客户端也能改状态"变成可能。</p>
 */
public final class EndpointMenu extends AbstractContainerMenu {

    private final BlockPos pos;

    public EndpointMenu(int containerId, Inventory inventory, BlockPos pos) {
        super(TopolibMenus.ENDPOINT.get(), containerId);
        this.pos = pos;
    }

    public BlockPos pos() {
        return pos;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        // 服务端权威：玩家走远了界面自动关闭，不用额外发包
        return player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D)
                <= 64.0D;
    }
}
