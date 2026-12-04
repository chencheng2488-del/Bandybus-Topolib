package com.bandybus.topolib.forge.client;

import com.bandybus.topolib.forge.net.TopolibSimpleNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** 1.21.1 最小客户端界面：显示坐标 + Ping 回服务端。 */
public final class TopolibClientHooks1211 {

    private TopolibClientHooks1211() {
    }

    public static void open(int x, int y, int z) {
        Minecraft.getInstance().setScreen(new TopolibScreen1211(x, y, z));
    }

    public static final class TopolibScreen1211 extends Screen {

        private final int x;
        private final int y;
        private final int z;

        TopolibScreen1211(int x, int y, int z) {
            super(Component.literal("Topolib 1.21.1"));
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        protected void init() {
            addRenderableWidget(Button.builder(Component.literal("Ping"), b -> {
                TopolibSimpleNetwork.ping(x, y, z);
                if (minecraft != null && minecraft.player != null) {
                    minecraft.player.displayClientMessage(Component.literal("[topolib] ping sent"), true);
                }
            }).bounds(width / 2 - 40, height / 2 + 20, 80, 20).build());
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            super.render(graphics, mouseX, mouseY, partialTick);
            graphics.drawCenteredString(font, "node " + x + " " + y + " " + z,
                    width / 2, height / 2 - 10, 0xFFFFFF);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
