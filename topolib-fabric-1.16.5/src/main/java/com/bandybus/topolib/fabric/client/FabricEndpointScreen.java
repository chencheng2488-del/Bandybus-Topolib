package com.bandybus.topolib.fabric.client;

import com.bandybus.topolib.fabric.FabricNetwork;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.LiteralText;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

/** 1.16.5 节点界面：状态 + 过滤。 */
public final class FabricEndpointScreen extends Screen {

    private final BlockPos pos;
    private final TextFieldWidget[] fields = new TextFieldWidget[8];
    private int requestTicks;

    public FabricEndpointScreen(BlockPos pos) {
        super(new LiteralText("Topolib Node"));
        this.pos = pos;
    }

    @Override
    protected void init() {
        int left = width / 2 - 150;
        int top = 34;
        String[] labels = {"允许类型", "拒绝类型", "允许资源", "拒绝资源",
                "允许维度", "拒绝维度", "允许 Owner", "拒绝 Owner"};
        for (int i = 0; i < fields.length; i++) {
            fields[i] = new TextFieldWidget(textRenderer, left + 90, top + i * 18, 210, 16,
                    new LiteralText(labels[i]));
            fields[i].setMaxLength(512);
            addChild(fields[i]);
        }
        addButton(new ButtonWidget(left + 10, top + 8 * 18 + 6, 70, 20, new net.minecraft.text.LiteralText("Stack: src"), button -> command("source")));
        addButton(new ButtonWidget(left + 90, top + 8 * 18 + 6, 70, 20, new net.minecraft.text.LiteralText("Stack: sink"), button -> command("sink")));
        addButton(new ButtonWidget(left + 170, top + 8 * 18 + 6, 70, 20, new net.minecraft.text.LiteralText("Stack: both"), button -> command("both")));
        addButton(new ButtonWidget(width / 2 - 50, top + 8 * 18 + 6, 100, 20,
                new LiteralText("应用过滤"), button -> apply()));
        FabricClientHooks.request(pos);
    }

    @Override
    public void tick() {
        if (++requestTicks >= 20) {
            requestTicks = 0;
            FabricClientHooks.request(pos);
        }
        FabricNetwork.State state = FabricClientHooks.state();
        if (state == null || !state.pos.equals(pos)) return;
        String[] values = {state.filter.allowTypes, state.filter.denyTypes,
                state.filter.allowResources, state.filter.denyResources,
                state.filter.allowDimensions, state.filter.denyDimensions,
                state.filter.allowOwners, state.filter.denyOwners};
        for (int i = 0; i < fields.length; i++) {
            if (!fields[i].isFocused() && !fields[i].getText().equals(values[i])) {
                fields[i].setText(values[i]);
            }
        }
    }

    private void apply() {
        FabricClientHooks.sendFilter(pos, new FabricNetwork.FilterData(
                fields[0].getText(), fields[1].getText(), fields[2].getText(), fields[3].getText(),
                fields[4].getText(), fields[5].getText(), fields[6].getText(), fields[7].getText()));
    }

    @Override
    public void render(MatrixStack matrices, int mouseX, int mouseY, float delta) {
        renderBackground(matrices);
        DrawableHelper.fill(matrices, width / 2 - 165, 10, width / 2 + 165, height - 20, 0xB0101010);
        textRenderer.draw(matrices, "Topolib", width / 2 - 150, 16, 0xFFFFFF);
        String[] labels = {"allow types", "deny types", "allow resources", "deny resources",
                "allow dims", "deny dims", "allow owners", "deny owners"};
        for (int i = 0; i < fields.length; i++) {
            int y = 34 + i * 18;
            textRenderer.draw(matrices, labels[i], width / 2 - 150, y + 4, 0xE0E0E0);
            DrawableHelper.fill(matrices, width / 2 - 60, y, width / 2 + 150, y + 16, 0xFF202020);
        }
        FabricNetwork.State state = FabricClientHooks.state();
        if (state != null && state.pos.equals(pos)) {
            textRenderer.draw(matrices, "type: " + state.typeId, width / 2 - 150, 24, 0xA0A0A0);
        }
        super.render(matrices, mouseX, mouseY, delta);
        for (TextFieldWidget field : fields) {
            field.render(matrices, mouseX, mouseY, delta);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
    private void command(String mode) {
        if (net.minecraft.client.MinecraftClient.getInstance().player != null) {
            net.minecraft.client.MinecraftClient.getInstance().player.sendChatMessage("/topolib stackmode " + mode);
        }
    }
}