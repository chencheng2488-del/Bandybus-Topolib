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

/** 1.16.5 客户端缓存、界面入口与真实客户端验收。 */
public final class TopolibClient {

    private static final Logger LOGGER = LogManager.getLogger("TopolibGui1165");
    private static TopolibNetwork.State state;
    private static int ticks;
    private static int screenTicks;
    private static boolean fakeOpened;
    private static boolean fakeShot;
    private static boolean commandSent;
    private static boolean connectStarted;
    private static boolean stackClicked;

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
        Minecraft.getInstance().setScreen(new TopolibScreen(pos));
    }

    private static void grab(Minecraft minecraft, String label) {
        try {
            ScreenShotHelper.grab(minecraft.gameDirectory,
                    minecraft.getWindow().getWidth(), minecraft.getWindow().getHeight(),
                    minecraft.getMainRenderTarget(),
                    component -> LOGGER.warn(label + ": " + component.getString()));
        } catch (RuntimeException exception) {
            LOGGER.error(label + "_failed", exception);
        }
    }

    /** 真实服务器链路：发 /topolib test -> 等 OpenGui -> 点 Stack 按钮 -> 等回包 -> 截图。 */
    private static void networkTick(Minecraft minecraft) {
        if (minecraft.player == null) {
            return;
        }
        if (!commandSent && ticks >= 60) {
            minecraft.player.connection.send(new CChatMessagePacket("/topolib test"));
            commandSent = true;
            LOGGER.warn("command_sent");
            return;
        }
        if (!stackClicked) {
            if (!(minecraft.screen instanceof TopolibScreen)) {
                if (commandSent && ticks >= 500) {
                    LOGGER.warn("screen_timeout");
                    minecraft.stop();
                }
                return;
            }
            TopolibScreen screen = (TopolibScreen) minecraft.screen;
            stackClicked = true;
            int left = screen.width / 2 - 150;
            int top = screen.height / 2 - 60;
            screen.mouseClicked(left + 8 + 40, top + 134 + 10, 0);
            LOGGER.warn("stack_click_sent=source");
            return;
        }
        screenTicks++;
        if (screenTicks == 40) {
            TopolibNetwork.State snapshot = state;
            LOGGER.warn("state=" + (snapshot == null ? "null" : "type=" + snapshot.typeId()
                    + " stackDirection=" + snapshot.stackDirection())
                    + " buffer=" + (snapshot == null ? "-" : snapshot.buffer() + "/" + snapshot.capacity()));
            grab(minecraft, "screenshot");
            LOGGER.warn("screenshot_saved");
        } else if (screenTicks == 60) {
            minecraft.setScreen(null);
            LOGGER.warn("screen_closed");
        } else if (screenTicks == 80) {
            grab(minecraft, "chat_screenshot");
            LOGGER.warn("chat_screenshot_saved");
        } else if (screenTicks == 120) {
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
        // 连不上服务器时的本地 UI 冒烟：只验证界面能画，不冒充真实回包。
        if (!fakeOpened && minecraft.player == null && connectStarted && ticks >= 200) {
            accept(new TopolibNetwork.State(BlockPos.ZERO,
                    "bandybus_topolib_test:source", 7L, 42L, 100L, 2, "NONE",
                    new TopolibNetwork.FilterData("", "bandybus_topolib_test:sink")));
            open(BlockPos.ZERO);
            fakeOpened = true;
            LOGGER.warn("screen_opened_fake");
        }
        if (fakeOpened && !fakeShot && ticks >= 260) {
            fakeShot = true;
            grab(minecraft, "screenshot");
            LOGGER.warn("screenshot_saved");
        }
        if (fakeShot && ticks >= 300) {
            minecraft.stop();
        }
    }
}
