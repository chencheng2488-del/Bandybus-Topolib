package com.bandybus.topolib.forge.v1_19_2.item;

import com.bandybus.topolib.forge.v1_19_2.TopolibMod;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** 本模组注册的游戏内容。目前只有链接器。 */
public final class TopolibItems {

    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, TopolibMod.MOD_ID);

    public static final RegistryObject<Item> LINKER =
            ITEMS.register("linker", () -> new LinkerItem(new Item.Properties().stacksTo(1)));

    private TopolibItems() {
    }

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
    }
}
