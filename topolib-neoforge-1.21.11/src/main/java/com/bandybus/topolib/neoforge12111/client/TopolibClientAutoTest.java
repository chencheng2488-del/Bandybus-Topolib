package com.bandybus.topolib.neoforge12111.client;

import com.bandybus.topolib.neoforge12111.net.TopolibPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** 只在客户端运行：{@code TOPOLIB_GUI1211=true} 时自动打开界面并截图。 */
public final class TopolibClientAutoTest {

    private static final Logger LOGGER = LogManager.getLogger("TopolibGui12111");
    private static int ticks;
    private static boolean commandSent;
    private static boolean linkerSent;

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
                    "bandybus_topolib_test:source", 7L, 42L, 100L, 2,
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

    /** quickPlay 世界：真正发命令，等服务器回包打开界面，再截图。 */
    private static void realWorld(Minecraft minecraft) {
        if (minecraft.player == null) {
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
        if (!(minecraft.screen instanceof TopolibEndpointScreen)) {
            return;
        }
        ticks++;
        if (ticks == 20) {
            TopolibPayloads.State state = TopolibClientHooks.state();
            if (state != null) {
                ClientPacketDistributor.sendToServer(new TopolibPayloads.SetFilter(state.pos(),
                        new TopolibPayloads.FilterData("", "bandybus_topolib_test:sink",
                                "", "", "", "", "", "")));
                LOGGER.warn("filter_sent");
            }
        } else if (ticks == 40) {
            TopolibPayloads.State state = TopolibClientHooks.state();
            LOGGER.warn("state={}", state == null ? "null" : state);
            Screenshot.grab(minecraft.gameDirectory,
                    minecraft.getMainRenderTarget(), message -> LOGGER.warn("screenshot: {}", message.getString()));
            LOGGER.warn("screenshot_saved");
        } else if (ticks == 80) {
            minecraft.stop();
        }
    }
}
