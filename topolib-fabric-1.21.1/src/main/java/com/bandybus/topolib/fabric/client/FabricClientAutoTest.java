package com.bandybus.topolib.fabric.client;

import com.bandybus.topolib.fabric.net.TopolibPayloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** 自动 GUI/网络验收：真实 quickplay 或本地假状态截图。 */
public final class FabricClientAutoTest {

    private static final Logger LOGGER = LogManager.getLogger("TopolibGuiFabric");
    private static int ticks;
    private static boolean commandSent;

    private FabricClientAutoTest() {
    }

    public static void onTick(Minecraft minecraft) {
        if (!Boolean.getBoolean("topolib.gui1211fabric")) {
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
            FabricClientHooks.accept(new TopolibPayloads.State(BlockPos.ZERO,
                    "bandybus_topolib_test:source", 7L, 42L, 100L, 2,
                    TopolibPayloads.FilterData.empty()));
            minecraft.setScreen(new FabricEndpointScreen(BlockPos.ZERO));
            LOGGER.warn("screen_opened");
        } else if (ticks == 80) {
            if (minecraft.screen instanceof FabricEndpointScreen screen) {
                int left = screen.width / 2 - 170;
                int top = screen.height / 2 - 105;
                screen.mouseClicked(left + 8 + 40, top + 196 + 10, 0);
                LOGGER.warn("stack_button_clicked");
            }
        } else if (ticks == 100) {
            Screenshot.grab(minecraft.gameDirectory, minecraft.getMainRenderTarget(),
                    message -> LOGGER.warn("screenshot: {}", message.getString()));
            LOGGER.warn("screenshot_saved");
        } else if (ticks == 140) {
            minecraft.stop();
        }
    }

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
        if (!(minecraft.screen instanceof FabricEndpointScreen)) {
            return;
        }
        ticks++;
        if (ticks == 5) {
            int left = minecraft.screen.width / 2 - 170;
            int top = minecraft.screen.height / 2 - 105;
            minecraft.screen.mouseClicked(left + 8 + 40, top + 196 + 10, 0);
            LOGGER.warn("real_stack_click");
        } else if (ticks == 20) {
            TopolibPayloads.State state = FabricClientHooks.state();
            if (state != null) {
                ClientPlayNetworking.send(new TopolibPayloads.SetFilter(state.pos(),
                        new TopolibPayloads.FilterData("", "bandybus_topolib_test:sink",
                                "", "", "", "", "", "")));
                LOGGER.warn("filter_sent");
            }
        } else if (ticks == 40) {
            TopolibPayloads.State state = FabricClientHooks.state();
            LOGGER.warn("state={}", state == null ? "null" : state);
            Screenshot.grab(minecraft.gameDirectory, minecraft.getMainRenderTarget(),
                    message -> LOGGER.warn("screenshot: {}", message.getString()));
            LOGGER.warn("screenshot_saved");
        } else if (ticks == 80) {
            minecraft.stop();
        }
    }
}
