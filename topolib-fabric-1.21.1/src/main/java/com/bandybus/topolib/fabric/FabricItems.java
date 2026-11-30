package com.bandybus.topolib.fabric;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

/** Fabric 游戏内容注册。 */
public final class FabricItems {

    public static final Item LINKER = new FabricLinkerItem(new Item.Properties().stacksTo(1));

    private FabricItems() {
    }

    public static void register() {
        Registry.register(BuiltInRegistries.ITEM,
                ResourceLocation.fromNamespaceAndPath(TopolibFabricMod.MOD_ID, "linker"), LINKER);
    }
}
