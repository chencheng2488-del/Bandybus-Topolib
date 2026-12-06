package com.bandybus.topolib.fabric.client;

import com.bandybus.topolib.fabric.net.FabricNetwork;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** 1.19.2 真实客户端 GUI/网络验收。 */
public final class FabricClientAutoTest {

    private static final Logger LOGGER = LogManager.getLogger("TopolibGuiFabric1192");
    private static int ticks;
    private static boolean connectStarted;
    private static boolean filterSent;
    private static boolean stackClick;
    private static boolean testSent;
    private static int filterTicks;
    private static int linkerStage;
    private static int linkerStartTick;

    private FabricClientAutoTest() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(FabricClientAutoTest::onTick);
    }

    private static void onTick(Minecraft minecraft) {
        if (!Boolean.getBoolean("topolib.gui1192")) {
            return;
        }
        ticks++;
        if (minecraft.player == null) {
            if (!connectStarted && ticks >= 40) {
                connectStarted = true;
                ServerAddress address = ServerAddress.parseString("127.0.0.1:25566");
                ConnectScreen.startConnecting(minecraft.screen, minecraft, address,
                        new ServerData("test", "127.0.0.1:25566", false));
                LOGGER.warn("connect_started");
            }
            return;
        }
        if (!testSent) {
            testSent = true;
            net.minecraft.network.FriendlyByteBuf buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            buf.writeUtf("topolib test");
            buf.writeInstant(java.time.Instant.now());
            buf.writeLong(0L);
            new net.minecraft.commands.arguments.ArgumentSignatures(java.util.Collections.emptyList()).write(buf);
            buf.writeBoolean(false);
            new net.minecraft.network.chat.LastSeenMessages.Update(new net.minecraft.network.chat.LastSeenMessages(java.util.Collections.emptyList()), java.util.Optional.empty()).write(buf);
            minecraft.player.connection.send(new net.minecraft.network.protocol.game.ServerboundChatCommandPacket(buf));
            LOGGER.warn("test_command_sent");
            return;
        }
        if (!stackClick && minecraft.screen instanceof FabricEndpointScreen) {
            stackClick = true;
            FabricEndpointScreen screen = (FabricEndpointScreen) minecraft.screen;
            int left = screen.width / 2 - 170;
            int top = screen.height / 2 - 105;
            screen.mouseClicked(left + 8 + 40, top + 196 + 10, 0);
            LOGGER.warn("stack_click_sent");
            return;
        }
        if (!filterSent && minecraft.screen instanceof FabricEndpointScreen) {
            FabricNetwork.State state = FabricClientHooks.state();
            if (state != null) {
                filterSent = true;
                filterTicks = ticks;
                FabricClientHooks.sendFilter(state.pos(),
                        new FabricNetwork.FilterData("", "bandybus_topolib_test:sink",
                                "", "", "", "", "", ""));
                LOGGER.warn("filter_sent");
            }
            return;
        }
        if (filterSent && linkerStage == 0 && ticks >= filterTicks + 40) {
            FabricNetwork.State state = FabricClientHooks.state();
            LOGGER.warn("state={}", state == null ? "null" : state);
            Screenshot.grab(minecraft.gameDirectory, minecraft.getMainRenderTarget(),
                    message -> LOGGER.warn("screenshot: {}", message.getString()));
            LOGGER.warn("screenshot_saved");
            minecraft.player.commandUnsigned("topolib linkertest");
            linkerStage = 1;
            linkerStartTick = ticks;
            LOGGER.warn("linkertest_sent");
            return;
        }
        if (linkerStage == 1 && ticks >= linkerStartTick + 40) {
            useOn(minecraft, minecraft.player.blockPosition().offset(1, -1, 0));
            linkerStage = 2;
            linkerStartTick = ticks;
            LOGGER.warn("linker_click_a");
            return;
        }
        if (linkerStage == 2 && ticks >= linkerStartTick + 10) {
            useOn(minecraft, minecraft.player.blockPosition().offset(3, -1, 0));
            linkerStage = 3;
            linkerStartTick = ticks;
            LOGGER.warn("linker_click_b");
            return;
        }
        if (linkerStage == 3 && ticks >= linkerStartTick + 40) {
            Screenshot.grab(minecraft.gameDirectory, minecraft.getMainRenderTarget(),
                    message -> LOGGER.warn("linker_chat_screenshot: {}", message.getString()));
            LOGGER.warn("linker_chat_screenshot_saved");
            linkerStage = 4;
        }
        if (linkerStage == 4 && ticks >= linkerStartTick + 60) {
            minecraft.stop();
        }
    }

    private static void useOn(Minecraft minecraft, net.minecraft.core.BlockPos pos) {
        minecraft.gameMode.useItemOn(minecraft.player,
                net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(pos).add(0.0D, 0.5D, 0.0D),
                        net.minecraft.core.Direction.UP, pos, false));
    }
}
