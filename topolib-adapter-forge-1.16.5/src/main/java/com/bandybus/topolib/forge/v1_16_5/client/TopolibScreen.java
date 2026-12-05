package com.bandybus.topolib.forge.v1_16_5.client;

import com.bandybus.topolib.forge.v1_16_5.TopolibNetwork;
import com.mojang.blaze3d.matrix.MatrixStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.gui.widget.button.Button;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.StringTextComponent;

/** 1.16.5 最小节点过滤界面。 */
public final class TopolibScreen extends Screen {

    private static final org.apache.logging.log4j.Logger LOGGER =
            org.apache.logging.log4j.LogManager.getLogger("TopolibGui1165");

    private final BlockPos pos;
    private final TextFieldWidget[] fields = new TextFieldWidget[2];

    public TopolibScreen(BlockPos pos) {
        super(new StringTextComponent("Topolib"));
        this.pos = pos;
    }

    @Override
    protected void init() {
        super.init();
        int left = width / 2 - 150;
        int top = height / 2 - 60;
        for (int i = 0; i < fields.length; i++) {
            TextFieldWidget field = new TextFieldWidget(font, left + 70,
                    top + 20 + i * 24, 200, 16, new StringTextComponent(""));
            field.setMaxLength(2048);
            fields[i] = field;
            addButton(field);
        }
        addButton(new Button(left + 100, top + 90, 100, 20,
                new StringTextComponent("应用过滤"), button -> apply()));
        addButton(new Button(left + 8, top + 134, 80, 20,
                new StringTextComponent("Stack: src"), button -> command("source")));
        addButton(new Button(left + 96, top + 134, 80, 20,
                new StringTextComponent("Stack: sink"), button -> command("sink")));
        addButton(new Button(left + 184, top + 134, 80, 20,
                new StringTextComponent("Stack: both"), button -> command("both")));
        addButton(new Button(left + 210, top + 90, 80, 20,
                new StringTextComponent("关闭"), button -> onClose()));
    }

    @Override
    public void tick() {
        super.tick();
        TopolibNetwork.State state = TopolibClient.state();
        if (state == null || !pos.equals(state.pos())) {
            return;
        }
        if (!fields[0].isFocused()) {
            fields[0].setValue(state.filter().allowTypes());
        }
        if (!fields[1].isFocused()) {
            fields[1].setValue(state.filter().denyTypes());
        }
    }

    @Override
    public void render(MatrixStack pose, int mouseX, int mouseY, float partialTick) {
        renderBackground(pose);
        int left = width / 2 - 150;
        int top = height / 2 - 60;
        fill(pose, left - 8, top - 8, left + 318, top + 162, 0xE0101010);
        font.draw(pose, "Topolib: " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ(),
                left, top, 0xFFFFFF);
        TopolibNetwork.State state = TopolibClient.state();
        syncFields(state);
        if (state != null) {
            font.draw(pose, "网络: " + state.network() + "   缓冲: "
                    + state.buffer() + "/" + state.capacity() + "   连接: " + state.links(),
                    left, top + 12, 0xAAAAAA);
            font.draw(pose, "方向: " + state.stackDirection(), left + 8, top + 116, 0xCCCCCC);
        }
        font.draw(pose, "允许类型", left, top + 24, 0xCCCCCC);
        font.draw(pose, "禁止类型", left, top + 48, 0xCCCCCC);
        super.render(pose, mouseX, mouseY, partialTick);
    }

    private void syncFields(TopolibNetwork.State state) {
        if (state == null || !pos.equals(state.pos())) {
            return;
        }
        if (!fields[0].isFocused()) {
            fields[0].setValue(state.filter().allowTypes());
        }
        if (!fields[1].isFocused()) {
            fields[1].setValue(state.filter().denyTypes());
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        for (TextFieldWidget field : fields) {
            if (field.isFocused() && field.keyPressed(keyCode, scanCode, modifiers)) {
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        for (TextFieldWidget field : fields) {
            if (field.isFocused() && field.charTyped(codePoint, modifiers)) {
                return true;
            }
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Stack 按钮走真实的聊天命令通道（1.16.5 用带斜杠的聊天包触发命令）。 */
    private void command(String mode) {
        LOGGER.warn("stackmode_button={}", mode);
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            minecraft.player.connection.send(
                    new net.minecraft.network.play.client.CChatMessagePacket(
                            "/topolib stackmode " + mode));
        }
    }

    private void apply() {
        TopolibNetwork.FilterData filter = new TopolibNetwork.FilterData(
                fields[0].getValue(), fields[1].getValue());
        TopolibNetwork.CHANNEL.sendToServer(new TopolibNetwork.SetFilter(pos, filter));
    }
}
