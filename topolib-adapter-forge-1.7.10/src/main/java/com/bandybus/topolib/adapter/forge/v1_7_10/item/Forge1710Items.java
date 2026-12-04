package com.bandybus.topolib.adapter.forge.v1_7_10.item;

import cpw.mods.fml.common.registry.GameRegistry;
import net.minecraft.item.Item;

/** 1.7.10 物品注册。 */
public final class Forge1710Items {

    public static final Item LINKER = new Forge1710LinkerItem();

    private Forge1710Items() {
    }

    public static void register() {
        GameRegistry.registerItem(LINKER, "bandybus_topolib_linker");
    }
}
