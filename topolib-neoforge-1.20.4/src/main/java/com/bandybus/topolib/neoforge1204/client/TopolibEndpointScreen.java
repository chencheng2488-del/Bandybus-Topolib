package com.bandybus.topolib.neoforge1204.client;

import com.bandybus.topolib.neoforge1204.net.TopolibPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** 1.20.4 极简节点界面：状态 + Stack 方向 + 类型过滤。 */
public final class TopolibEndpointScreen extends Screen {

    private static final org.apache.logging.log4j.Logger LOGGER =
            org.apache.logging.log4j.LogManager.getLogger("TopolibGui1204");

    private static final String[] LABELS = {"类型", "资源", "维度", "Owner"};
    private static final String[] KEYS = {
            "allowTypes", "denyTypes", "allowResources", "denyResources",
            "allowDimensions", "denyDimensions", "allowOwners", "denyOwners"
    };

    private final BlockPos pos;
    private final EditBox[] boxes = new EditBox[8];

    public TopolibEndpointScreen(BlockPos pos) {
        super(Component.literal("Topolib"));
        this.pos = pos;
    }

    @Override
    protected void init() {
        super.init();
        int left = width / 2 - 170;
        int top = height / 2 - 105;
        for (int i = 0; i < boxes.length; i++) {
            int column = i % 2;
            int row = i / 2;
            EditBox box = new EditBox(font, left + 70 + column * 150, top + 50 + row * 24,
                    120, 16, Component.empty());
            box.setMaxLength(2048);
            boxes[i] = box;
            addRenderableWidget(box);
        }
        addRenderableWidget(Button.builder(Component.literal("应用过滤"), button -> applyFilter())
                .bounds(left + 220, top + 170, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Stack: src"), button -> command("source"))
                .bounds(left + 8, top + 196, 80, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Stack: sink"), button -> command("sink"))
                .bounds(left + 96, top + 196, 80, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Stack: both"), button -> command("both"))
                .bounds(left + 184, top + 196, 80, 20).build());
        addRenderableWidget(Button.builder(Component.literal("关闭"), button -> onClose())
                .bounds(left + 100, top + 170, 100, 20).build());
        try {
            PacketDistributor.SERVER.noArg().send(new TopolibPayloads.RequestState(pos));
        } catch (RuntimeException ignored) {
            // 自动截图/离线界面没有连接时不应崩溃。
        }
    }

    @Override
    public void tick() {
        super.tick();
        TopolibPayloads.State state = TopolibClientHooks.state();
        if (state == null || !pos.equals(state.pos())) {
            return;
        }
        String[] values = valuesOf(state.filter());
        for (int i = 0; i < boxes.length; i++) {
            if (boxes[i] != null && !boxes[i].isFocused() && !boxes[i].getValue().equals(values[i])) {
                boxes[i].setValue(values[i]);
            }
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        int left = width / 2 - 170;
        int top = height / 2 - 105;
        graphics.fill(left - 8, top - 8, left + 348, top + 220, 0xE0101010);
        // 先让 Screen 画背景/控件，再画文字；1.20.4 的 Screen.render 会重新铺背景，
        // 先画文字会被背景层盖暗。
        super.render(graphics, mouseX, mouseY, partialTick);
        TopolibPayloads.State state = TopolibClientHooks.state();
        graphics.drawString(font, state == null ? "Topolib" : state.typeId(),
                left + 8, top + 4, 0xFFFFFFFF, false);
        if (state != null) {
            graphics.drawString(font, "网络: " + state.network(), left + 8, top + 18, 0xFFAAAAAA, false);
            graphics.drawString(font, "缓冲: " + state.buffer() + " / " + state.capacity()
                    + "   连接: " + state.links(), left + 8, top + 30, 0xFFAAAAAA, false);
            graphics.drawString(font, "方向: " + state.stackDirection(),
                    left + 8, top + 178, 0xFFCCCCCC, false);
        }
        graphics.drawString(font, "允许", left + 70, top + 42, 0xFFCCCCCC, false);
        graphics.drawString(font, "禁止", left + 220, top + 42, 0xFFCCCCCC, false);
        for (int row = 0; row < LABELS.length; row++) {
            graphics.drawString(font, LABELS[row], left + 8, top + 54 + row * 24, 0xFFCCCCCC, false);
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        for (EditBox box : boxes) {
            if (box != null && box.isFocused() && box.keyPressed(keyCode, scanCode, modifiers)) {
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        for (EditBox box : boxes) {
            if (box != null && box.isFocused() && box.charTyped(codePoint, modifiers)) {
                return true;
            }
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Stack 按钮走真实的聊天命令通道，不是客户端本地改状态。 */
    private void command(String mode) {
        LOGGER.warn("stackmode_button={}", mode);
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            minecraft.player.connection.sendCommand("topolib stackmode " + mode);
        }
    }

    private void applyFilter() {
        PacketDistributor.SERVER.noArg().send(new TopolibPayloads.SetFilter(pos, new TopolibPayloads.FilterData(
                boxes[0].getValue(), boxes[1].getValue(),
                boxes[2].getValue(), boxes[3].getValue(),
                boxes[4].getValue(), boxes[5].getValue(),
                boxes[6].getValue(), boxes[7].getValue())));
    }

    private static String[] valuesOf(TopolibPayloads.FilterData filter) {
        return new String[]{
                filter.allowTypes(), filter.denyTypes(),
                filter.allowResources(), filter.denyResources(),
                filter.allowDimensions(), filter.denyDimensions(),
                filter.allowOwners(), filter.denyOwners()
        };
    }
}
