package com.bandybus.topolib.neoforge262;

import com.bandybus.topolib.neoforge262.discovery.NodeDiscovery;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** NeoForge 26.2 入口。 */
@Mod(TopolibNeo262Mod.MOD_ID)
public final class TopolibNeo262Mod {
    public static final String MOD_ID = "bandybus_topolib";

    public TopolibNeo262Mod(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(TopolibServer::onServerStarted);
        NeoForge.EVENT_BUS.addListener(TopolibServer::onServerTick);
        NeoForge.EVENT_BUS.addListener(TopolibServer::onServerStopping);
        NeoForge.EVENT_BUS.addListener(NeoForge262SelfTest::onServerTick);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> TopolibCommand.register(event.getDispatcher()));
        com.bandybus.topolib.neoforge262.discovery.ContainerDiscovery.init();
        if (Boolean.getBoolean("topolib.selftest")) {
            com.bandybus.topolib.neoforge262.selftest.TestFluidCapability.register(modBus);
        }
        NeoForge.EVENT_BUS.addListener(NodeDiscovery::onChunkLoad);
        NeoForge.EVENT_BUS.addListener(NodeDiscovery::onBlockPlace);
        NeoForge.EVENT_BUS.addListener(NodeDiscovery::onServerStarted);
        NeoForge.EVENT_BUS.addListener(NodeDiscovery::onServerTick);
        NeoForge.EVENT_BUS.addListener(NodeDiscovery::onLevelUnload);
        com.bandybus.topolib.neoforge262.net.TopolibNetwork.register(modBus);
        com.bandybus.topolib.neoforge262.item.TopolibItems.register(modBus);
        if (FMLEnvironment.getDist() == Dist.CLIENT) {
            com.bandybus.topolib.neoforge262.client.TopolibClientAutoTest.register(modBus);
        }
    }
}