package com.bandybus.topolib.adapter.forge.v1_6_4.client;

import com.bandybus.topolib.adapter.forge.v1_6_4.net.Forge164Network;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;

/** 1.6.4 真实客户端界面。 */
public final class GuiTopolib164 extends GuiScreen {

    @Override
    public void initGui() {
        buttonList.add(new GuiButton(0, width / 2 - 50, height / 2 + 20, 100, 20, "Ping"));
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        drawDefaultBackground();
        super.drawScreen(mouseX, mouseY, partialTick);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) {
            Forge164Network.ping(0, 64, 0);
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
