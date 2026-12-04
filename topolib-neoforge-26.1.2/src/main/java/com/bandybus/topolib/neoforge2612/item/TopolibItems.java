package com.bandybus.topolib.neoforge2612.item;

import com.bandybus.topolib.neoforge2612.TopolibNeo2612Mod;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 1.21.1 游戏内容：链接器。 */
public final class TopolibItems {

    private static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(TopolibNeo2612Mod.MOD_ID);

    public static final DeferredItem<Item> LINKER = ITEMS.registerItem(
            "linker", TopolibLinkerItem::new, () -> new Item.Properties().stacksTo(1));

    private TopolibItems() {
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
    }
}
