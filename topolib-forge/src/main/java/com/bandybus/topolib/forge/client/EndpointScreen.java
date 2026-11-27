package com.bandybus.topolib.forge.client;

import com.bandybus.topolib.forge.menu.EndpointMenu;
import com.bandybus.topolib.forge.net.ClientStateCache;
import com.bandybus.topolib.forge.net.TopolibNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * 节点界面（第一版：只读运行页）。
 *
 * <p>按两个附属的真实实现定的规矩：</p>
 * <ol>
 *   <li><b>状态由服务端推</b>：打开时与每 20 tick 各请求一次，本地不推断；</li>
 *   <li><b>只读</b>：这一版不提供输入框，因此不存在"打字打一半被刷新覆盖"的问题；</li>
 *   <li>大数字做缩写，长文本裁剪。</li>
 * </ol>
 */
public final class EndpointScreen extends AbstractContainerScreen<EndpointMenu> {

    private static final int WIDTH = 220;
    private static final int HEIGHT = 140;
    private static final int TICK_INTERVAL = 20;

    private int ticks;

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

    /** 客户端侧的坐标换算：这里只有客户端世界，不能走 ServerLevel 那条重载。 */
    private com.bandybus.topolib.api.NodePos nodePos() {
        return com.bandybus.topolib.mc.convert.Converters.of(
                net.minecraft.client.Minecraft.getInstance().level.dimension().location(),
                menu.pos());
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        graphics.fill(x, y, x + imageWidth, y + imageHeight, 0xE0101010);
        graphics.fill(x, y, x + imageWidth, y + 1, 0xFF3F3F46);
        graphics.fill(x, y + imageHeight - 1, x + imageWidth, y + imageHeight, 0xFF3F3F46);
        graphics.fill(x, y, x + 1, y + imageHeight, 0xFF3F3F46);
        graphics.fill(x + imageWidth - 1, y, x + imageWidth, y + imageHeight, 0xFF3F3F46);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        var snapshot = ClientStateCache.snapshot(nodePos());

        int left = 8;
        int line = 22;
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
        graphics.fill(left, barY, left + 200, barY + 6, 0xFF26262E);
        if (snapshot.capacity() > 0) {
            long ratio = snapshot.buffer() * 200L / snapshot.capacity();
            int filled = (int) Math.max(0L, Math.min(200L, ratio));
            graphics.fill(left, barY, left + filled, barY + 6, 0xFF4FA3FF);
        }
    }

    /** 1.2k / 3.4M 这类缩写，和两个附属里的 formatMana 一致。 */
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
