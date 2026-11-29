package com.bandybus.topolib.neoforge.client;

import com.bandybus.topolib.neoforge.net.TopolibPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** 只在客户端运行：{@code TOPOLIB_GUI1211=true} 时自动打开界面并截图。 */
public final class TopolibClientAutoTest {

    private static final Logger LOGGER = LogManager.getLogger("TopolibGui1211");
    private static int ticks;

    private TopolibClientAutoTest() {
    }

    public static void register(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(TopolibClientAutoTest::onTick);
    }

    private static void onTick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("topolib.gui1211")) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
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
}
