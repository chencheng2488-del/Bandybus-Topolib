package com.bandybus.topolib.neoforge;

import com.bandybus.topolib.neoforge.discovery.NodeDiscovery;
import com.bandybus.topolib.neoforge.selftest.TopolibSelfTest;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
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

    public TopolibNeoForgeMod(IEventBus modBus, ModContainer container) {
        org.apache.logging.log4j.LogManager.getLogger("TopolibNeoForge").info(
                "Topolib 1.21.1 init, selftest={}", Boolean.getBoolean("topolib.selftest"));
        NeoForge.EVENT_BUS.addListener(TopolibServer::onServerStarted);
        NeoForge.EVENT_BUS.addListener(TopolibServer::onServerTick);
        NeoForge.EVENT_BUS.addListener(TopolibServer::onServerStopping);
        NeoForge.EVENT_BUS.addListener(TopolibSelfTest::onServerTick);
        NeoForge.EVENT_BUS.addListener(TopolibNeoForgeMod::registerCommands);
        com.bandybus.topolib.neoforge.discovery.ContainerDiscovery.init();
        if (Boolean.getBoolean("topolib.selftest")) {
            com.bandybus.topolib.neoforge.selftest.TestFluidCapability.register(modBus);
        }
        NeoForge.EVENT_BUS.register(NodeDiscovery.class);
        com.bandybus.topolib.neoforge.net.TopolibNetwork.register(modBus);
        com.bandybus.topolib.neoforge.item.TopolibItems.register(modBus);
        if (net.neoforged.fml.loading.FMLEnvironment.dist
                == net.neoforged.api.distmarker.Dist.CLIENT) {
            com.bandybus.topolib.neoforge.client.TopolibClientAutoTest.register(modBus);
        }
    }

    private static void registerCommands(RegisterCommandsEvent event) {
        TopolibCommand.register(event.getDispatcher());
    }
}
