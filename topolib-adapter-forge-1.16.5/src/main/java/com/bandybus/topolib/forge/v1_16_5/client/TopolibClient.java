package com.bandybus.topolib.forge.v1_16_5.client;

import com.bandybus.topolib.forge.v1_16_5.TopolibNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.ConnectingScreen;
import net.minecraft.network.play.client.CChatMessagePacket;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.StringTextComponent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** 1.16.5 客户端缓存、界面入口与本地界面截图验收。 */
public final class TopolibClient {

    private static final Logger LOGGER = LogManager.getLogger("TopolibGui1165");
    private static TopolibNetwork.State state;
    private static int ticks;
    private static boolean opened;
    private static boolean shot;
    private static BlockPos openedPos;
    private static boolean commandSent;
    private static boolean filterSent;
    private static int filterAtTicks;
    private static boolean connectStarted;

    private TopolibClient() {
    }

    public static void install() {
        if (Boolean.getBoolean("topolib.gui1165")) {
            MinecraftForge.EVENT_BUS.addListener(TopolibClient::onClientTick);
        }
    }

    public static void accept(TopolibNetwork.State next) {
        state = next;
    }

    public static TopolibNetwork.State state() {
        return state;
    }

    public static void open(BlockPos pos) {
        openedPos = pos;
        Minecraft.getInstance().setScreen(new TopolibScreen(pos));
    }

    private static void networkTick(Minecraft minecraft) {
        if (minecraft.player == null) {
            return;
        }
        ticks++;
        if (!commandSent && ticks >= 60) {
            minecraft.player.connection.send(new CChatMessagePacket("/topolib test"));
            commandSent = true;
            LOGGER.warn("command_sent");
        }
        if (commandSent && !filterSent && ticks >= 100 && openedPos != null) {
            TopolibNetwork.CHANNEL.sendToServer(new TopolibNetwork.SetFilter(openedPos,
                    new TopolibNetwork.FilterData("", "bandybus_topolib_test:sink")));
            filterSent = true;
            filterAtTicks = ticks;
            LOGGER.warn("filter_sent");
        }
        if (filterSent && !shot && state != null && ticks >= filterAtTicks + 40) {
            shot = true;
            LOGGER.warn("state=" + state.typeId() + " filter.deny=" + state.filter().denyTypes()
                    + " buffer=" + state.buffer() + "/" + state.capacity());
            try {
                ScreenShotHelper.grab(minecraft.gameDirectory,
                        minecraft.getWindow().getWidth(), minecraft.getWindow().getHeight(),
                        minecraft.getMainRenderTarget(),
                        component -> LOGGER.warn("screenshot: " + component.getString()));
                LOGGER.warn("screenshot_saved");
            } catch (RuntimeException exception) {
                LOGGER.error("screenshot_failed", exception);
            }
            minecraft.stop();
        }
    }

    private static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ticks++;
        if (minecraft.getConnection() != null) {
            networkTick(minecraft);
            return;
        }
        if (!connectStarted && minecraft.player == null && ticks >= 40) {
            minecraft.setScreen(new ConnectingScreen(minecraft.screen, minecraft, "127.0.0.1", 25565));
            connectStarted = true;
            LOGGER.warn("connect_started");
        }
        if (!opened && minecraft.player == null && connectStarted && ticks >= 200) {
            accept(new TopolibNetwork.State(BlockPos.ZERO,
                    "bandybus_topolib_test:source", 7L, 42L, 100L, 2,
                    new TopolibNetwork.FilterData("", "bandybus_topolib_test:sink")));
            open(BlockPos.ZERO);
            opened = true;
            LOGGER.warn("screen_opened");
        }
        if (opened && !shot && ticks >= 80) {
            shot = true;
            try {
                ScreenShotHelper.grab(minecraft.gameDirectory,
                        minecraft.getWindow().getWidth(), minecraft.getWindow().getHeight(),
                        minecraft.getMainRenderTarget(),
                        component -> LOGGER.warn("screenshot: " + component.getString()));
                LOGGER.warn("screenshot_saved");
            } catch (RuntimeException exception) {
                LOGGER.error("screenshot_failed", exception);
            }
        }
        if (shot && ticks >= 120) {
            minecraft.stop();
        }
    }
}
