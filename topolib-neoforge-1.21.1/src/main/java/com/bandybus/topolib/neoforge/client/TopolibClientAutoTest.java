package com.bandybus.topolib.neoforge.client;

import com.bandybus.topolib.neoforge.net.TopolibPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** 只在客户端运行：{@code TOPOLIB_GUI1211=true} 时自动打开界面并截图。 */
public final class TopolibClientAutoTest {

    private static final Logger LOGGER = LogManager.getLogger("TopolibGui1211");
    private static int ticks;
    private static boolean commandSent;
    private static boolean linkerSent;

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
        } else if (ticks == 80) {
            if (minecraft.screen instanceof TopolibEndpointScreen screen) {
                int left = screen.width / 2 - 170;
                int top = screen.height / 2 - 105;
                screen.mouseClicked(left + 8 + 40, top + 196 + 10, 0);
                LOGGER.warn("stack_button_clicked");
            }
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
        if (ticks == 5) {
            int left = minecraft.screen.width / 2 - 170;
            int top = minecraft.screen.height / 2 - 105;
            minecraft.screen.mouseClicked(left + 8 + 40, top + 196 + 10, 0);
            LOGGER.warn("real_stack_click");
        } else if (ticks == 20) {
            TopolibPayloads.State state = TopolibClientHooks.state();
            if (state != null) {
                PacketDistributor.sendToServer(new TopolibPayloads.SetFilter(state.pos(),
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
