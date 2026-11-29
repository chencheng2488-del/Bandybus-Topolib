package com.bandybus.topolib.adapter.forge.v1_12_2.client;

import com.bandybus.topolib.adapter.forge.v1_12_2.net.Forge1122FilterData;
import com.bandybus.topolib.adapter.forge.v1_12_2.net.Forge1122Network;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * 无人值守 GUI 截图：只在 {@code -Dtopolib.gui1122=true} 时运行。
 * 用于验证界面能渲染、字段能填充，不代替真实点击。
 */
public final class Forge1122GuiAutoTest {

    private static final String PREFIX = "[GUI1122] ";
    private int ticks;
    private int stage;
    private boolean shot;

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || shot
                || !Boolean.getBoolean("topolib.gui1122")) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.world != null || minecraft.currentScreen == null) {
            return;
        }
        ticks++;
        if (stage == 0 && ticks >= 60) {
            Forge1122ClientState.accept(new Forge1122Network.StateMessage(
                    BlockPos.ORIGIN, "bandybus_topolib_test:source", 7L, 42L, 100L, 2,
                    new Forge1122FilterData("", "bandybus_topolib_test:sink", "", "", "", "", "", "")));
            minecraft.displayGuiScreen(new Forge1122EndpointScreen(BlockPos.ORIGIN));
            log("screen_opened");
            stage = 1;
            return;
        }
        if (stage == 1 && ticks >= 100) {
            ScreenShotHelper.saveScreenshot(minecraft.gameDir,
                    minecraft.displayWidth, minecraft.displayHeight,
                    minecraft.getFramebuffer());
            log("screenshot_saved");
            shot = true;
            minecraft.shutdown();
        }
    }

    private static void log(String message) {
        org.apache.logging.log4j.LogManager.getLogger("TopolibGui1122").info(PREFIX + message);
    }
}
