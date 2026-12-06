package com.bandybus.topolib.adapter.forge.v1_12_2.item;

import net.minecraft.item.Item;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/** 1.12.2 物品注册。 */
public final class Forge1122Items {

    public static final Forge1122LinkerItem LINKER = new Forge1122LinkerItem();

    private Forge1122Items() {
    }

    /** 由 Mod 在 preInit 调用，触发类加载；实际注册走 RegistryEvent。 */
    public static void register() {
        // no-op
    }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        event.getRegistry().register(LINKER);
    }
}
