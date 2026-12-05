package com.bandybus.topolib.forge.client;

import com.bandybus.topolib.forge.net.TopolibSimpleNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import org.apache.logging.log4j.LogManager;

/**
 * 1.21.1 客户端自动验收：进服 -> /topolib here -> /topolib gui ->
 * 点 Stack: src -> 填过滤并点应用 -> 截图 -> 关界面截聊天 -> 停客户端。
 */
public final class TopolibClientAutoTest1211 {


    private static int stage;
    private static int ticks;
    private static boolean done;

    private TopolibClientAutoTest1211() {
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.addListener(TopolibClientAutoTest1211::onTick);
    }

    private static void log(String message) {
        LogManager.getLogger("TopolibGui1211").warn(message);
    }

    private static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || done
                || !Boolean.getBoolean("topolib.gui1211")) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.player.connection == null) {
            return;
        }
        ticks++;
        if (stage == 0) {
            minecraft.player.connection.sendCommand("topolib here");
            log("here_sent");
            next();
            return;
        }
        if (stage == 1 && ticks > 20) {
            minecraft.player.connection.sendCommand("topolib gui");
            log("command_sent");
            next();
            return;
        }
        if (stage == 2) {
            if (!(minecraft.screen instanceof TopolibClientHooks1211.TopolibScreen1211 screen)) {
                if (ticks > 200) {
                    log("screen_timeout");
                    finish(minecraft);
                }
                return;
            }
            if (ticks < 20) {
                return;
            }
            Button source = screen.stackSourceButton();
            screen.mouseClicked(source.getX() + 2, source.getY() + 2, 0);
            log("stack_click_sent=source");
            next();
            return;
        }
        if (stage == 3 && ticks > 20) {
            TopolibSimpleNetwork.StateSnapshot snapshot = ClientStateCache1211.current();
            log("state=" + (snapshot == null ? "null"
                    : "type=" + snapshot.typeId() + " stackDirection=" + snapshot.stackDirection()));
            if (minecraft.screen instanceof TopolibClientHooks1211.TopolibScreen1211 screen) {
                screen.box(0).setValue("bandybus_topolib_test:sink");
                Button apply = screen.applyButton();
                screen.mouseClicked(apply.getX() + 2, apply.getY() + 2, 0);
                log("filter_click_sent");
            }
            next();
            return;
        }
        if (stage == 4 && ticks > 100) {
            screenshot(minecraft);
            log("screenshot_saved");
            next();
            return;
        }
        if (stage == 5 && ticks > 30) {
            minecraft.setScreen(null);
            log("screen_closed");
            next();
            return;
        }
        if (stage == 6 && ticks > 20) {
            minecraft.player.connection.sendCommand("topolib linkertest");
            log("linkertest_sent");
            next();
            return;
        }
        if (stage == 7 && ticks > 30) {
            useLinker(minecraft, 1);
            log("linker_click_a");
            next();
            return;
        }
        if (stage == 8 && ticks > 10) {
            useLinker(minecraft, 3);
            log("linker_click_b");
            next();
            return;
        }
        if (stage == 9 && ticks > 10) {
            screenshot(minecraft);
            log("linker_chat_screenshot_saved");
            next();
            return;
        }
        if (stage == 10 && ticks > 20) {
            log("DONE");
            finish(minecraft);
        }
    }

    private static void useLinker(Minecraft minecraft, int dx) {
        if (minecraft.player == null || minecraft.gameMode == null) {
            return;
        }
        net.minecraft.core.BlockPos pos = minecraft.player.blockPosition().offset(dx, -1, 0);
        minecraft.gameMode.useItemOn(minecraft.player,
                net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(
                        new net.minecraft.world.phys.Vec3(pos.getX() + 0.5D,
                                pos.getY() + 1.0D, pos.getZ() + 0.5D),
                        net.minecraft.core.Direction.UP, pos, false));
    }

    private static void next() {
        stage++;
        ticks = 0;
    }

    private static void finish(Minecraft minecraft) {
        done = true;
        minecraft.stop();
    }

    private static void screenshot(Minecraft minecraft) {
        net.minecraft.client.Screenshot.grab(minecraft.gameDirectory,
                minecraft.getMainRenderTarget(), message -> LogManager
                        .getLogger("TopolibGui1211").warn("screenshot: {}", message.getString()));
    }
}
