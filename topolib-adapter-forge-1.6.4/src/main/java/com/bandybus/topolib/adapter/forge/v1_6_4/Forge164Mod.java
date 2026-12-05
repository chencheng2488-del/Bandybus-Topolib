package com.bandybus.topolib.adapter.forge.v1_6_4;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.registry.GameRegistry;

/** Forge 1.6.4 最小适配器入口。 */
@Mod(modid = Forge164Mod.MOD_ID, name = "BandyBus's Topolib", version = "0.2.0-beta.3")
public final class Forge164Mod {

    public static final String MOD_ID = "bandybus_topolib";

    public static final com.bandybus.topolib.adapter.forge.v1_6_4.item.Forge164LinkerItem LINKER =
            new com.bandybus.topolib.adapter.forge.v1_6_4.item.Forge164LinkerItem();

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        com.bandybus.topolib.adapter.forge.v1_6_4.net.Forge164Network.init();
        GameRegistry.registerItem(LINKER, "bandybus_topolib_linker");
        System.out.println("[SELFTEST164] linker_registered");
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        System.out.println("[SELFTEST164] server_starting");
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.bandybus.topolib.adapter.forge.v1_6_4.discovery.Forge164NodeDiscovery.class);
        event.registerServerCommand(new Forge164Command());
        System.out.println("[SELFTEST164] command_registered");

    }
}