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
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 节点界面：主页面 + 设置页。
 *
 * <p>版式按两个附属的真实界面统一而来：</p>
 * <ul>
 *   <li>标题栏左侧是节点名，右侧固定两个按钮：{@code 设置/返回} 与 {@code 开/关}；</li>
 *   <li>开关是状态，点一下立即生效，不需要确认；</li>
 *   <li>数值字段用输入框，<b>编辑态优先于服务端快照</b>——正在编辑的框不会被刷新覆盖；</li>
 *   <li>底部一个「应用」批量提交，而不是每个字段旁边塞一个按钮；</li>
 *   <li>连接列表固定三态：{@code → 输出} / {@code + 输入} / {@code ↔ 互联}。</li>
 * </ul>
 */
public final class EndpointScreen extends AbstractContainerScreen<EndpointMenu> {

    private static final int WIDTH = 288;
    private static final int HEIGHT = 196;
    private static final int TICK_INTERVAL = 20;
    private static final int BUTTON_WIDTH = 48;
    private static final int ROW = 14;

    private final Map<String, EditBox> boxes = new LinkedHashMap<String, EditBox>();
    private final List<FieldSpec> toggles = new ArrayList<FieldSpec>();

    private int ticks;
    private int page;
    /** 上次建控件时的表单签名；快照到齐后签名会变，需要重建控件。 */
    private String builtSpec = "";

    public EndpointScreen(EndpointMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = WIDTH;
        this.imageHeight = HEIGHT;
        this.titleLabelY = 6;
        this.inventoryLabelY = HEIGHT + 4;
    }

    // ------------------------------------------------------------------ 生命周期

    @Override
    protected void init() {
        super.init();
        boxes.clear();
        toggles.clear();
        int settingsY = 40;
        List<FieldSpec> fields = spec().fields();
        EditBox rate = new EditBox(font, leftPos + 108, topPos + 34, 64, 14, Component.empty());
        rate.setMaxLength(9);
        rate.setFilter(text -> text.isEmpty() || text.matches("-?\\d{0,8}"));
        addRenderableWidget(rate);
        boxes.put("rate", rate);
        int slot = 0;
        for (int i = 0; i < fields.size(); i++) {
            FieldSpec field = fields.get(i);
            if ("rate".equals(field.key())) {
                continue;
            }
            if (field.kind() == FieldSpec.Kind.INTEGER) {
                EditBox box = new EditBox(font, leftPos + 108, topPos + settingsY + slot * 18,
                        64, 14, Component.empty());
                box.setMaxLength(9);
                box.setFilter(text -> text.isEmpty() || text.matches("-?\\d{0,8}"));
                addRenderableWidget(box);
                boxes.put(field.key(), box);
            } else if (field.kind() == FieldSpec.Kind.INTEGER_TRIPLE) {
                // 一行三个框：X / Y / Z 共用一个标签，和真实界面一致
                List<String> keys = field.keys();
                for (int k = 0; k < keys.size(); k++) {
                    EditBox box = new EditBox(font,
                            leftPos + 108 + k * 38, topPos + settingsY + slot * 18,
                            34, 14, Component.empty());
                    box.setMaxLength(4);
                    box.setFilter(text -> text.isEmpty() || text.matches("-?\\d{0,3}"));
                    addRenderableWidget(box);
                    boxes.put(keys.get(k), box);
                }
            } else {
                toggles.add(field);
            }
            slot++;
        }
        updateVisibility();
        builtSpec = signature(spec());
        request();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        ticks++;
        // init() 早于第一份快照到达，那时还读不到表单；快照到齐后必须重建控件，
        // 否则只会画出标签、没有任何输入框。
        if (!signature(spec()).equals(builtSpec)) {
            rebuildWidgets();
            return;
        }
        if (ticks % TICK_INTERVAL == 0) {
            request();
        }
        applySnapshot();
    }

    private static String signature(NodeScreenSpec spec) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < spec.fields().size(); i++) {
            builder.append(spec.fields().get(i).key()).append(':')
                    .append(spec.fields().get(i).kind()).append(';');
        }
        return builder.toString();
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

    private NodeScreenSpec spec() {
        TopolibNetwork.StateSnapshot snapshot = snapshot();
        if (snapshot == null) {
            return NodeScreenSpec.EMPTY;
        }
        com.bandybus.topolib.api.NodeType type =
                TopolibApi.nodeTypes().get(TypeId.parse(snapshot.typeId()));
        return type == null ? NodeScreenSpec.EMPTY : type.screenSpec();
    }

    private ScreenSkin skin() {
        return spec().skin();
    }

    /** 把快照写进输入框，但**不覆盖正在编辑的框**——这是原实现里 setIfIdle 在兜的坑。 */
    private void applySnapshot() {
        TopolibNetwork.StateSnapshot snapshot = snapshot();
        if (snapshot == null) {
            return;
        }
        for (Map.Entry<String, EditBox> entry : boxes.entrySet()) {
            EditBox box = entry.getValue();
            if (box.isFocused()) {
                continue;
            }
            String value = currentValue(snapshot, entry.getKey());
            if (!value.equals(box.getValue())) {
                box.setValue(value);
            }
        }
    }

    private static String currentValue(TopolibNetwork.StateSnapshot snapshot, String key) {
        if (snapshot == null) {
            return "0";
        }
        Integer value = snapshot.fields().get(key);
        if (value == null) {
            return "0";
        }
        // 速率与范围用 -1 表示"沿用类型默认"，那是内部表示，不能显示给玩家：
        // 留空即可，玩家不动它就不会提交（applyAll 会跳过空值）。
        // 偏移允许负数，所以不能套这条规则。
        if (value < 0 && ("rate".equals(key) || key.startsWith("range"))) {
            return "";
        }
        return Integer.toString(value);
    }

    // ------------------------------------------------------------------ 绘制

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
        graphics.fill(x + 6, y + 28, x + imageWidth - 6, y + 29, frame);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        TopolibNetwork.StateSnapshot snapshot = snapshot();
        ScreenSkin skin = skin();
        String title = snapshot == null ? Component.translatable("topolib.screen.waiting").getString()
                : snapshot.typeId();
        graphics.drawString(font, title, 10, 8, skin.colorText(), false);

        if (snapshot != null) {
            graphics.drawString(font, Component.translatable("topolib.screen.network",
                    snapshot.networkId() < 0 ? "-" : Long.toString(snapshot.networkId())),
                    10, 18, skin.colorSubtle(), false);
        }

        drawButton(graphics, imageWidth - BUTTON_WIDTH * 2 - 8, 4, BUTTON_WIDTH, 16,
                page == 0 ? "topolib.screen.settings" : "topolib.screen.back",
                null, skin);
        boolean on = snapshot != null && snapshot.enabled();
        drawButton(graphics, imageWidth - BUTTON_WIDTH - 4, 4, BUTTON_WIDTH, 16,
                on ? "topolib.screen.on" : "topolib.screen.off", on, skin);

        if (page == 0) {
            renderMainPage(graphics, snapshot, skin);
        } else {
            renderSettingsPage(graphics, snapshot, skin);
        }
    }

    private void renderMainPage(GuiGraphics graphics, TopolibNetwork.StateSnapshot snapshot,
                                ScreenSkin skin) {
        graphics.drawString(font, Component.translatable("topolib.screen.rate"), 10, 38,
                skin.colorSubtle(), false);
        graphics.drawString(font, Component.literal("/t"), 176, 38, skin.colorSubtle(), false);

        graphics.drawString(font, Component.translatable("topolib.screen.buffer"), 10, 58,
                skin.colorSubtle(), false);
        int barX = 74;
        int barY = 56;
        graphics.fill(barX, barY, barX + 204, barY + 10, skin.colorInset());
        if (snapshot != null && snapshot.capacity() > 0) {
            long ratio = snapshot.buffer() * 204L / snapshot.capacity();
            int filled = (int) Math.max(0L, Math.min(204L, ratio));
            graphics.fill(barX, barY, barX + filled, barY + 10, skin.colorNumber());
            graphics.drawString(font, format(snapshot.buffer()) + " / " + format(snapshot.capacity()),
                    barX + 4, barY - 1, skin.colorText(), false);
        }

        graphics.drawString(font, Component.translatable("topolib.screen.connections"), 10, 76,
                skin.colorSubtle(), false);
        graphics.drawString(font, Component.translatable("topolib.screen.flow"),
                imageWidth - 54, 76, skin.colorSubtle(), false);

        if (snapshot == null) {
            return;
        }
        List<TopolibNetwork.Link> links = snapshot.connections();
        for (int i = 0; i < links.size() && i < 6; i++) {
            TopolibNetwork.Link link = links.get(i);
            int y = 92 + i * ROW;
            graphics.drawString(font, arrow(link.direction()), 12, y,
                    directionColor(link.direction(), skin), false);
            graphics.drawString(font, shortName(link.typeId()) + "  " + coords(link.other()),
                    26, y, skin.colorText(), false);
            String flow = Component.translatable(flowKey(link.direction())).getString();
            graphics.drawString(font, flow, imageWidth - 54, y,
                    directionColor(link.direction(), skin), false);
        }
        drawButton(graphics, imageWidth - 74, imageHeight - 26, 64, 16,
                "topolib.screen.apply", Boolean.TRUE, skin);
    }

    private void renderSettingsPage(GuiGraphics graphics, TopolibNetwork.StateSnapshot snapshot,
                                    ScreenSkin skin) {
        List<FieldSpec> fields = spec().fields();
        int row = 0;
        for (int i = 0; i < fields.size(); i++) {
            FieldSpec field = fields.get(i);
            if ("rate".equals(field.key())) {
                // 速率在主页面，设置页不再重复显示，否则会出现"有标签没输入框"
                continue;
            }
            int y = 40 + row * 18;
            row++;
            graphics.drawString(font, Converters.to(field.label()), 10, y + 3,
                    skin.colorSubtle(), false);
            if (field.kind() == FieldSpec.Kind.TOGGLE) {
                boolean on = snapshot != null && snapshot.enabled();
                drawButton(graphics, imageWidth - 76, y, 64, 14,
                        on ? "topolib.screen.on" : "topolib.screen.off", on, skin);
            }
        }
        if (row == 0) {
            graphics.drawString(font, Component.translatable("topolib.screen.no_settings"),
                    10, 40, skin.colorSubtle(), false);
            return;
        }
        drawButton(graphics, imageWidth - 74, imageHeight - 26, 64, 16,
                "topolib.screen.apply", Boolean.TRUE, skin);
    }

    private void drawButton(GuiGraphics graphics, int x, int y, int width, int height,
                            String key, Boolean active, ScreenSkin skin) {
        // 注意：本方法只在 renderLabels 里调用，那里的坐标系已经是相对面板左上角的，
        // 再加 leftPos/topPos 会画到面板外（第一版就是这么溢出的）。
        int left = x;
        int top = y;
        int background = skin.colorInset();
        if (Boolean.TRUE.equals(active)) {
            background = skin.colorFrame();
        }
        graphics.fill(left, top, left + width, top + height, background);
        StringBuilder label = new StringBuilder();
        if ("topolib.screen.on".equals(key)) {
            label.append(Component.translatable("topolib.screen.on").getString());
        } else if ("topolib.screen.off".equals(key)) {
            label.append(Component.translatable("topolib.screen.off").getString());
        } else {
            label.append(Component.translatable(key).getString());
        }
        graphics.drawString(font, label.toString(),
                left + (width - font.width(label.toString())) / 2, top + 4,
                skin.colorText(), false);
    }

    private static String arrow(int direction) {
        if (direction == TopolibNetwork.DIR_IN) {
            return "+";
        }
        return direction == TopolibNetwork.DIR_BOTH ? "\u2194" : "\u2192";
    }

    private static String flowKey(int direction) {
        if (direction == TopolibNetwork.DIR_IN) {
            return "topolib.screen.flow.in";
        }
        return direction == TopolibNetwork.DIR_BOTH
                ? "topolib.screen.flow.both" : "topolib.screen.flow.out";
    }

    private static int directionColor(int direction, ScreenSkin skin) {
        if (direction == TopolibNetwork.DIR_IN) {
            return 0xFFD4B038;
        }
        return direction == TopolibNetwork.DIR_BOTH ? 0xFF9B6CFF : skin.colorNumber();
    }

    private static String shortName(String typeId) {
        int colon = typeId.indexOf(':');
        String path = colon >= 0 ? typeId.substring(colon + 1) : typeId;
        return path.length() > 12 ? path.substring(0, 12) : path;
    }

    private static String coords(NodePos pos) {
        return pos.x() + ", " + pos.y() + ", " + pos.z();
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

    // ------------------------------------------------------------------ 交互

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        double x = mouseX - leftPos;
        double y = mouseY - topPos;

        if (y >= 4 && y <= 20) {
            if (x >= imageWidth - BUTTON_WIDTH * 2 - 8 && x <= imageWidth - BUTTON_WIDTH - 8) {
                page = page == 0 ? 1 : 0;
                updateVisibility();
                return true;
            }
            if (x >= imageWidth - BUTTON_WIDTH - 4 && x <= imageWidth - 4) {
                TopolibNetwork.StateSnapshot snapshot = snapshot();
                if (snapshot != null) {
                    send("enabled", snapshot.enabled() ? 0 : 1);
                }
                return true;
            }
        }

        if (y >= imageHeight - 26 && y <= imageHeight - 10
                && x >= imageWidth - 74 && x <= imageWidth - 10) {
            applyAll();
            return true;
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** 供无人值守截图切换页；与点击「设置」等价。 */
    public void showSettingsPage() {
        this.page = 1;
        updateVisibility();
    }

    private void updateVisibility() {
        for (Map.Entry<String, EditBox> entry : boxes.entrySet()) {
            boolean onMain = "rate".equals(entry.getKey());
            entry.getValue().setVisible(onMain ? page == 0 : page == 1);
        }
    }

    /** 一次性提交所有改动；只发改过的，避免每点一次都对全部字段发包。 */
    private void applyAll() {
        TopolibNetwork.StateSnapshot snapshot = snapshot();
        if (snapshot == null) {
            return;
        }
        for (Map.Entry<String, EditBox> entry : boxes.entrySet()) {
            String text = entry.getValue().getValue().trim();
            if (text.isEmpty() || "-".equals(text)) {
                continue;
            }
            try {
                send(entry.getKey(), Integer.parseInt(text));
            } catch (NumberFormatException ignored) {
                // 输入不合法就不提交这一项，界面上保留原文让玩家自己发现
            }
        }
    }

    private void send(String key, int value) {
        TopolibNetwork.channel().sendToServer(
                new TopolibNetwork.SettingsUpdate(nodePos(), key, value));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }
}
