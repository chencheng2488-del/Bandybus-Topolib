package com.bandybus.topolib.forge.client;

import com.bandybus.topolib.forge.net.TopolibSimpleNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 1.21.1 节点界面：状态 + 8 个过滤字段 + Stack 方向按钮。
 *
 * <p>状态只显示服务端推来的快照；编辑中的输入框不会被快照覆盖。</p>
 */
public final class TopolibClientHooks1211 {

    private static final String[] LABELS = {
            "允许类型", "允许资源", "允许维度", "允许 Owner",
            "禁止类型", "禁止资源", "禁止维度", "禁止 Owner"
    };

    private TopolibClientHooks1211() {
    }

    public static void open(int x, int y, int z) {
        Minecraft.getInstance().setScreen(new TopolibScreen1211(x, y, z));
    }

    public static final class TopolibScreen1211 extends Screen {

        private final int x;
        private final int y;
        private final int z;
        private final EditBox[] boxes = new EditBox[8];
        private Button apply;
        private Button close;
        private Button stackSrc;
        private Button stackSink;
        private Button stackBoth;
        private int ticks;

        TopolibScreen1211(int x, int y, int z) {
            super(Component.literal("Topolib 1.21.1"));
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        protected void init() {
            int left = width / 2 - 170;
            int top = height / 2 - 110;
            for (int i = 0; i < boxes.length; i++) {
                EditBox box = new EditBox(font, left + 100, top + 56 + i * 14,
                        200, 12, Component.empty());
                box.setMaxLength(1024);
                boxes[i] = addRenderableWidget(box);
            }
            apply = addRenderableWidget(Button.builder(Component.literal("应用"),
                    b -> sendFilter()).bounds(left + 70, top + 174, 70, 20).build());
            close = addRenderableWidget(Button.builder(Component.literal("关闭"),
                    b -> onClose()).bounds(left + 180, top + 174, 70, 20).build());
            stackSrc = addRenderableWidget(Button.builder(Component.literal("Stack: src"),
                    b -> stackmode("source")).bounds(left + 20, top + 196, 90, 20).build());
            stackSink = addRenderableWidget(Button.builder(Component.literal("Stack: sink"),
                    b -> stackmode("sink")).bounds(left + 116, top + 196, 90, 20).build());
            stackBoth = addRenderableWidget(Button.builder(Component.literal("Stack: both"),
                    b -> stackmode("both")).bounds(left + 212, top + 196, 90, 20).build());
            request();
        }

        @Override
        public void tick() {
            super.tick();
            ticks++;
            if (ticks % 20 == 0) {
                request();
            }
            applySnapshot();
        }

        @Override
        public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            super.renderBackground(graphics, mouseX, mouseY, partialTick);
            int left = width / 2 - 170;
            int top = height / 2 - 110;
            graphics.fill(left, top, left + 340, top + 220, 0xC0101010);
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            int left = width / 2 - 170;
            int top = height / 2 - 110;
            super.render(graphics, mouseX, mouseY, partialTick);
            graphics.drawString(font, "Topolib 1.21.1", left + 12, top + 4, 0xFFFFFF);
            TopolibSimpleNetwork.StateSnapshot snapshot = snapshot();
            if (snapshot == null) {
                graphics.drawString(font, "等待服务端状态……", left + 12, top + 20, 0xAAAAAA);
            } else {
                graphics.drawString(font, "类型: " + snapshot.typeId(), left + 12, top + 20, 0xCCCCCC);
                graphics.drawString(font, "网络: " + snapshot.networkId()
                        + "  缓冲: " + snapshot.buffer() + "/" + snapshot.capacity()
                        + "  连接: " + snapshot.links(), left + 12, top + 32, 0xCCCCCC);
                graphics.drawString(font, "方向: " + snapshot.stackDirection(),
                        left + 12, top + 44, 0xCCCCCC);
            }
            for (int i = 0; i < LABELS.length; i++) {
                graphics.drawString(font, LABELS[i], left + 12, top + 58 + i * 14, 0xAAAAAA);
            }
        }

        private void request() {
            TopolibSimpleNetwork.requestState(x, y, z);
        }

        private TopolibSimpleNetwork.StateSnapshot snapshot() {
            return ClientStateCache1211.forPos(x, y, z);
        }

        private void applySnapshot() {
            TopolibSimpleNetwork.StateSnapshot snapshot = snapshot();
            if (snapshot == null) {
                return;
            }
            String[] values = {
                    snapshot.allowTypes(), snapshot.allowResources(),
                    snapshot.allowDimensions(), snapshot.allowOwners(),
                    snapshot.denyTypes(), snapshot.denyResources(),
                    snapshot.denyDimensions(), snapshot.denyOwners()
            };
            for (int i = 0; i < boxes.length; i++) {
                if (boxes[i] != null && !boxes[i].isFocused()) {
                    boxes[i].setValue(values[i] == null ? "" : values[i]);
                }
            }
        }

        private void sendFilter() {
            String[] values = new String[boxes.length];
            for (int i = 0; i < boxes.length; i++) {
                values[i] = boxes[i] == null ? "" : boxes[i].getValue();
            }
            TopolibSimpleNetwork.setFilter(x, y, z, values);
            org.apache.logging.log4j.LogManager.getLogger("TopolibGui1211")
                    .warn("filter_apply allowTypes={} denyTypes={}", values[0], values[4]);
        }

        private void stackmode(String mode) {
            Minecraft minecraft = Minecraft.getInstance();
            org.apache.logging.log4j.LogManager.getLogger("TopolibGui1211")
                    .warn("stackmode_button={}", mode);
            if (minecraft.player != null) {
                minecraft.player.connection.sendCommand("topolib stackmode " + mode);
            }
        }

        public Button stackSourceButton() {
            return stackSrc;
        }

        public Button applyButton() {
            return apply;
        }

        public Button closeButton() {
            return close;
        }

        public EditBox box(int index) {
            return boxes[index];
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
