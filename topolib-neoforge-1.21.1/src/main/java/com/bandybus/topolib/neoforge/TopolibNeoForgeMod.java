package com.bandybus.topolib.neoforge;

import com.bandybus.topolib.neoforge.discovery.NodeDiscovery;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * 1.21.1 NeoForge 入口。
 *
 * <p>服务端拓扑、发现、命令已接入；GUI/网络/链接器仍是后续工作。</p>
 */
@Mod(TopolibNeoForgeMod.MOD_ID)
public final class TopolibNeoForgeMod {

    public static final String MOD_ID = "bandybus_topolib";

    public TopolibNeoForgeMod(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(TopolibServer::onServerStarted);
        NeoForge.EVENT_BUS.addListener(TopolibServer::onServerTick);
        NeoForge.EVENT_BUS.addListener(TopolibServer::onServerStopping);
        NeoForge.EVENT_BUS.addListener(TopolibNeoForgeMod::registerCommands);
        NeoForge.EVENT_BUS.register(NodeDiscovery.class);
    }

    private static void registerCommands(RegisterCommandsEvent event) {
        TopolibCommand.register(event.getDispatcher());
    }
}
