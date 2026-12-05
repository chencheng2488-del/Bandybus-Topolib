package com.bandybus.topolib.adapter.forge.v1_7_10;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;

/** 1.7.10 入口。 */
@Mod(modid = Forge1710Mod.MOD_ID, name = "BandyBus's Topolib", version = "0.2.0-beta.3")
public final class Forge1710Mod {

    public static final String MOD_ID = "bandybus_topolib";

    public Forge1710Mod() {
        com.bandybus.topolib.adapter.forge.v1_7_10.Forge1710TestNodes.ensureTypes();
        com.bandybus.topolib.adapter.forge.v1_7_10.net.Forge1710Network.init();
        com.bandybus.topolib.adapter.forge.v1_7_10.item.Forge1710Items.register();
        cpw.mods.fml.common.FMLCommonHandler.instance().bus()
                .register(Forge1710Server.INSTANCE);
        cpw.mods.fml.common.FMLCommonHandler.instance().bus()
                .register(Forge1710SelfTest.class);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS
                .register(com.bandybus.topolib.adapter.forge.v1_7_10.discovery.Forge1710NodeDiscovery.class);
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        if (cpw.mods.fml.common.FMLCommonHandler.instance().getSide().isClient()) {
            com.bandybus.topolib.adapter.forge.v1_7_10.client.Forge1710ClientTest.start();
        }
    }

    @Mod.EventHandler
    public void serverStarting(cpw.mods.fml.common.event.FMLServerStartingEvent event) {
        Forge1710Server.onServerStarting(event);
    }

    @Mod.EventHandler
    public void serverStarted(cpw.mods.fml.common.event.FMLServerStartedEvent event) {
        org.apache.logging.log4j.LogManager.getLogger("Topolib1710")
                .warn("[SELFTEST1710] server_started");
        if (Boolean.getBoolean("topolib.selftest")
                || "true".equalsIgnoreCase(System.getenv("TOPOLIB_SELFTEST"))) {
            Forge1710SelfTest.runNow(net.minecraft.server.MinecraftServer.getServer());
        }
    }
}
