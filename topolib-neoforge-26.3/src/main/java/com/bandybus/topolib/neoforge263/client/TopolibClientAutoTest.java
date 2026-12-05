package com.bandybus.topolib.neoforge263.client;

import com.bandybus.topolib.neoforge263.net.TopolibPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** 只在客户端运行：{@code TOPOLIB_GUI263=true} 时自动打开界面、点 Stack 按钮并截图。 */
public final class TopolibClientAutoTest {

    private static final Logger LOGGER = LogManager.getLogger("TopolibGui263");
    private static int ticks;
    private static int joinTicks;
    private static boolean commandSent;
    private static boolean linkerSent;
    private static boolean stackClicked;
    private static boolean screenOpened;

    private TopolibClientAutoTest() {
    }

    public static void register(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(TopolibClientAutoTest::onTick);
    }

    private static void shoot(Minecraft minecraft, String label) {
        // 26.3 删掉了 Minecraft#getMainRenderTarget，改走 gameRenderer.mainRenderTarget()。
        Screenshot.grab(minecraft.gameDirectory, minecraft.gameRenderer.mainRenderTarget(),
                message -> LOGGER.warn("{}: {}", label, message.getString()));
    }

    private static void onTick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("topolib.gui263")) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (Boolean.getBoolean("topolib.quickplay")) {
            realWorld(minecraft);
            return;
        }
        if (!screenOpened) {
            screenOpened = true;
            TopolibClientHooks.accept(new TopolibPayloads.State(BlockPos.ZERO,
                    "bandybus_topolib_test:source", 7L, 42L, 100L, 2, "NONE",
                    TopolibPayloads.FilterData.empty()));
            minecraft.setScreenAndShow(new TopolibEndpointScreen(BlockPos.ZERO));
            LOGGER.warn("screen_opened");
        }
        ticks++;
        if (ticks == 60) {
            shoot(minecraft, "screenshot");
            LOGGER.warn("screenshot_saved");
        } else if (ticks == 100) {
            minecraft.stop();
        }
    }

    /** quickPlay 世界：真实命令打开界面，真实点击 Stack 按钮，等回包后截图。 */
    private static void realWorld(Minecraft minecraft) {
        if (minecraft.player == null) {
            return;
        }
        if (++joinTicks < 100) {
            return;
        }
        if (!commandSent) {
            commandSent = true;
            minecraft.player.connection.sendCommand("topolib test");
            LOGGER.warn("command_sent");
            return;
        }
        if (!linkerSent) {
            linkerSent = true;
            minecraft.player.connection.sendCommand("topolib linkertest");
            LOGGER.warn("linker_command_sent");
            return;
        }
        ticks++;
        if (!stackClicked) {
            if (ticks < 20) {
                return;
            }
            if (!(minecraft.gui.screen() instanceof TopolibEndpointScreen screen)) {
                // 命令发出后很久没有界面时把现象写进日志再退出，不让自动化无限挂起。
                if (ticks >= 400) {
                    LOGGER.warn("screen_timeout");
                    minecraft.stop();
                }
                return;
            }
            // 真实点击 Stack: src 按钮，由 Screen 的鼠标分发触发 onPress。
            stackClicked = true;
            int left = screen.width / 2 - 170;
            int top = screen.height / 2 - 105;
            screen.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(
                    left + 8 + 40, top + 196 + 10,
                    new net.minecraft.client.input.MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT, 0)), false);
            LOGGER.warn("stack_click_sent=source");
            return;
        }
        if (ticks == 60) {
            // 服务端在 stackmode 后主动推回 State，这里应能看到 SOURCE。
            TopolibPayloads.State state = TopolibClientHooks.state();
            LOGGER.warn("state={}", state == null ? "null" : state);
            shoot(minecraft, "screenshot");
            LOGGER.warn("screenshot_saved");
        } else if (ticks == 80) {
            // 关掉界面，让聊天栏里的 stackmode=SOURCE 不被界面背景盖住。
            minecraft.gui.setScreen(null);
            LOGGER.warn("screen_closed");
        } else if (ticks == 100) {
            shoot(minecraft, "chat_screenshot");
            LOGGER.warn("chat_screenshot_saved");
        } else if (ticks == 140) {
            minecraft.stop();
        }
    }
}
