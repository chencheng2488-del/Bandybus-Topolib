package com.bandybus.topolib.fabric.client;

import com.bandybus.topolib.fabric.net.FabricNetwork;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** 1.19.2 真实客户端 GUI/网络验收。 */
public final class FabricClientAutoTest {

    private static final Logger LOGGER = LogManager.getLogger("TopolibGuiFabric1192");
    private static int ticks;
    private static boolean connectStarted;
    private static boolean filterSent;
    private static int filterTicks;

    private FabricClientAutoTest() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(FabricClientAutoTest::onTick);
    }

    private static void onTick(Minecraft minecraft) {
        if (!Boolean.getBoolean("topolib.gui1192")) {
            return;
        }
        ticks++;
        if (minecraft.player == null) {
            if (!connectStarted && ticks >= 40) {
                connectStarted = true;
                ServerAddress address = ServerAddress.parseString("127.0.0.1:25566");
                ConnectScreen.startConnecting(minecraft.screen, minecraft, address,
                        new ServerData("test", "127.0.0.1:25566", false));
                LOGGER.warn("connect_started");
            }
            return;
        }
        if (!filterSent && minecraft.screen instanceof FabricEndpointScreen) {
            FabricNetwork.State state = FabricClientHooks.state();
            if (state != null) {
                filterSent = true;
                filterTicks = ticks;
                FabricClientHooks.sendFilter(state.pos(),
                        new FabricNetwork.FilterData("", "bandybus_topolib_test:sink",
                                "", "", "", "", "", ""));
                LOGGER.warn("filter_sent");
            }
            return;
        }
        if (filterSent && ticks >= filterTicks + 40) {
            FabricNetwork.State state = FabricClientHooks.state();
            LOGGER.warn("state={}", state == null ? "null" : state);
            Screenshot.grab(minecraft.gameDirectory, minecraft.getMainRenderTarget(),
                    message -> LOGGER.warn("screenshot: {}", message.getString()));
            LOGGER.warn("screenshot_saved");
            minecraft.stop();
        }
    }
}
