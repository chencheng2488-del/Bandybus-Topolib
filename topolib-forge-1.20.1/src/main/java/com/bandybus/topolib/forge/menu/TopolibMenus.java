package com.bandybus.topolib.forge.menu;

import com.bandybus.topolib.forge.TopolibMod;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/** 菜单类型注册。 */
public final class TopolibMenus {

    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(net.minecraftforge.registries.ForgeRegistries.MENU_TYPES,
                    TopolibMod.MOD_ID);

    public static final RegistryObject<MenuType<EndpointMenu>> ENDPOINT =
            MENUS.register("endpoint", () -> IForgeMenuType.create(
                    (id, inventory, buffer) -> new EndpointMenu(id, inventory, buffer.readBlockPos())));

    private TopolibMenus() {
    }

    public static void register(IEventBus modEventBus) {
        MENUS.register(modEventBus);
    }
}
