package com.bandybus.topolib.api.screen;

/**
 * 贴图上的一个矩形区域。
 *
 * <p>控件长什么样由附属的贴图决定，库只知道"从哪个格子取"。
 * 多个状态（例如复选框的开/关）用 {@link #frames} 声明，按帧步进在竖直方向排列——
 * 这与常见 GUI 贴图的排法一致。</p>
 */
public final class SpriteRect {

    private final int u;
    private final int v;
    private final int width;
    private final int height;
    private final int frameStep;

    private SpriteRect(int u, int v, int width, int height, int frameStep) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("尺寸必须为正：" + width + "x" + height);
        }
        if (u < 0 || v < 0) {
            throw new IllegalArgumentException("贴图坐标不能为负：" + u + "," + v);
        }
        if (frameStep < 0) {
            throw new IllegalArgumentException("frameStep 不能为负：" + frameStep);
        }
        this.u = u;
        this.v = v;
        this.width = width;
        this.height = height;
        this.frameStep = frameStep;
    }

    /** 单帧区域。 */
    public static SpriteRect single(int u, int v, int width, int height) {
        return new SpriteRect(u, v, width, height, 0);
    }

    /**
     * 多帧区域，按竖直方向排列：第 {@code index} 帧位于 {@code (u, v + index * frameStep)}。
     *
     * @param frameStep 相邻帧在 v 方向的间距
     */
    public static SpriteRect frames(int u, int v, int width, int height, int frameStep) {
        if (frameStep <= 0) {
            throw new IllegalArgumentException("多帧时 frameStep 必须为正：" + frameStep);
        }
        return new SpriteRect(u, v, width, height, frameStep);
    }

    public int u() {
        return u;
    }

    public int v() {
        return v;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public int frameStep() {
        return frameStep;
    }

    /** 第 {@code index} 帧的贴图 v 坐标；越界时回落到第 0 帧，避免画出空白。 */
    public int frameV(int index) {
        if (frameStep == 0 || index <= 0) {
            return v;
        }
        return v + index * frameStep;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof SpriteRect)) {
            return false;
        }
        SpriteRect that = (SpriteRect) other;
        return u == that.u && v == that.v && width == that.width
                && height == that.height && frameStep == that.frameStep;
    }

    @Override
    public int hashCode() {
        int result = u;
        result = 31 * result + v;
        result = 31 * result + width;
        result = 31 * result + height;
        result = 31 * result + frameStep;
        return result;
    }

    @Override
    public String toString() {
        return "SpriteRect{" + u + "," + v + " " + width + "x" + height
                + (frameStep > 0 ? " step " + frameStep : "") + "}";
    }
}
