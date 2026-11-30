package com.bandybus.topolib.forge.v1_16_5;

import net.minecraft.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.RegistryObject;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

/** 1.16.5 游戏内容。 */
public final class TopolibItems {

    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, TopolibMod.MOD_ID);

    public static final RegistryObject<Item> LINKER = ITEMS.register("linker",
            () -> new LinkerItem(new Item.Properties().stacksTo(1)));

    private TopolibItems() {
    }

    public static void register() {
        ITEMS.register(FMLJavaModLoadingContext.get().getModEventBus());
    }
}
