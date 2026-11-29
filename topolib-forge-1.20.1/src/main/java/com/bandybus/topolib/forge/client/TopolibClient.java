package com.bandybus.topolib.forge.client;

import com.bandybus.topolib.forge.TopolibMod;
import com.bandybus.topolib.forge.menu.TopolibMenus;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** 客户端初始化：注册界面。 */
@Mod.EventBusSubscriber(modid = TopolibMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD,
        value = Dist.CLIENT)
public final class TopolibClient {

    private TopolibClient() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> MenuScreens.register(TopolibMenus.ENDPOINT.get(),
                EndpointScreen::new));
    }
}
