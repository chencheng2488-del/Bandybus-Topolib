package com.bandybus.topolib.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Fabric 1.20.1 入口。 */
public final class TopolibFabricMod implements ModInitializer {

    public static final String MOD_ID = "bandybus_topolib";
    public static final Logger LOGGER = LogManager.getLogger("TopolibFabric");

    @Override
    public void onInitialize() {
        LOGGER.info("Topolib Fabric 1.20.1 init");
        FabricTestNodes.ensureTypes();
        ServerLifecycleEvents.SERVER_STARTED.register(TopolibFabricServer::onServerStarted);
        ServerLifecycleEvents.SERVER_STOPPING.register(TopolibFabricServer::onServerStopping);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            TopolibFabricServer.onServerTick(server);
            FabricNodeDiscovery.tick();
            FabricSelfTest.onTick(server);
        });
        com.bandybus.topolib.fabric.FabricContainerDiscovery.init();
        com.bandybus.topolib.fabric.testtank.FabricTestTank.init();
        FabricNodeDiscovery.register();
        FabricItems.register();
        com.bandybus.topolib.fabric.net.FabricNetwork.registerServer();
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                FabricTopolibCommand.register(dispatcher));
    }
}
