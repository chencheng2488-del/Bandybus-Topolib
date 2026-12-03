package com.bandybus.topolib.neoforge12111;

import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import com.bandybus.topolib.neoforge12111.discovery.NodeDiscovery;

/** NeoForge 1.20.4 入口骨架。 */
@Mod("bandybus_topolib")
public final class TopolibNeo12111Mod {

    public TopolibNeo12111Mod() {
        NeoForge.EVENT_BUS.addListener(TopolibServer::onServerStarted);
        NeoForge.EVENT_BUS.addListener(TopolibServer::onServerTick);
        NeoForge.EVENT_BUS.addListener(TopolibServer::onServerStopping);
        NeoForge.EVENT_BUS.addListener(NeoForge12111SelfTest::onServerTick);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> TopolibCommand.register(event.getDispatcher()));
        NeoForge.EVENT_BUS.addListener(NodeDiscovery::onChunkLoad);
        NeoForge.EVENT_BUS.addListener(NodeDiscovery::onBlockPlace);
        NeoForge.EVENT_BUS.addListener(NodeDiscovery::onBlockBreak);
        NeoForge.EVENT_BUS.addListener(NodeDiscovery::onServerStarted);
        NeoForge.EVENT_BUS.addListener(NodeDiscovery::onServerTick);
        NeoForge.EVENT_BUS.addListener(NodeDiscovery::onLevelUnload);
    }


}
