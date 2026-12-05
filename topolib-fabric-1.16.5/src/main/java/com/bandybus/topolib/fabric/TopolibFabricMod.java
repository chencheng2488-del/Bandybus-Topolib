package com.bandybus.topolib.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v1.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Fabric 1.16.5 入口。 */
public final class TopolibFabricMod implements ModInitializer {

    public static final String MOD_ID = "bandybus_topolib";
    public static final Logger LOGGER = LogManager.getLogger("TopolibFabric1165");

    @Override
    public void onInitialize() {
        LOGGER.info("Topolib Fabric 1.16.5 init");
        FabricSelfTest.ensureTypes();
        ServerLifecycleEvents.SERVER_STARTED.register(TopolibFabricServer::onServerStarted);
        ServerLifecycleEvents.SERVER_STOPPING.register(TopolibFabricServer::onServerStopping);
        com.bandybus.topolib.fabric.FabricContainerDiscovery.init();
        FabricNodeDiscovery.register();
        FabricItems.register();
        FabricNetwork.registerServer();
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            TopolibFabricServer.onServerTick(server);
            FabricNodeDiscovery.tick();
            FabricSelfTest.onTick(server);
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, dedicated) ->
                FabricTopolibCommand.register(dispatcher));
    }
}
