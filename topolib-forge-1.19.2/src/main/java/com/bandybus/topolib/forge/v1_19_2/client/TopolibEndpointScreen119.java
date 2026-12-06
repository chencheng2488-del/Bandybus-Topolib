package com.bandybus.topolib.forge.v1_19_2.client;

import com.bandybus.topolib.forge.v1_19_2.net.TopolibNetwork119;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** Forge 1.19.2 节点过滤界面。 */
public final class TopolibEndpointScreen119 extends Screen {

    private static final org.apache.logging.log4j.Logger LOGGER =
            org.apache.logging.log4j.LogManager.getLogger("TopolibGuiForge1192");

    private final BlockPos pos;
    private final EditBox[] boxes = new EditBox[8];
    private int ticks;

    public TopolibEndpointScreen119(BlockPos pos) {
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
                    top + 50 + (i / 2) * 24, 120, 16, Component.empty());
            box.setMaxLength(2048);
            boxes[i] = box;
            addRenderableWidget(box);
        }
        addRenderableWidget(new Button(left + 220, top + 170, 100, 20,
                Component.literal("应用过滤"), button -> apply()));
        addRenderableWidget(new Button(left + 8, top + 196, 80, 20,
                Component.literal("Stack: src"), button -> command("source")));
        addRenderableWidget(new Button(left + 96, top + 196, 80, 20,
                Component.literal("Stack: sink"), button -> command("sink")));
        addRenderableWidget(new Button(left + 184, top + 196, 80, 20,
                Component.literal("Stack: both"), button -> command("both")));
        addRenderableWidget(new Button(left + 100, top + 170, 100, 20,
                Component.literal("关闭"), button -> onClose()));
        request();
    }

    @Override
    public void tick() {
        super.tick();
        ticks++;
        if (ticks % 20 == 0) {
            request();
        }
        TopolibNetwork119.State state = TopolibClientState.state();
        if (state == null || !pos.equals(state.pos())) {
            return;
        }
        String[] values = valuesOf(state.filter());
        for (int i = 0; i < boxes.length; i++) {
            if (boxes[i] != null && !boxes[i].isFocused()
                    && !boxes[i].getValue().equals(values[i])) {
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
        TopolibNetwork119.State state = TopolibClientState.state();
        font.draw(pose, state == null ? "Topolib" : state.typeId(), left + 8, top + 4, 0xFFFFFFFF);
        if (state != null) {
            font.draw(pose, "网络: " + state.network(), left + 8, top + 18, 0xFFAAAAAA);
            font.draw(pose, "缓冲: " + state.buffer() + " / " + state.capacity()
                    + "   连接: " + state.links(), left + 8, top + 30, 0xFFAAAAAA);
            font.draw(pose, "方向: " + state.stackDirection(), left + 8, top + 178, 0xFFCCCCCC);
        }
        font.draw(pose, "允许", left + 70, top + 42, 0xFFCCCCCC);
        font.draw(pose, "禁止", left + 220, top + 42, 0xFFCCCCCC);
        String[] labels = {"类型", "资源", "维度", "Owner"};
        for (int row = 0; row < labels.length; row++) {
            font.draw(pose, labels[row], left + 8, top + 54 + row * 24, 0xFFCCCCCC);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Stack 按钮走真实的聊天命令通道；1.19.2 需要手动写 ServerboundChatCommandPacket。 */
    private void command(String mode) {
        LOGGER.warn("stackmode_button={}", mode);
        net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        net.minecraft.network.FriendlyByteBuf buf =
                new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        buf.writeUtf("topolib stackmode " + mode);
        buf.writeInstant(java.time.Instant.now());
        buf.writeLong(0L);
        new net.minecraft.commands.arguments.ArgumentSignatures(java.util.Collections.emptyList())
                .write(buf);
        buf.writeBoolean(false);
        new net.minecraft.network.chat.LastSeenMessages.Update(
                new net.minecraft.network.chat.LastSeenMessages(java.util.Collections.emptyList()),
                java.util.Optional.empty()).write(buf);
        minecraft.player.connection.send(
                new net.minecraft.network.protocol.game.ServerboundChatCommandPacket(buf));
    }

    private void request() {
        TopolibNetwork119.channel().sendToServer(new TopolibNetwork119.Request(pos));
    }

    private void apply() {
        TopolibNetwork119.channel().sendToServer(new TopolibNetwork119.Filter(pos,
                new TopolibNetwork119.FilterData(
                        boxes[0].getValue(), boxes[1].getValue(),
                        boxes[2].getValue(), boxes[3].getValue(),
                        boxes[4].getValue(), boxes[5].getValue(),
                        boxes[6].getValue(), boxes[7].getValue())));
    }

    private static String[] valuesOf(TopolibNetwork119.FilterData filter) {
        return new String[]{filter.allowTypes(), filter.denyTypes(),
                filter.allowResources(), filter.denyResources(),
                filter.allowDimensions(), filter.denyDimensions(),
                filter.allowOwners(), filter.denyOwners()};
    }
}
