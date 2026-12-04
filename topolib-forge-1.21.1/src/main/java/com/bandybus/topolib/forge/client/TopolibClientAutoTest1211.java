package com.bandybus.topolib.forge.client;

import com.bandybus.topolib.forge.net.TopolibSimpleNetwork;
import net.minecraft.client.Minecraft;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.common.MinecraftForge;
import org.apache.logging.log4j.LogManager;

/** 1.21.1 客户端自动验收：/topolib gui -> OpenGui -> Screen -> Ping。 */
public final class TopolibClientAutoTest1211 {

    private static int ticks;
    private static boolean commandSent;
    private static boolean guiSent;
    private static boolean pingSent;
    private static boolean screenshotSent;

    private TopolibClientAutoTest1211() {
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.addListener(TopolibClientAutoTest1211::onTick);
    }

    private static void onTick(TickEvent.ClientTickEvent event) {
        if (!Boolean.getBoolean("topolib.gui1211")) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.screen == null) {
            return;
        }
        if (!commandSent) {
            commandSent = true;
            minecraft.player.connection.sendCommand("topolib here");
            LogManager.getLogger("TopolibGui1211").warn("here_sent");
            return;
        }
        if (!guiSent) {
            guiSent = true;
            minecraft.player.connection.sendCommand("topolib gui");
            LogManager.getLogger("TopolibGui1211").warn("command_sent");
            return;
        }
        ticks++;
        if (!(minecraft.screen instanceof TopolibClientHooks1211.TopolibScreen1211)) {
            return;
        }
        if (!pingSent) {
            pingSent = true;
            TopolibSimpleNetwork.ping(0, 64, 0);
            TopolibSimpleNetwork.setFilter("sink", true);
            LogManager.getLogger("TopolibGui1211").warn("screen_open ping_sent filter_sent");
        } else if (!screenshotSent) {
            screenshotSent = true;
            net.minecraft.client.Screenshot.grab(minecraft.gameDirectory,
                    minecraft.getMainRenderTarget(), message -> LogManager.getLogger("TopolibGui1211")
                            .warn("screenshot: {}", message.getString()));
            LogManager.getLogger("TopolibGui1211").warn("screenshot_saved");
        } else if (ticks > 80) {
            LogManager.getLogger("TopolibGui1211").warn("DONE");
            minecraft.stop();
        }
    }
}
