package com.bandybus.topolib.forge.v1_19_2.client;

import com.bandybus.topolib.forge.v1_19_2.TopolibMod;
import com.bandybus.topolib.forge.v1_19_2.net.TopolibNetwork119;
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

/** Forge 1.19.2 真实客户端 GUI/网络验收。 */
@Mod.EventBusSubscriber(modid = TopolibMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TopolibClientAutoTest119 {

    private static final Logger LOGGER = LogManager.getLogger("TopolibGuiForge1192");
    private static int ticks;
    private static boolean connectStarted;
    private static boolean filterSent;
    private static int filterTicks;

    private TopolibClientAutoTest119() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END
                || !Boolean.getBoolean("topolib.gui1192")) {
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
        if (!filterSent && minecraft.screen instanceof TopolibEndpointScreen119) {
            TopolibNetwork119.State state = TopolibClientState.state();
            if (state != null) {
                filterSent = true;
                filterTicks = ticks;
                TopolibNetwork119.channel().sendToServer(
                        new TopolibNetwork119.Filter(state.pos(),
                                new TopolibNetwork119.FilterData("", "bandybus_topolib_test:sink",
                                        "", "", "", "", "", "")));
                LOGGER.warn("filter_sent");
            }
            return;
        }
        if (filterSent && ticks >= filterTicks + 40) {
            TopolibNetwork119.State state = TopolibClientState.state();
            LOGGER.warn("state={}", state == null ? "null" : state);
            Screenshot.grab(minecraft.gameDirectory, minecraft.getMainRenderTarget(),
                    message -> LOGGER.warn("screenshot: {}", message.getString()));
            LOGGER.warn("screenshot_saved");
            minecraft.stop();
        }
    }
}
