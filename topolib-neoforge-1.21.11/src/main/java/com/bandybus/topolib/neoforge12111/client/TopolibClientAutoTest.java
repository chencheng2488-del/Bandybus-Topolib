package com.bandybus.topolib.neoforge12111.client;

import com.bandybus.topolib.neoforge12111.net.TopolibPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** 只在客户端运行：{@code TOPOLIB_GUI12111=true} 时自动打开界面并截图。 */
public final class TopolibClientAutoTest {

    private static final Logger LOGGER = LogManager.getLogger("TopolibGui12111");
    private static int ticks;
    private static int joinTicks;
    private static boolean commandSent;
    private static boolean linkerSent;
    private static boolean stackClicked;

    private TopolibClientAutoTest() {
    }

    public static void register(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(TopolibClientAutoTest::onTick);
    }

    /** 快速进入前如果弹出讲述者/无障碍引导，自动按“继续”，不要求人工点。 */
    private static int onboardingAttempts;

    private static boolean dismissOnboarding(Minecraft minecraft) {
        if (minecraft.screen instanceof AccessibilityOnboardingScreen screen) {
            minecraft.options.onboardAccessibility = false;
            minecraft.options.save();
            onboardingAttempts++;
            if (onboardingAttempts == 1) {
                screen.onClose();
                LOGGER.warn("onboarding_dismissed");
            } else {
                minecraft.setScreen(null);
                LOGGER.warn("onboarding_forced");
            }
            return true;
        }
        onboardingAttempts = 0;
        return false;
    }
    private static void onTick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("topolib.gui12111")) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (dismissOnboarding(minecraft)) {
            return;
        }
        if (Boolean.getBoolean("topolib.quickplay")) {
            realWorld(minecraft);
            return;
        }
        if (minecraft.screen == null) {
            return;
        }
        ticks++;
        if (ticks == 60) {
            TopolibClientHooks.accept(new TopolibPayloads.State(BlockPos.ZERO,
                    "bandybus_topolib_test:source", 7L, 42L, 100L, 2, "NONE",
                    TopolibPayloads.FilterData.empty()));
            minecraft.setScreen(new TopolibEndpointScreen(BlockPos.ZERO));
            LOGGER.warn("screen_opened");
        } else if (ticks == 100) {
            Screenshot.grab(minecraft.gameDirectory,
                    minecraft.getMainRenderTarget(), message -> LOGGER.warn("screenshot: {}", message.getString()));
            LOGGER.warn("screenshot_saved");
        } else if (ticks == 140) {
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
            if (!(minecraft.screen instanceof TopolibEndpointScreen screen)) {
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
            Screenshot.grab(minecraft.gameDirectory,
                    minecraft.getMainRenderTarget(), message -> LOGGER.warn("screenshot: {}", message.getString()));
            LOGGER.warn("screenshot_saved");
        } else if (ticks == 80) {
            // 关掉界面，让聊天栏里的 stackmode=SOURCE 不被界面背景盖住。
            minecraft.setScreen(null);
            LOGGER.warn("screen_closed");
        } else if (ticks == 100) {
            Screenshot.grab(minecraft.gameDirectory,
                    minecraft.getMainRenderTarget(), message -> LOGGER.warn("chat_screenshot: {}", message.getString()));
            LOGGER.warn("chat_screenshot_saved");
        } else if (ticks == 140) {
            minecraft.stop();
        }
    }
}
