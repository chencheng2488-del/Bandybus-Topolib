package com.bandybus.topolib.adapter.forge.v1_6_4.client;

import com.bandybus.topolib.adapter.forge.v1_6_4.net.Forge164Network;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;

/**
 * 1.6.4 节点界面：状态 + 8 个过滤字段 + 应用/关闭。
 *
 * <p>Java 7 目标，不使用 lambda。</p>
 */
public final class GuiTopolib164 extends GuiScreen {

    private static final String[] LABELS = {
            "允许类型", "允许资源", "允许维度", "允许 Owner",
            "禁止类型", "禁止资源", "禁止维度", "禁止 Owner"
    };

    private final int x;
    private final int y;
    private final int z;
    private final GuiTextField[] fields = new GuiTextField[8];
    private GuiButton apply;
    private GuiButton close;
    private int ticks;

    public GuiTopolib164(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    public void initGui() {
        int left = width / 2 - 170;
        int top = height / 2 - 110;
        buttonList.clear();
        for (int i = 0; i < fields.length; i++) {
            fields[i] = new GuiTextField(fontRenderer,
                    left + 100, top + 56 + i * 14, 200, 12);
            fields[i].setMaxStringLength(1024);
        }
        buttonList.add(apply = new GuiButton(0, left + 70, top + 174, 70, 20, "应用"));
        buttonList.add(close = new GuiButton(1, left + 180, top + 174, 70, 20, "关闭"));
        buttonList.add(new GuiButton(2, left + 20, top + 196, 90, 20, "Stack: src"));
        buttonList.add(new GuiButton(3, left + 116, top + 196, 90, 20, "Stack: sink"));
        buttonList.add(new GuiButton(4, left + 212, top + 196, 90, 20, "Stack: both"));
        requestState();
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        ticks++;
        if (ticks % 20 == 0) {
            requestState();
        }
        for (int i = 0; i < fields.length; i++) {
            if (fields[i] != null) {
                fields[i].updateCursorCounter();
            }
        }
        applySnapshot();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTick) {
        drawDefaultBackground();
        int left = width / 2 - 170;
        int top = height / 2 - 105;
        net.minecraft.client.gui.Gui.drawRect(left, top, left + 340, top + 220, 0xC0101010);
        fontRenderer.drawString("Topolib 1.6.4", left + 12, top + 4, 0xFFFFFF);
        if (ClientState164.typeId == null || ClientState164.typeId.isEmpty()) {
            fontRenderer.drawString("等待服务端状态...", left + 12, top + 20, 0xAAAAAA);
        } else {
            fontRenderer.drawString("类型: " + ClientState164.typeId,
                    left + 12, top + 20, 0xCCCCCC);
            fontRenderer.drawString("网络: " + ClientState164.networkId
                    + "  缓冲: " + ClientState164.buffer + "/" + ClientState164.capacity
                    + "  连接: " + ClientState164.links, left + 12, top + 32, 0xCCCCCC);
            fontRenderer.drawString("方向: " + ClientState164.direction,
                    left + 12, top + 44, 0xCCCCCC);
        }
        for (int i = 0; i < LABELS.length; i++) {
            fontRenderer.drawString(LABELS[i], left + 12, top + 58 + i * 14, 0xAAAAAA);
        }
        for (int i = 0; i < fields.length; i++) {
            if (fields[i] != null) {
                fields[i].drawTextBox();
            }
        }
        super.drawScreen(mouseX, mouseY, partialTick);
    }

    @Override
    public void mouseClicked(int mouseX, int mouseY, int button) {
        super.mouseClicked(mouseX, mouseY, button);
        try {
            for (int i = 0; i < fields.length; i++) {
                if (fields[i] != null) {
                    fields[i].mouseClicked(mouseX, mouseY, button);
                }
            }
        } catch (Exception exception) {
            // 1.6.4 的鼠标回调会抛 IOException；吞掉不影响按钮
        }
    }

    @Override
    protected void keyTyped(char character, int key) {
        if (key == 1) {
            mc.displayGuiScreen(null);
            return;
        }
        boolean handled = false;
        for (int i = 0; i < fields.length; i++) {
            if (fields[i] != null && fields[i].isFocused()
                    && fields[i].textboxKeyTyped(character, key)) {
                handled = true;
            }
        }
        if (!handled) {
            super.keyTyped(character, key);
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button == apply) {
            sendFilter();
        } else if (button == close) {
            mc.displayGuiScreen(null);
        } else if (button.id == 2) {
            sendStack("source");
        } else if (button.id == 3) {
            sendStack("sink");
        } else if (button.id == 4) {
            sendStack("both");
        }
    }

    private void sendStack(String mode) {
        Forge164Network.setStackDirection(x, y, z, mode);
        System.out.println("[SELFTEST164] stackmode_sent=" + mode);
    }

    /** 自动测试用：按 id 点击方向按钮。 */
    public void clickStack(String mode) {
        for (Object entry : buttonList) {
            GuiButton button = (GuiButton) entry;
            if ((button.id == 2 && "source".equals(mode))
                    || (button.id == 3 && "sink".equals(mode))
                    || (button.id == 4 && "both".equals(mode))) {
                mouseClicked(button.xPosition + 2, button.yPosition + 2, 0);
            }
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private void requestState() {
        Forge164Network.requestState(x, y, z);
    }

    private void sendFilter() {
        String[] values = new String[fields.length];
        for (int i = 0; i < fields.length; i++) {
            values[i] = fields[i] == null ? "" : fields[i].getText();
        }
        Forge164Network.setFilter(x, y, z, values);
        System.out.println("[SELFTEST164] filter_sent allowTypes=" + values[0]);
    }

    private void applySnapshot() {
        for (int i = 0; i < fields.length; i++) {
            if (fields[i] != null && !fields[i].isFocused()) {
                String value = ClientState164.field(i);
                if (!value.equals(fields[i].getText())) {
                    fields[i].setText(value);
                }
            }
        }
    }

    /** 自动测试用：写入一个过滤字段，走真实 mouseClicked -> button -> actionPerformed。 */
    public void setFilterValue(int index, String value) {
        if (fields[index] != null) {
            fields[index].setText(value);
        }
    }

    /** 自动测试用：模拟点击“应用”按钮。 */
    public void clickApply() {
        mouseClicked(apply.xPosition + 2, apply.yPosition + 2, 0);
    }
}
