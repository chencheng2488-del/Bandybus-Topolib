package com.bandybus.topolib.adapter.forge.v1_6_4.client;

import com.bandybus.topolib.adapter.forge.v1_6_4.net.Forge164Network;
import cpw.mods.fml.common.ITickHandler;
import cpw.mods.fml.common.TickType;
import cpw.mods.fml.common.registry.TickRegistry;
import cpw.mods.fml.relauncher.Side;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ScreenShotHelper;

import java.util.EnumSet;

/**
 * 1.6.4 客户端自动验收；Java 7 目标，不能使用 lambda。
 *
 * <p>截图必须在客户端渲染线程执行（1.6.4 从普通线程调
 * {@code ScreenShotHelper} 会抛 "No OpenGL context found"），所以这里用
 * {@link ITickHandler} 在 tick 末尾真正截图；工作线程只负责等玩家、发命令、
 * 发 ping 和收尾。</p>
 */
public final class Forge164ClientAuto {

    private static volatile boolean requested;
    private static volatile boolean captured;
    private static boolean started;

    private Forge164ClientAuto() {
    }

    public static void start() {
        if (started) {
            return;
        }
        started = true;
        TickRegistry.registerTickHandler(new ITickHandler() {
            @Override
            public void tickStart(EnumSet<TickType> type, Object... tickData) {
            }

            @Override
            public void tickEnd(EnumSet<TickType> type, Object... tickData) {
                if (!requested || captured) {
                    return;
                }
                Minecraft minecraft = Minecraft.getMinecraft();
                ScreenShotHelper.saveScreenshot(minecraft.mcDataDir,
                        minecraft.displayWidth, minecraft.displayHeight);
                captured = true;
                System.out.println("[SELFTEST164] screenshot_saved");
            }

            @Override
            public EnumSet<TickType> ticks() {
                return EnumSet.of(TickType.CLIENT);
            }

            @Override
            public String getLabel() {
                return "topolib-autoshot";
            }
        }, Side.CLIENT);

        Thread thread = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Thread.sleep(18000L);
                    Minecraft minecraft = Minecraft.getMinecraft();
                    for (int i = 0; i < 60 && minecraft.thePlayer == null; i++) {
                        Thread.sleep(1000L);
                    }
                    if (minecraft.thePlayer == null) {
                        System.out.println("[SELFTEST164] client_no_player");
                    } else {
                        minecraft.thePlayer.sendChatMessage("/topolib gui");
                        Thread.sleep(3000L);
                        System.out.println("[SELFTEST164] client_screen="
                                + (minecraft.currentScreen == null
                                ? "null" : minecraft.currentScreen.getClass().getSimpleName()));
                        Forge164Network.ping(0, 64, 0);
                        Thread.sleep(1000L);
                        requested = true;
                        for (int i = 0; i < 50 && !captured; i++) {
                            Thread.sleep(100L);
                        }
                        if (!captured) {
                            System.out.println("[SELFTEST164] screenshot_timeout");
                        }
                    }
                    Thread.sleep(500L);
                    minecraft.shutdown();
                } catch (Exception exception) {
                    System.out.println("[SELFTEST164] client_auto_error " + exception);
                }
            }
        }, "topolib-client-auto");
        thread.setDaemon(true);
        thread.start();
    }
}
