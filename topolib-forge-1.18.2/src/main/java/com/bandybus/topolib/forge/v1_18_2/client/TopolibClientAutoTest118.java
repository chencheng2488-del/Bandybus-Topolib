package com.bandybus.topolib.forge.v1_18_2.client;

import com.bandybus.topolib.forge.v1_18_2.TopolibMod;
import com.bandybus.topolib.forge.v1_18_2.net.TopolibNetwork118;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Forge 1.18.2 真实客户端 GUI/网络验收（rc.2：点 Stack 按钮并等回包）。 */
@Mod.EventBusSubscriber(modid = TopolibMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TopolibClientAutoTest118 {

    private static final Logger LOGGER = LogManager.getLogger("TopolibGuiForge1182");
    private static int ticks;
    private static int joinTicks;
    private static boolean connectStarted;
    private static boolean stackClicked;
    private static int sinceClick;

    private TopolibClientAutoTest118() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END
                || !Boolean.getBoolean("topolib.gui1182")) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ticks++;
        if (minecraft.player == null) {
            if (!connectStarted && ticks >= 40) {
                connectStarted = true;
                ServerAddress address = ServerAddress.parseString("127.0.0.1:25565");
                ConnectScreen.startConnecting(minecraft.screen, minecraft, address,
                        new ServerData("test", "127.0.0.1:25565", false));
                LOGGER.warn("connect_started");
            }
            return;
        }
        joinTicks++;
        if (!stackClicked) {
            if (!(minecraft.screen instanceof TopolibEndpointScreen118 screen)) {
                // 服务端 autotest 在玩家登录时创建节点并打开界面；等不到就报超时。
                if (joinTicks >= 400) {
                    LOGGER.warn("screen_timeout");
                    minecraft.stop();
                }
                return;
            }
            stackClicked = true;
            int left = screen.width / 2 - 170;
            int top = screen.height / 2 - 105;
            screen.mouseClicked(left + 8 + 40, top + 196 + 10, 0);
            LOGGER.warn("stack_click_sent=source");
            return;
        }
        sinceClick++;
        if (sinceClick == 40) {
            TopolibNetwork118.State state = TopolibClientState.state();
            LOGGER.warn("state={}", state == null ? "null" : state);
            Screenshot.grab(minecraft.gameDirectory, minecraft.getMainRenderTarget(),
                    message -> LOGGER.warn("screenshot: {}", message.getString()));
            LOGGER.warn("screenshot_saved");
        } else if (sinceClick == 60) {
            // 关掉界面，让聊天栏里的 stackmode=SOURCE 不被界面背景盖住。
            minecraft.setScreen(null);
            LOGGER.warn("screen_closed");
        } else if (sinceClick == 80) {
            Screenshot.grab(minecraft.gameDirectory, minecraft.getMainRenderTarget(),
                    message -> LOGGER.warn("chat_screenshot: {}", message.getString()));
            LOGGER.warn("chat_screenshot_saved");
        } else if (sinceClick == 100) {
            minecraft.player.chat("/topolib linkertest");
            LOGGER.warn("linkertest_sent");
        } else if (sinceClick == 130) {
            click(minecraft, minecraft.player.blockPosition().offset(1, -1, 0));
            LOGGER.warn("linker_click_a");
        } else if (sinceClick == 145) {
            click(minecraft, minecraft.player.blockPosition().offset(3, -1, 0));
            LOGGER.warn("linker_click_b");
        } else if (sinceClick == 180) {
            Screenshot.grab(minecraft.gameDirectory, minecraft.getMainRenderTarget(),
                    message -> LOGGER.warn("linker_chat_screenshot: {}", message.getString()));
            LOGGER.warn("linker_chat_screenshot_saved");
        } else if (sinceClick == 200) {
            minecraft.stop();
        }
    }

    private static void click(Minecraft minecraft, net.minecraft.core.BlockPos pos) {
        minecraft.gameMode.useItemOn(minecraft.player, minecraft.level,
                net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(pos).add(0.0D, 0.5D, 0.0D),
                        net.minecraft.core.Direction.UP, pos, false));
    }
}
