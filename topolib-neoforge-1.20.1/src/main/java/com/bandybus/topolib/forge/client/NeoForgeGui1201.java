package com.bandybus.topolib.forge.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** NeoForge 1.20.1 真实客户端验收：quickPlay 连接后发命令并截图。 */
@Mod.EventBusSubscriber(modid = "bandybus_topolib", bus = Mod.EventBusSubscriber.Bus.FORGE,
        value = Dist.CLIENT)
public final class NeoForgeGui1201 {

    private static final Logger LOGGER = LogManager.getLogger("TopolibGui1201");
    private static int ticks;
    private static boolean commandSent, shot;

    private NeoForgeGui1201() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !Boolean.getBoolean("topolib.gui1201")) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            return;
        }
        ticks++;
        if (!commandSent && ticks >= 60) {
            commandSent = true;
            client.player.connection.sendCommand("topolib test");
            LOGGER.warn("[GUI1201] command_sent");
            return;
        }
        if (commandSent && !shot && ticks >= 320) {
            shot = true;
            LOGGER.warn("[GUI1201] screen=" + (client.screen == null
                    ? "null" : client.screen.getClass().getName()));
            Screenshot.grab(client.gameDirectory, client.getMainRenderTarget(),
                    component -> LOGGER.warn("[GUI1201] screenshot: " + component.getString()));
            client.stop();
        }
    }
}
