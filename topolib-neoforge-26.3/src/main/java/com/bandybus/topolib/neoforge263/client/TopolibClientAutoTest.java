package com.bandybus.topolib.neoforge263.client;

import com.bandybus.topolib.neoforge263.net.TopolibPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** 26.2 客户端自动验证：26.2 的 screen 字段/截图 API 已改，这里只验证命令与过滤回包。 */
public final class TopolibClientAutoTest {

    private static final Logger LOGGER = LogManager.getLogger("TopolibGui263");
    private static int ticks;
    private static boolean commandSent;
    private static boolean linkerSent;
    private static boolean screenOpened;

    private TopolibClientAutoTest() {
    }

    public static void register(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(TopolibClientAutoTest::onTick);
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
                    "bandybus_topolib_test:source", 7L, 42L, 100L, 2,
                    TopolibPayloads.FilterData.empty()));
            minecraft.setScreenAndShow(new TopolibEndpointScreen(BlockPos.ZERO));
            LOGGER.warn("screen_opened");
        }
        ticks++;
        if (ticks == 60) {
            LOGGER.warn("screenshot_skipped");
        } else if (ticks == 100) {
            minecraft.stop();
        }
    }

    /** quickPlay 世界：真正发命令，等服务端回包后发过滤，再记录状态。 */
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
            LOGGER.warn("screenshot_skipped");
        } else if (ticks == 80) {
            minecraft.stop();
        }
    }
}
