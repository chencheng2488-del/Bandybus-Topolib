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
            // 七个方向各放一个汇：无论玩家朝向哪边都至少有几条光束在视野里，
            // 同时让"连接列表分页"在截图上真的出现（一页 5 条、共 7 条）。
            int[][] offsets = {
                    {0, 0, 4}, {4, 0, 0}, {0, 0, -4}, {-4, 0, 0},
                    {4, 0, 4}, {-4, 0, 4}, {4, 0, -4}
            };
            second = first.offset(offsets[0][0], offsets[0][1], offsets[0][2]);
            // 上一次跑留下的节点会让 create 失败，先清空保证截图可重复
            command(minecraft, "topolibtest clear");
            command(minecraft, "topolibtest create source " + coords(first));
            for (int i = 0; i < offsets.length; i++) {
                BlockPos sink = first.offset(offsets[i][0], offsets[i][1], offsets[i][2]);
                command(minecraft, "topolibtest create sink " + coords(sink));
                command(minecraft, "topolibtest link " + coords(first) + " " + coords(sink));
            }
            // 打开范围显示：世界截图里应当出现以节点为中心的线框，设置页的开关应当是 ON
            command(minecraft, "topolib set " + coords(first) + " showRange 1");
            command(minecraft, "topolib set " + coords(first) + " rangeX 8");
            command(minecraft, "topolib set " + coords(first) + " rangeY 6");
            command(minecraft, "topolib set " + coords(first) + " rangeZ 8");
            log("created=8");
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
            playerCommand(minecraft, "topolib stackmode source");
            log("stackmode_sent=source");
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
            if (minecraft.screen instanceof EndpointScreen screen) {
                screen.showFilterPage();
            }
            stage = 4;
            return;
        }
        if (stage == 4 && ticks >= 200) {
            shoot(minecraft, "gui-filter");
            minecraft.setScreen(null);
            stage = 5;
            return;
        }
        if (stage == 5 && ticks >= 220) {
            shoot(minecraft, "world-beam");
            stage = 6;
            return;
        }
        if (stage == 6 && ticks >= 240) {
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

    private static void playerCommand(Minecraft minecraft, String command) {
        MinecraftServer server = minecraft.getSingleplayerServer();
        if (server == null || minecraft.player == null) {
            log("no_player_command_source");
            return;
        }
        server.execute(() -> {
            if (!server.getPlayerList().getPlayers().isEmpty()) {
                server.getCommands().performPrefixedCommand(
                        server.getPlayerList().getPlayers().get(0).createCommandSourceStack(), command);
            }
        });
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
