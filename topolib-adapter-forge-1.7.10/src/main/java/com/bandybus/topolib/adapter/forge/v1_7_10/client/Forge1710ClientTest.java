package com.bandybus.topolib.adapter.forge.v1_7_10.client;

import com.bandybus.topolib.adapter.forge.v1_7_10.net.Forge1710Network;
import net.minecraft.client.Minecraft;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.util.ScreenShotHelper;

import java.io.File;

/** 1.7.10 客户端 GUI 自测：run/topolib_gui.flag 或 -Dtopolib.gui1710 触发。 */
public final class Forge1710ClientTest {

    private static final org.apache.logging.log4j.Logger LOGGER =
            org.apache.logging.log4j.LogManager.getLogger("TopolibGui1710");

    private Forge1710ClientTest() {
    }

    private static boolean enabled() {
        return Boolean.getBoolean("topolib.gui1710")
                || new File("topolib_gui.flag").isFile();
    }

    /** 由 FMLInitializationEvent 在客户端调用；用客户端任务线程，不依赖 tick 事件。 */
    public static void start() {
        if (!enabled()) {
            LOGGER.warn("gui_test_disabled");
            return;
        }
        LOGGER.warn("gui_test_scheduled cwd=" + new File(".").getAbsolutePath());
        Thread thread = new Thread(() -> {
            try {
                Thread.sleep(15000L);
                Minecraft minecraft = Minecraft.getMinecraft();
                minecraft.addScheduledTask(() -> {
                    if (minecraft.thePlayer != null) {
                        minecraft.thePlayer.sendChatMessage("/topolib test");
                        LOGGER.warn("command_sent");
                    } else {
                        TopolibClientState.accept(new Forge1710Network.StateMessage(
                                0, 0, 0, "bandybus_topolib_test:source", 7L, 42L, 100L, 2,
                                com.bandybus.topolib.api.NodeFilterSpec.builder().build()));
                        minecraft.displayGuiScreen(new GuiTopolibEndpoint(0, 0, 0));
                        LOGGER.warn("screen_opened_offline");
                    }
                });
                Thread.sleep(5000L);
                minecraft.addScheduledTask(() -> {
                    if (minecraft.currentScreen instanceof GuiTopolibEndpoint) {
                        Forge1710Network.StateMessage state = TopolibClientState.state();
                        if (state != null) {
                            Forge1710Network.FilterData filter = new Forge1710Network.FilterData();
                            filter.denyTypes = "bandybus_topolib_test:sink";
                            Forge1710Network.INSTANCE.sendToServer(
                                    new Forge1710Network.SetFilterMessage(state.x, state.y, state.z, filter));
                            LOGGER.warn("filter_sent");
                        }
                    }
                });
                Thread.sleep(2000L);
                minecraft.addScheduledTask(() -> {
                    try {
                        Framebuffer buffer = minecraft.getFramebuffer();
                        ScreenShotHelper.saveScreenshot(minecraft.mcDataDir,
                                minecraft.displayWidth, minecraft.displayHeight, buffer);
                    } catch (Throwable throwable) {
                        LOGGER.error("screenshot_failed", throwable);
                    }
                    LOGGER.warn("screenshot_saved");
                    minecraft.shutdown();
                });
            } catch (Throwable throwable) {
                LOGGER.error("gui_test_failed", throwable);
            }
        }, "TopolibGui1710");
        thread.setDaemon(true);
        thread.start();
    }
}
