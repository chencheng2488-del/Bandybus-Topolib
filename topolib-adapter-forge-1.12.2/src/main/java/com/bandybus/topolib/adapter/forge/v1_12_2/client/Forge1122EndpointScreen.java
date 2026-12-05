package com.bandybus.topolib.adapter.forge.v1_12_2.client;

import com.bandybus.topolib.adapter.forge.v1_12_2.net.Forge1122FilterData;
import com.bandybus.topolib.adapter.forge.v1_12_2.net.Forge1122Network;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.util.math.BlockPos;

import java.io.IOException;

/** 1.12.2 节点界面：状态 + Stack 方向 + 过滤规则。 */
public final class Forge1122EndpointScreen extends GuiScreen {

    private static final org.apache.logging.log4j.Logger LOGGER =
            org.apache.logging.log4j.LogManager.getLogger("TopolibGui1122");

    private static final String[] LABELS = {"类型", "资源", "维度", "Owner"};
    private static final String[] KEYS = {
            "allowTypes", "denyTypes", "allowResources", "denyResources",
            "allowDimensions", "denyDimensions", "allowOwners", "denyOwners"
    };

    private final BlockPos pos;
    private final GuiTextField[] fields = new GuiTextField[8];
    private GuiButton apply;
    private GuiButton close;
    private GuiButton stackSrc;
    private GuiButton stackSink;
    private GuiButton stackBoth;
    private int ticks;

    public Forge1122EndpointScreen(BlockPos pos) {
        this.pos = pos;
    }

    @Override
    public void initGui() {
        buttonList.clear();
        int left = width / 2 - 170;
        int top = height / 2 - 105;
        for (int i = 0; i < fields.length; i++) {
            int column = i % 2;
            int row = i / 2;
            GuiTextField field = new GuiTextField(0, fontRenderer,
                    left + 70 + column * 150, top + 48 + row * 24, 120, 16);
            field.setMaxStringLength(2048);
            fields[i] = field;
        }
        buttonList.add(apply = new GuiButton(0, left + 220, top + 170, 100, 20, "应用过滤"));
        buttonList.add(stackSrc = new GuiButton(2, left + 8, top + 196, 80, 20, "Stack: src"));
        buttonList.add(stackSink = new GuiButton(3, left + 96, top + 196, 80, 20, "Stack: sink"));
        buttonList.add(stackBoth = new GuiButton(4, left + 184, top + 196, 80, 20, "Stack: both"));
        buttonList.add(close = new GuiButton(1, left + 100, top + 170, 100, 20, "关闭"));
        try {
            Forge1122Network.CHANNEL.sendToServer(new Forge1122Network.RequestState(pos));
        } catch (RuntimeException ignored) {
            // 自动截图/离线界面没有网络连接时不应崩溃；真实客户端会正常发出请求。
        }
    }

    @Override
    public void updateScreen() {
        ticks++;
        for (GuiTextField field : fields) {
            if (field != null) {
                field.updateCursorCounter();
            }
        }
        Forge1122Network.StateMessage state = Forge1122ClientState.current();
        if (state == null || !pos.equals(state.pos)) {
            return;
        }
        String[] values = valuesOf(state.filter);
        for (int i = 0; i < fields.length; i++) {
            if (fields[i] != null && !fields[i].isFocused()
                    && !fields[i].getText().equals(values[i])) {
                fields[i].setText(values[i]);
                fields[i].setCursorPosition(0);
            }
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        int left = width / 2 - 170;
        int top = height / 2 - 105;
        drawRect(left - 8, top - 8, left + 348, top + 220, 0xE0101010);
        Forge1122Network.StateMessage state = Forge1122ClientState.current();
        String title = state == null ? "Topolib" : state.typeId;
        fontRenderer.drawStringWithShadow(title, left + 8, top + 4, 0xFFFFFF);
        if (state != null) {
            fontRenderer.drawString("网络: " + (state.networkId < 0 ? "-" : state.networkId),
                    left + 8, top + 18, 0xAAAAAA);
            fontRenderer.drawString("缓冲: " + state.buffer + " / " + state.capacity
                    + "   连接: " + state.links, left + 8, top + 30, 0xAAAAAA);
            fontRenderer.drawString("方向: " + state.stackDirection, left + 8, top + 178, 0xCCCCCC);
        }
        fontRenderer.drawString("允许", left + 70, top + 38, 0xCCCCCC);
        fontRenderer.drawString("禁止", left + 220, top + 38, 0xCCCCCC);
        for (int row = 0; row < LABELS.length; row++) {
            fontRenderer.drawString(LABELS[row], left + 8, top + 52 + row * 24, 0xCCCCCC);
        }
        for (GuiTextField field : fields) {
            if (field != null) {
                field.drawTextBox();
            }
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        if (button == apply) {
            Forge1122Network.CHANNEL.sendToServer(
                    new Forge1122Network.SetFilter(pos, currentFilter()));
        } else if (button == stackSrc) {
            command("source");
        } else if (button == stackSink) {
            command("sink");
        } else if (button == stackBoth) {
            command("both");
        } else if (button == close) {
            mc.displayGuiScreen(null);
        }
    }

    /** Stack 按钮走真实的聊天命令通道（1.12.2 带斜杠的聊天包即命令）。 */
    private void command(String mode) {
        LOGGER.info("[GUI1122] stackmode_button=" + mode);
        if (mc.player != null) {
            mc.player.sendChatMessage("/topolib stackmode " + mode);
        } else {
            LOGGER.warn("[GUI1122] stackmode_no_player");
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        for (GuiTextField field : fields) {
            if (field != null) {
                field.mouseClicked(mouseX, mouseY, mouseButton);
            }
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        boolean handled = false;
        for (GuiTextField field : fields) {
            if (field != null && field.isFocused()) {
                handled |= field.textboxKeyTyped(typedChar, keyCode);
            }
        }
        if (!handled) {
            super.keyTyped(typedChar, keyCode);
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private Forge1122FilterData currentFilter() {
        return new Forge1122FilterData(
                fields[0].getText(), fields[1].getText(),
                fields[2].getText(), fields[3].getText(),
                fields[4].getText(), fields[5].getText(),
                fields[6].getText(), fields[7].getText());
    }

    private static String[] valuesOf(Forge1122FilterData filter) {
        return new String[]{
                filter.allowTypes, filter.denyTypes,
                filter.allowResources, filter.denyResources,
                filter.allowDimensions, filter.denyDimensions,
                filter.allowOwners, filter.denyOwners
        };
    }
}
