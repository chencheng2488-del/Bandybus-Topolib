package com.bandybus.topolib.adapter.forge.v1_12_2.client;

import com.bandybus.topolib.adapter.forge.v1_12_2.net.Forge1122Network;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.GuiConnecting;
import net.minecraft.util.ScreenShotHelper;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * 无人值守 GUI 验收：只在 {@code -Dtopolib.gui1122=true} 时运行。
 *
 * <p>rc.2 起走真实服务器：服务端 {@code -Dtopolib.autotest1122=true} 在玩家登录时
 * 建测试节点、给玩家临时 op 并推 OpenGui；客户端等界面出现后真实点击
 * {@code Stack: src} 按钮，经聊天命令走 {@code /topolib stackmode source}，
 * 等回包后截图。</p>
 */
public final class Forge1122GuiAutoTest {

    private static final String PREFIX = "[GUI1122] ";
    private int ticks;
    private int joinTicks;
    private int sinceClick;
    private boolean connectStarted;
    private boolean testCommandSent;
    private boolean clicked;
    private boolean done;

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || done
                || !Boolean.getBoolean("topolib.gui1122")) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        ticks++;
        if (minecraft.player == null) {
            if (!connectStarted && ticks >= 40 && minecraft.currentScreen != null) {
                connectStarted = true;
                minecraft.displayGuiScreen(new GuiConnecting(minecraft.currentScreen,
                        minecraft, "127.0.0.1", 25565));
                log("connect_started");
            }
            return;
        }
        joinTicks++;
        if (!testCommandSent && joinTicks >= 80) {
            testCommandSent = true;
            minecraft.player.sendChatMessage("/topolib test");
            log("test_command_sent");
            return;
        }
        if (!clicked) {
            if (!(minecraft.currentScreen instanceof Forge1122EndpointScreen)) {
                if (joinTicks >= 400) {
                    log("screen_timeout");
                    finish(minecraft);
                }
                return;
            }
            Forge1122EndpointScreen screen = (Forge1122EndpointScreen) minecraft.currentScreen;
            clicked = true;
            net.minecraft.client.gui.ScaledResolution scaled =
                    new net.minecraft.client.gui.ScaledResolution(minecraft);
            int left = scaled.getScaledWidth() / 2 - 170;
            int top = scaled.getScaledHeight() / 2 - 105;
            try {
                screen.mouseClicked(left + 8 + 40, top + 196 + 10, 0);
            } catch (java.io.IOException exception) {
                log("stack_click_failed=" + exception);
                return;
            }
            log("stack_click_sent=source");
            return;
        }
        sinceClick++;
        if (sinceClick == 40) {
            Forge1122Network.StateMessage state = Forge1122ClientState.current();
            log("state=" + (state == null ? "null"
                    : "type=" + state.typeId + " stackDirection=" + state.stackDirection));
            shot(minecraft);
            log("screenshot_saved");
        } else if (sinceClick == 60) {
            minecraft.displayGuiScreen(null);
            log("screen_closed");
        } else if (sinceClick == 80) {
            shot(minecraft);
            log("chat_screenshot_saved");
        } else if (sinceClick == 120) {
            finish(minecraft);
        }
    }

    private static void shot(Minecraft minecraft) {
        ScreenShotHelper.saveScreenshot(minecraft.gameDir,
                minecraft.displayWidth, minecraft.displayHeight,
                minecraft.getFramebuffer());
    }

    private void finish(Minecraft minecraft) {
        done = true;
        log("DONE");
        minecraft.shutdown();
    }

    private static void log(String message) {
        org.apache.logging.log4j.LogManager.getLogger("TopolibGui1122").info(PREFIX + message);
    }
}
