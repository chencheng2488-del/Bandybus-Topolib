package com.bandybus.topolib.api.screen;

import com.bandybus.topolib.api.TypeId;

/**
 * 界面皮肤：贴图位置与配色。
 *
 * <p><b>为什么由附属提供</b>：贴图是模组的脸，库不该决定；而且各模组的许可证不同，
 * 库不能把别人的贴图打包进去。库只负责"画在哪、怎么响应点击"，"长什么样"由这里决定。</p>
 *
 * <p>核心层不含 Minecraft 类型，所以贴图路径用 {@link TypeId} 表示
 * （命名空间 = 模组 id，路径 = 贴图路径），由适配层转成 {@code ResourceLocation}。</p>
 *
 * <p>{@link #DEFAULT} 不指定贴图，用纯色面板绘制——这样没配皮肤的附属也能正常显示。</p>
 */
public final class ScreenSkin {

    /** 不指定贴图与控件图集的默认皮肤。 */
    public static final ScreenSkin DEFAULT = builder().build();

    private final TypeId background;
    private final int colorText;
    private final int colorSubtle;
    private final int colorNumber;
    private final int colorFrame;
    private final int colorInset;
    private final SpriteRect checkbox;
    private final SpriteRect button;

    private ScreenSkin(Builder builder) {
        this.background = builder.background;
        this.colorText = builder.colorText;
        this.colorSubtle = builder.colorSubtle;
        this.colorNumber = builder.colorNumber;
        this.colorFrame = builder.colorFrame;
        this.colorInset = builder.colorInset;
        this.checkbox = builder.checkbox;
        this.button = builder.button;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** 背景贴图；{@code null} 表示用纯色面板。 */
    public TypeId background() {
        return background;
    }

    public int colorText() {
        return colorText;
    }

    public int colorSubtle() {
        return colorSubtle;
    }

    public int colorNumber() {
        return colorNumber;
    }

    public int colorFrame() {
        return colorFrame;
    }

    public int colorInset() {
        return colorInset;
    }

    /** 复选框图集；{@code null} 时用纯色绘制。 */
    public SpriteRect checkbox() {
        return checkbox;
    }

    /** 按钮图集；{@code null} 时用纯色绘制。 */
    public SpriteRect button() {
        return button;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ScreenSkin)) {
            return false;
        }
        ScreenSkin that = (ScreenSkin) other;
        return colorText == that.colorText
                && colorSubtle == that.colorSubtle
                && colorNumber == that.colorNumber
                && colorFrame == that.colorFrame
                && colorInset == that.colorInset
                && java.util.Objects.equals(background, that.background)
                && java.util.Objects.equals(checkbox, that.checkbox)
                && java.util.Objects.equals(button, that.button);
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hash(background, colorText, colorSubtle, colorNumber,
                colorFrame, colorInset, checkbox, button);
    }

    @Override
    public String toString() {
        return "ScreenSkin{" + (background == null ? "flat" : background.toString()) + "}";
    }

    /** 构造器；颜色默认值是一套中性深色面板，和默认纯色绘制一致。 */
    public static final class Builder {

        private TypeId background;
        private int colorText = 0xFFE6E6E6;
        private int colorSubtle = 0xFFB4B4BE;
        private int colorNumber = 0xFF4FA3FF;
        private int colorFrame = 0xFF3F3F46;
        private int colorInset = 0xFF26262E;
        private SpriteRect checkbox;
        private SpriteRect button;

        private Builder() {
        }

        /** 设置背景贴图；传 {@code null} 回到纯色面板。 */
        public Builder background(TypeId texture) {
            this.background = texture;
            return this;
        }

        public Builder colors(int text, int subtle, int number, int frame, int inset) {
            this.colorText = text;
            this.colorSubtle = subtle;
            this.colorNumber = number;
            this.colorFrame = frame;
            this.colorInset = inset;
            return this;
        }

        public Builder checkbox(SpriteRect rect) {
            this.checkbox = rect;
            return this;
        }

        public Builder button(SpriteRect rect) {
            this.button = rect;
            return this;
        }

        public ScreenSkin build() {
            return new ScreenSkin(this);
        }
    }
}
