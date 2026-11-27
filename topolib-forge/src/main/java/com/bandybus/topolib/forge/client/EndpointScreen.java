package com.bandybus.topolib.forge.client;

import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.api.screen.FieldSpec;
import com.bandybus.topolib.api.screen.NodeScreenSpec;
import com.bandybus.topolib.api.screen.ScreenSkin;
import com.bandybus.topolib.forge.TopolibApi;
import com.bandybus.topolib.forge.menu.EndpointMenu;
import com.bandybus.topolib.forge.net.ClientStateCache;
import com.bandybus.topolib.forge.net.TopolibNetwork;
import com.bandybus.topolib.mc.convert.Converters;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * 节点界面：运行状态页 + 设置页。
 *
 * <p>规矩来自两个附属的真实实现：状态由服务端推、客户端不推断；大数字缩写；
 * 方向与开关要一眼看懂。</p>
 *
 * <p><b>设置页用加减按钮而不是输入框</b>：输入框需要处理"玩家正在打字时不能被服务端
 * 快照覆盖"（原实现里的 `setIfIdle`），那是一整类时序 bug。加减按钮天然没有这个问题，
 * 代价是输入慢——先要正确，再谈顺手。</p>
 */
public final class EndpointScreen extends AbstractContainerScreen<EndpointMenu> {

    private static final int WIDTH = 220;
    private static final int HEIGHT = 150;
    private static final int TICK_INTERVAL = 20;
    private static final int TAB_WIDTH = 52;

    private int ticks;
    private int page;

    public EndpointScreen(EndpointMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = WIDTH;
        this.imageHeight = HEIGHT;
        this.titleLabelY = 6;
        this.inventoryLabelY = HEIGHT + 4;
    }

    @Override
    protected void init() {
        super.init();
        request();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        ticks++;
        if (ticks % TICK_INTERVAL == 0) {
            request();
        }
    }

    private void request() {
        TopolibNetwork.channel().sendToServer(new TopolibNetwork.RequestState(nodePos()));
    }

    private NodePos nodePos() {
        return Converters.of(Minecraft.getInstance().level.dimension().location(), menu.pos());
    }

    private TopolibNetwork.StateSnapshot snapshot() {
        return ClientStateCache.snapshot(nodePos());
    }

    /** 节点类型声明的表单；类型没在本端注册时退回空规格。 */
    private NodeScreenSpec spec() {
        TopolibNetwork.StateSnapshot snapshot = snapshot();
        if (snapshot == null) {
            return NodeScreenSpec.EMPTY;
        }
        com.bandybus.topolib.api.NodeType type =
                TopolibApi.nodeTypes().get(TypeId.parse(snapshot.typeId()));
        return type == null ? NodeScreenSpec.EMPTY : type.screenSpec();
    }

    /** 供无人值守截图切换页签用。 */
    public void showSettingsPage() {
        this.page = 1;
    }

    private ScreenSkin skin() {
        return spec().skin();
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        ScreenSkin skin = skin();
        if (skin.background() != null) {
            graphics.blit(Converters.to(skin.background()), leftPos, topPos, 0, 0,
                    imageWidth, imageHeight);
            return;
        }
        int frame = skin.colorFrame();
        int x = leftPos;
        int y = topPos;
        graphics.fill(x, y, x + imageWidth, y + imageHeight, 0xE0101010);
        graphics.fill(x, y, x + imageWidth, y + 1, frame);
        graphics.fill(x, y + imageHeight - 1, x + imageWidth, y + imageHeight, frame);
        graphics.fill(x, y, x + 1, y + imageHeight, frame);
        graphics.fill(x + imageWidth - 1, y, x + imageWidth, y + imageHeight, frame);
        graphics.fill(x + 6, y + 36, x + imageWidth - 6, y + 37, frame);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        renderTabs(graphics);
        if (page == 1) {
            renderSettingsPage(graphics);
        } else {
            renderRunPage(graphics);
        }
    }

    private void renderTabs(GuiGraphics graphics) {
        graphics.drawString(font, Component.translatable("topolib.screen.tab.run"),
                8, 22, page == 0 ? 0xFFFFFFFF : 0xFF808088, false);
        graphics.drawString(font, Component.translatable("topolib.screen.tab.settings"),
                8 + TAB_WIDTH, 22, page == 1 ? 0xFFFFFFFF : 0xFF808088, false);
    }

    private void renderRunPage(GuiGraphics graphics) {
        TopolibNetwork.StateSnapshot snapshot = snapshot();
        int left = 8;
        int line = 44;
        if (snapshot == null) {
            graphics.drawString(font, Component.translatable("topolib.screen.waiting"), left, line,
                    0xFF9A9AA5, false);
            return;
        }
        graphics.drawString(font, Component.literal(snapshot.typeId()), left, line,
                0xFFE6E6E6, false);
        graphics.drawString(font, Component.translatable("topolib.screen.network",
                        snapshot.networkId() < 0 ? "-" : Long.toString(snapshot.networkId())),
                left, line + 14, 0xFFB4B4BE, false);
        graphics.drawString(font, Component.translatable("topolib.screen.buffer",
                        format(snapshot.buffer()), format(snapshot.capacity())),
                left, line + 28, 0xFFB4B4BE, false);
        graphics.drawString(font, Component.translatable("topolib.screen.links",
                Integer.toString(snapshot.links())), left, line + 42, 0xFFB4B4BE, false);

        int barY = line + 58;
        graphics.fill(left, barY, left + 200, barY + 6, skin().colorInset());
        if (snapshot.capacity() > 0) {
            long ratio = snapshot.buffer() * 200L / snapshot.capacity();
            int filled = (int) Math.max(0L, Math.min(200L, ratio));
            graphics.fill(left, barY, left + filled, barY + 6, skin().colorNumber());
        }
    }

    private void renderSettingsPage(GuiGraphics graphics) {
        TopolibNetwork.StateSnapshot snapshot = snapshot();
        NodeScreenSpec spec = spec();
        int left = 8;
        int line = 44;
        if (snapshot == null) {
            graphics.drawString(font, Component.translatable("topolib.screen.waiting"), left, line,
                    0xFF9A9AA5, false);
            return;
        }
        if (spec.isEmpty()) {
            graphics.drawString(font, Component.translatable("topolib.screen.no_settings"),
                    left, line, 0xFF9A9AA5, false);
            return;
        }
        int y = line;
        for (int i = 0; i < spec.fields().size(); i++) {
            FieldSpec field = spec.fields().get(i);
            graphics.drawString(font, Converters.to(field.label()), left, y, 0xFFB4B4BE, false);
            String value = currentValue(snapshot, field.key());
            graphics.drawString(font, Component.literal(value), left + 128, y, 0xFFE6E6E6, false);
            if (!"?".equals(value)) {
                graphics.drawString(font, Component.literal("-"), left + 172, y, 0xFF8AB4FF, false);
                graphics.drawString(font, Component.literal("+"), left + 188, y, 0xFF8AB4FF, false);
            }
            y += 14;
        }
    }

    /** 目前快照只带 enabled 与 rate；其余字段显示 ? 且不可点，避免给出假的可操作性。 */
    private static String currentValue(TopolibNetwork.StateSnapshot snapshot, String key) {
        if ("enabled".equals(key)) {
            return snapshot.enabled() ? "ON" : "OFF";
        }
        if ("rate".equals(key)) {
            // 负数是 NodeSettings 里"未设置"的内部表示，不能直接显示给玩家
            return snapshot.rate() < 0 ? "default" : Integer.toString(snapshot.rate());
        }
        return "?";
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        double localX = mouseX - leftPos;
        double localY = mouseY - topPos;

        if (localY >= 18 && localY <= 32) {
            if (localX >= 6 && localX <= 6 + TAB_WIDTH) {
                page = 0;
                return true;
            }
            if (localX >= 6 + TAB_WIDTH && localX <= 6 + TAB_WIDTH * 2) {
                page = 1;
                return true;
            }
        }

        if (page == 1 && localY >= 40) {
            NodeScreenSpec spec = spec();
            int index = (int) ((localY - 44) / 14);
            if (index >= 0 && index < spec.fields().size()) {
                FieldSpec field = spec.fields().get(index);
                int delta = 0;
                if (localX >= 168 && localX <= 178) {
                    delta = -1;
                } else if (localX >= 184 && localX <= 194) {
                    delta = 1;
                }
                if (delta != 0) {
                    sendChange(field, delta);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void sendChange(FieldSpec field, int delta) {
        TopolibNetwork.StateSnapshot snapshot = snapshot();
        if (snapshot == null) {
            return;
        }
        int value;
        if ("enabled".equals(field.key())) {
            value = snapshot.enabled() ? 0 : 1;
        } else if ("rate".equals(field.key())) {
            int base = snapshot.rate() < 0 ? 0 : snapshot.rate();
            value = Math.max(field.min(), Math.min(field.max(), base + delta));
        } else {
            return;
        }
        TopolibNetwork.channel().sendToServer(new TopolibNetwork.SettingsUpdate(
                nodePos(), field.key(), value));
    }

    private static String format(long value) {
        if (value < 1000L) {
            return Long.toString(value);
        }
        if (value < 1_000_000L) {
            return String.format(java.util.Locale.ROOT, "%.1fk", value / 1000.0D);
        }
        return String.format(java.util.Locale.ROOT, "%.1fM", value / 1_000_000.0D);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }
}
