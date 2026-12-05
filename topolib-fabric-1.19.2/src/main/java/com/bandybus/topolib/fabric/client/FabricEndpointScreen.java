package com.bandybus.topolib.fabric.client;

import com.bandybus.topolib.fabric.net.FabricNetwork;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** 1.19.2 最小节点过滤界面。 */
public final class FabricEndpointScreen extends Screen {

    private final BlockPos pos;
    private final EditBox[] boxes = new EditBox[8];

    public FabricEndpointScreen(BlockPos pos) {
        super(Component.literal("Topolib"));
        this.pos = pos;
    }

    @Override
    protected void init() {
        super.init();
        int left = width / 2 - 170;
        int top = height / 2 - 105;
        for (int i = 0; i < boxes.length; i++) {
            EditBox box = new EditBox(font, left + 70 + (i % 2) * 150,
                    top + 50 + (i / 2) * 24, 120, 16, Component.literal(""));
            box.setMaxLength(2048);
            boxes[i] = box;
            addRenderableWidget(box);
        }
        addRenderableWidget(new Button(left + 220, top + 170, 100, 20,
                Component.literal("应用过滤"), button -> apply()));
        addRenderableWidget(new Button(left + 8, top + 196, 80, 20,
                net.minecraft.network.chat.Component.literal("Stack: src"), button -> command("source")));
        addRenderableWidget(new Button(left + 92, top + 196, 80, 20,
                net.minecraft.network.chat.Component.literal("Stack: sink"), button -> command("sink")));
        addRenderableWidget(new Button(left + 176, top + 196, 80, 20,
                net.minecraft.network.chat.Component.literal("Stack: both"), button -> command("both")));
        addRenderableWidget(new Button(left + 100, top + 170, 100, 20,
                Component.literal("关闭"), button -> onClose()));
        FabricClientHooks.request(pos);
    }

    @Override
    public void tick() {
        super.tick();
        FabricNetwork.State state = FabricClientHooks.state();
        if (state == null || !pos.equals(state.pos())) {
            return;
        }
        String[] values = valuesOf(state.filter());
        for (int i = 0; i < boxes.length; i++) {
            if (boxes[i] != null && !boxes[i].isFocused() && !boxes[i].getValue().equals(values[i])) {
                boxes[i].setValue(values[i]);
                boxes[i].setCursorPosition(0);
            }
        }
    }

    @Override
    public void render(PoseStack pose, int mouseX, int mouseY, float partialTick) {
        renderBackground(pose);
        int left = width / 2 - 170;
        int top = height / 2 - 105;
        fill(pose, left - 8, top - 8, left + 348, top + 220, 0xE0101010);
        super.render(pose, mouseX, mouseY, partialTick);
        FabricNetwork.State state = FabricClientHooks.state();
        font.draw(pose, state == null ? "Topolib" : state.typeId(), left + 8, top + 4, 0xFFFFFFFF);
        if (state != null) {
            font.draw(pose, "网络: " + state.network(), left + 8, top + 18, 0xFFAAAAAA);
            font.draw(pose, "缓冲: " + state.buffer() + " / " + state.capacity()
                    + "   连接: " + state.links(), left + 8, top + 30, 0xFFAAAAAA);
        }
        font.draw(pose, "允许", left + 70, top + 42, 0xFFCCCCCC);
        font.draw(pose, "禁止", left + 220, top + 42, 0xFFCCCCCC);
        String[] labels = {"类型", "资源", "维度", "Owner"};
        for (int row = 0; row < labels.length; row++) {
            font.draw(pose, labels[row], left + 8, top + 54 + row * 24, 0xFFCCCCCC);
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

    private void apply() {
        FabricClientHooks.sendFilter(pos, new FabricNetwork.FilterData(
                boxes[0].getValue(), boxes[1].getValue(),
                boxes[2].getValue(), boxes[3].getValue(),
                boxes[4].getValue(), boxes[5].getValue(),
                boxes[6].getValue(), boxes[7].getValue()));
    }

    private static String[] valuesOf(FabricNetwork.FilterData filter) {
        return new String[]{filter.allowTypes(), filter.denyTypes(),
                filter.allowResources(), filter.denyResources(),
                filter.allowDimensions(), filter.denyDimensions(),
                filter.allowOwners(), filter.denyOwners()};
    }
    private void command(String mode) {
        if (net.minecraft.client.Minecraft.getInstance().player != null) {
            net.minecraft.network.FriendlyByteBuf buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            buf.writeUtf("topolib stackmode " + mode);
            buf.writeInstant(java.time.Instant.now());
            buf.writeLong(0L);
            new net.minecraft.commands.arguments.ArgumentSignatures(java.util.Collections.emptyList()).write(buf);
            buf.writeBoolean(false);
            new net.minecraft.network.chat.LastSeenMessages.Update(new net.minecraft.network.chat.LastSeenMessages(java.util.Collections.emptyList()), java.util.Optional.empty()).write(buf);
            net.minecraft.client.Minecraft.getInstance().player.connection.send(new net.minecraft.network.protocol.game.ServerboundChatCommandPacket(buf));
        }
    }
}