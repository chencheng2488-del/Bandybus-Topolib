package com.bandybus.topolib.fabric;

import net.minecraft.util.registry.Registry;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.Identifier;
import net.minecraft.item.Item;

/** Fabric 游戏内容注册。 */
public final class FabricItems {

    public static final Item LINKER = new FabricLinkerItem(new Item.Settings().maxCount(1));

    private FabricItems() {
    }

    public static void register() {
        Registry.register(Registry.ITEM,
                new Identifier(TopolibFabricMod.MOD_ID, "linker"), LINKER);
    }
}
