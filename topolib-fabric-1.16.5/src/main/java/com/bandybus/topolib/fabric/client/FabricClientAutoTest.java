package com.bandybus.topolib.fabric.client;

import com.bandybus.topolib.fabric.FabricNetwork;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ConnectScreen;
import net.minecraft.client.util.ScreenshotUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Fabric 1.16.5 真实客户端验收：连接、/topolib test、截图。 */
public final class FabricClientAutoTest {

    private static final Logger LOGGER = LogManager.getLogger("TopolibGui1165");
    private static int ticks;
    private static boolean connectStarted, commandSent, filterSent, shot, stackClick;

    private FabricClientAutoTest() {
    }

    public static void install() {
        if (Boolean.getBoolean("topolib.gui1165")) {
            ClientTickEvents.END_CLIENT_TICK.register(FabricClientAutoTest::tick);
        }
    }

    private static void tick(MinecraftClient client) {
        ticks++;
        if (client.player != null) {
            if (!commandSent && ticks >= 60) {
                commandSent = true;
                client.player.sendChatMessage("/topolib test");
                LOGGER.warn("[GUI1165] command_sent");
                return;
            }
            FabricNetwork.State state = FabricClientHooks.state();
            if (commandSent && !stackClick && client.currentScreen instanceof com.bandybus.topolib.fabric.client.FabricEndpointScreen) {
            stackClick = true;
            int left = client.currentScreen.width / 2 - 150;
            int top = 34;
            client.currentScreen.mouseClicked(left + 10 + 35, top + 8 * 18 + 6 + 10, 0);
            LOGGER.warn("stack_click_sent");
            return;
        }
        if (commandSent && !filterSent && state != null && ticks >= 100) {
                filterSent = true;
                FabricClientHooks.sendFilter(state.pos, new FabricNetwork.FilterData(
                        "", "bandybus_topolib_test:ui", "", "", "", "", "", ""));
                LOGGER.warn("[GUI1165] filter_sent");
                return;
            }
            if (filterSent && !shot && state != null && ticks >= 160) {
                shot = true;
                LOGGER.warn("[GUI1165] state=" + state.typeId + " deny=" + state.filter.denyTypes
                        + " buffer=" + state.buffer + "/" + state.capacity);
                try {
                    ScreenshotUtils.saveScreenshot(client.runDirectory,
                            client.getWindow().getWidth(), client.getWindow().getHeight(),
                            client.getFramebuffer(), text -> LOGGER.warn("[GUI1165] screenshot: " + text.getString()));
                    LOGGER.warn("[GUI1165] screenshot_saved");
                } catch (RuntimeException exception) {
                    LOGGER.error("[GUI1165] screenshot_failed", exception);
                }
                client.stop();
            }
            return;
        }
        if (!connectStarted && ticks >= 40) {
            connectStarted = true;
            client.openScreen(new ConnectScreen(client.currentScreen, client, "127.0.0.1", 25565));
            LOGGER.warn("[GUI1165] connect_started");
        }
    }
}
