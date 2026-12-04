package com.bandybus.topolib.adapter.forge.v1_7_10.client;

import com.bandybus.topolib.adapter.forge.v1_7_10.net.Forge1710Network;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import org.lwjgl.input.Keyboard;

/** 1.7.10 极简节点界面。 */
public final class GuiTopolibEndpoint extends GuiScreen {

    private static final String[] LABELS = {"类型", "资源", "维度", "Owner"};
    private final int x, y, z;
    private final GuiTextField[] fields = new GuiTextField[8];

    public GuiTopolibEndpoint(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    public void initGui() {
        buttonList.clear();
        int left = width / 2 - 170;
        int top = height / 2 - 105;
        for (int i = 0; i < fields.length; i++) {
            int column = i % 2;
            int row = i / 2;
            fields[i] = new GuiTextField(fontRendererObj, left + 70 + column * 150,
                    top + 50 + row * 24, 120, 16);
            fields[i].setMaxStringLength(2048);
        }
        buttonList.add(new GuiButton(0, left + 220, top + 170, 100, 20, "应用过滤"));
        buttonList.add(new GuiButton(1, left + 100, top + 170, 100, 20, "关闭"));
        Forge1710Network.INSTANCE.sendToServer(new Forge1710Network.RequestStateMessage(x, y, z));
    }

    @Override
    public void updateScreen() {
        for (GuiTextField field : fields) {
            if (field != null) field.updateCursorCounter();
        }
        Forge1710Network.StateMessage state = TopolibClientState.state();
        if (state == null || state.x != x || state.y != y || state.z != z) return;
        String[] values = valuesOf(state.filter);
        for (int i = 0; i < fields.length; i++) {
            if (fields[i] != null && !fields[i].isFocused()
                    && !fields[i].getText().equals(values[i])) {
                fields[i].setText(values[i]);
            }
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        int left = width / 2 - 170;
        int top = height / 2 - 105;
        Forge1710Network.StateMessage state = TopolibClientState.state();
        drawString(fontRendererObj, state == null ? "Topolib" : state.typeId,
                left + 8, top + 4, 0xFFFFFFFF);
        if (state != null) {
            drawString(fontRendererObj, "网络: " + state.network, left + 8, top + 18, 0xFFAAAAAA);
            drawString(fontRendererObj, "缓冲: " + state.buffer + " / " + state.capacity
                    + "   连接: " + state.links, left + 8, top + 30, 0xFFAAAAAA);
        }
        drawString(fontRendererObj, "允许", left + 70, top + 42, 0xFFCCCCCC);
        drawString(fontRendererObj, "禁止", left + 220, top + 42, 0xFFCCCCCC);
        for (int row = 0; row < LABELS.length; row++) {
            drawString(fontRendererObj, LABELS[row], left + 8, top + 54 + row * 24, 0xFFCCCCCC);
        }
        for (GuiTextField field : fields) {
            if (field != null) field.drawTextBox();
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 1) {
            mc.displayGuiScreen(null);
            return;
        }
        if (button.id == 0) {
            Forge1710Network.FilterData filter = new Forge1710Network.FilterData();
            filter.allowTypes = fields[0].getText();
            filter.denyTypes = fields[1].getText();
            filter.allowResources = fields[2].getText();
            filter.denyResources = fields[3].getText();
            filter.allowDimensions = fields[4].getText();
            filter.denyDimensions = fields[5].getText();
            filter.allowOwners = fields[6].getText();
            filter.denyOwners = fields[7].getText();
            Forge1710Network.INSTANCE.sendToServer(
                    new Forge1710Network.SetFilterMessage(x, y, z, filter));
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        for (GuiTextField field : fields) {
            if (field != null && field.isFocused() && field.textboxKeyTyped(typedChar, keyCode)) {
                return;
            }
        }
        if (keyCode == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(null);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        for (GuiTextField field : fields) {
            if (field != null) field.mouseClicked(mouseX, mouseY, mouseButton);
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private static String[] valuesOf(Forge1710Network.FilterData filter) {
        return new String[]{filter.allowTypes, filter.denyTypes, filter.allowResources,
                filter.denyResources, filter.allowDimensions, filter.denyDimensions,
                filter.allowOwners, filter.denyOwners};
    }
}
