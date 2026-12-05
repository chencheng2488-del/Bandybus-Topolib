package com.bandybus.topolib.neoforge2612;

import com.bandybus.topolib.neoforge2612.discovery.NodeDiscovery;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** NeoForge 26.1.2 入口。 */
@Mod(TopolibNeo2612Mod.MOD_ID)
public final class TopolibNeo2612Mod {
    public static final String MOD_ID = "bandybus_topolib";

    public TopolibNeo2612Mod(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(TopolibServer::onServerStarted);
        NeoForge.EVENT_BUS.addListener(TopolibServer::onServerTick);
        NeoForge.EVENT_BUS.addListener(TopolibServer::onServerStopping);
        NeoForge.EVENT_BUS.addListener(NeoForge2612SelfTest::onServerTick);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> TopolibCommand.register(event.getDispatcher()));
        com.bandybus.topolib.neoforge2612.discovery.ContainerDiscovery.init();
        if (Boolean.getBoolean("topolib.selftest")) {
            com.bandybus.topolib.neoforge2612.selftest.TestFluidCapability.register(modBus);
        }
        NeoForge.EVENT_BUS.addListener(NodeDiscovery::onChunkLoad);
        NeoForge.EVENT_BUS.addListener(NodeDiscovery::onBlockPlace);
        NeoForge.EVENT_BUS.addListener(NodeDiscovery::onServerStarted);
        NeoForge.EVENT_BUS.addListener(NodeDiscovery::onServerTick);
        NeoForge.EVENT_BUS.addListener(NodeDiscovery::onLevelUnload);
        com.bandybus.topolib.neoforge2612.net.TopolibNetwork.register(modBus);
        com.bandybus.topolib.neoforge2612.item.TopolibItems.register(modBus);
        if (FMLEnvironment.getDist() == Dist.CLIENT) {
            com.bandybus.topolib.neoforge2612.client.TopolibClientAutoTest.register(modBus);
        }
    }
}