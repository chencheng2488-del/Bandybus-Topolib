package com.bandybus.topolib.test;

import com.bandybus.topolib.forge.client.EndpointScreen;
import com.bandybus.topolib.forge.menu.EndpointMenu;
import com.bandybus.topolib.forge.menu.TopolibMenus;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 自动截图：无人值守地把界面拍下来。
 *
 * <p>只在设置了系统属性 <code>topolib.autoshot=true</code> 时运行。用途是让开发环境
 * 自己验证界面——没有它，界面只能靠人肉看，而"看不了"恰恰是自动化最该补的缺口。</p>
 *
 * <p>流程：造两个节点 → 连起来 → 打开界面 → 等状态同步 → 截图 → 退出。</p>
 */
@Mod.EventBusSubscriber(modid = TestMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE,
        value = Dist.CLIENT)
public final class TopolibAutoShot {

    private static final String PREFIX = "[AUTOSHOT] ";

    private static int ticks;
    private static boolean done;
    private static BlockPos first;
    private static BlockPos second;
    private static int stage;

    private TopolibAutoShot() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || done) {
            return;
        }
        if (!Boolean.getBoolean("topolib.autoshot")) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            return;
        }
        ticks++;
        try {
            step(minecraft);
        } catch (RuntimeException exception) {
            log("exception=" + exception);
            exception.printStackTrace();
            finish(minecraft);
        }
    }

    private static void step(Minecraft minecraft) {
        if (stage == 0 && ticks >= 60) {
            first = minecraft.player.blockPosition();
            // 往正南和正东各放一个，保证无论玩家朝向哪边都至少有一条光束在视野里
            second = first.offset(0, 0, 4);
            BlockPos third = first.offset(4, 0, 0);
            command(minecraft, "topolibtest create source " + coords(first));
            command(minecraft, "topolibtest create sink " + coords(second));
            command(minecraft, "topolibtest create store " + coords(third));
            command(minecraft, "topolibtest link " + coords(first) + " " + coords(second));
            command(minecraft, "topolibtest link " + coords(first) + " " + coords(third));
            log("created=3");
            stage = 1;
            return;
        }
        if (stage == 1 && ticks >= 100) {
            MinecraftServer server = minecraft.getSingleplayerServer();
            log("server=" + (server != null));
            minecraft.setScreen(new EndpointScreen(
                    new EndpointMenu(0, minecraft.player.getInventory(), first),
                    minecraft.player.getInventory(),
                    Component.translatable("topolib.screen.title")));
            log("screen_opened=1");
            stage = 2;
            return;
        }
        if (stage == 2 && ticks >= 160) {
            shoot(minecraft, "gui-status");
            if (minecraft.screen instanceof EndpointScreen screen) {
                screen.showSettingsPage();
            }
            stage = 3;
            return;
        }
        if (stage == 3 && ticks >= 180) {
            shoot(minecraft, "gui-settings");
            minecraft.setScreen(null);
            stage = 4;
            return;
        }
        if (stage == 4 && ticks >= 200) {
            shoot(minecraft, "world-beam");
            stage = 5;
            return;
        }
        if (stage == 5 && ticks >= 220) {
            finish(minecraft);
        }
    }

    private static void shoot(Minecraft minecraft, String label) {
        net.minecraft.client.Screenshot.grab(minecraft.gameDirectory,
                minecraft.getMainRenderTarget(), text -> log(label + " saved=" + text.getString()));
    }

    private static void command(Minecraft minecraft, String command) {
        MinecraftServer server = minecraft.getSingleplayerServer();
        if (server == null) {
            log("no_singleplayer_server");
            return;
        }
        server.execute(() -> server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack(), command));
    }

    private static String coords(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    private static void finish(Minecraft minecraft) {
        done = true;
        log("DONE");
        minecraft.stop();
    }

    private static void log(String message) {
        org.apache.logging.log4j.LogManager.getLogger("TopolibAutoShot").info(PREFIX + message);
    }
}
