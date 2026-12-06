package com.bandybus.topolib.adapter.forge.v1_7_10.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

/** 只在客户端加载的桥。 */
public final class TopolibClientHooks {

    private TopolibClientHooks() {
    }

    public static void open(int x, int y, int z) {
        Minecraft.getMinecraft().displayGuiScreen(new GuiTopolibEndpoint(x, y, z));
    }

    public static void refresh() {
        GuiScreen screen = Minecraft.getMinecraft().currentScreen;
        if (screen instanceof GuiTopolibEndpoint) {
            screen.updateScreen();
        }
    }
}
