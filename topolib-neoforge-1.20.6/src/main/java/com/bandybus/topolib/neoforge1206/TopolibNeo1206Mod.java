package com.bandybus.topolib.neoforge1206;

import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** NeoForge 1.20.4 入口骨架。 */
@Mod("bandybus_topolib")
public final class TopolibNeo1206Mod {

    public TopolibNeo1206Mod() {
        NeoForge.EVENT_BUS.addListener(TopolibServer::onServerStarted);
        NeoForge.EVENT_BUS.addListener(TopolibServer::onServerTick);
        NeoForge.EVENT_BUS.addListener(TopolibServer::onServerStopping);
        NeoForge.EVENT_BUS.addListener(NeoForge1206SelfTest::onServerTick);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> TopolibCommand.register(event.getDispatcher()));
    }


}
