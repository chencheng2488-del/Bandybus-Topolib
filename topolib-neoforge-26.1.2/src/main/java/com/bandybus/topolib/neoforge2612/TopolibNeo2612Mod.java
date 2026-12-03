package com.bandybus.topolib.neoforge2612;

import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** NeoForge 1.20.4 入口骨架。 */
@Mod("bandybus_topolib")
public final class TopolibNeo2612Mod {

    public TopolibNeo2612Mod() {
        NeoForge.EVENT_BUS.addListener(TopolibServer::onServerStarted);
        NeoForge.EVENT_BUS.addListener(TopolibServer::onServerTick);
        NeoForge.EVENT_BUS.addListener(TopolibServer::onServerStopping);
        NeoForge.EVENT_BUS.addListener(NeoForge2612SelfTest::onServerTick);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> TopolibCommand.register(event.getDispatcher()));
    }


}
