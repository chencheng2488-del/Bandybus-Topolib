package com.bandybus.topolib.api;

/**
 * 单个节点的可配置参数。
 *
 * <p><b>未设置（{@link #UNSET}）与 0 是两件事</b>：{@code UNSET} 表示"用节点类型的默认值"，
 * {@code 0} 表示"确实是 0"。现有实现用 -1 表示未设置，这里沿用同一个约定，
 * 避免把"没配"和"配成 0"混为一谈。</p>
 *
 * <p>不可变；修改方法以 {@code with*} 形式返回新实例。</p>
 */
public final class NodeSettings {

    /** 未设置，表示沿用节点类型的默认值。 */
    public static final int UNSET = -1;

    /** 未显式配置时，节点本地缓冲的默认容量。 */
    public static final int DEFAULT_BUFFER_CAPACITY = 10_000;

    public static final NodeSettings DEFAULT = new NodeSettings(
            UNSET, UNSET, UNSET, UNSET, 0, 0, 0, false, true, UNSET);

    private static final String KEY_RATE = "rate";
    private static final String KEY_RANGE_X = "rangeX";
    private static final String KEY_RANGE_Y = "rangeY";
    private static final String KEY_RANGE_Z = "rangeZ";
    private static final String KEY_OFFSET_X = "offsetX";
    private static final String KEY_OFFSET_Y = "offsetY";
    private static final String KEY_OFFSET_Z = "offsetZ";
    private static final String KEY_SHOW_RANGE = "showRange";
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_BUFFER_CAPACITY = "bufferCapacity";

    private final int rate;
    private final int rangeX;
    private final int rangeY;
    private final int rangeZ;
    private final int offsetX;
    private final int offsetY;
    private final int offsetZ;
    private final boolean showRange;
    private final boolean enabled;
    private final int bufferCapacity;

    public NodeSettings(int rate,
                        int rangeX, int rangeY, int rangeZ,
                        int offsetX, int offsetY, int offsetZ,
                        boolean showRange, boolean enabled) {
        this(rate, rangeX, rangeY, rangeZ, offsetX, offsetY, offsetZ, showRange, enabled, UNSET);
    }

    /**
     * @param bufferCapacity 节点本地缓冲容量；{@link #UNSET} 用默认值，
     *                       {@code 0} 表示不缓冲，正数表示具体容量
     */
    public NodeSettings(int rate,
                        int rangeX, int rangeY, int rangeZ,
                        int offsetX, int offsetY, int offsetZ,
                        boolean showRange, boolean enabled, int bufferCapacity) {
        this.rate = checkUnsetOrNonNegative(rate, "rate");
        this.rangeX = checkUnsetOrNonNegative(rangeX, "rangeX");
        this.rangeY = checkUnsetOrNonNegative(rangeY, "rangeY");
        this.rangeZ = checkUnsetOrNonNegative(rangeZ, "rangeZ");
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        this.offsetZ = offsetZ;
        this.showRange = showRange;
        this.enabled = enabled;
        this.bufferCapacity = checkUnsetOrNonNegative(bufferCapacity, "bufferCapacity");
    }

    private static int checkUnsetOrNonNegative(int value, String name) {
        if (value < UNSET) {
            throw new IllegalArgumentException(name + " 必须 >= " + UNSET + "：" + value);
        }
        return value;
    }

    /** 每 tick 上限；{@link #UNSET} 表示用类型默认。 */
    public int rate() {
        return rate;
    }

    public int rangeX() {
        return rangeX;
    }

    public int rangeY() {
        return rangeY;
    }

    public int rangeZ() {
        return rangeZ;
    }

    public int offsetX() {
        return offsetX;
    }

    public int offsetY() {
        return offsetY;
    }

    public int offsetZ() {
        return offsetZ;
    }

    public boolean showRange() {
        return showRange;
    }

    public boolean enabled() {
        return enabled;
    }

    public int bufferCapacity() {
        return bufferCapacity;
    }

    /** 未配置时用兜底值；{@link #UNSET} 之外原样返回。 */
    public int effectiveBufferCapacity(int fallback) {
        return bufferCapacity == UNSET ? fallback : bufferCapacity;
    }

    public boolean hasRate() {
        return rate != UNSET;
    }

    public boolean hasRange() {
        return rangeX != UNSET || rangeY != UNSET || rangeZ != UNSET;
    }

    /** 把未设置的速率替换成给定默认值。 */
    public int effectiveRate(int fallback) {
        return rate == UNSET ? fallback : rate;
    }

    public NodeSettings withRate(int newRate) {
        return new NodeSettings(newRate, rangeX, rangeY, rangeZ,
                offsetX, offsetY, offsetZ, showRange, enabled, bufferCapacity);
    }

    public NodeSettings withRange(int x, int y, int z) {
        return new NodeSettings(rate, x, y, z, offsetX, offsetY, offsetZ, showRange, enabled, bufferCapacity);
    }

    public NodeSettings withOffset(int x, int y, int z) {
        return new NodeSettings(rate, rangeX, rangeY, rangeZ, x, y, z, showRange, enabled, bufferCapacity);
    }

    public NodeSettings withShowRange(boolean value) {
        return new NodeSettings(rate, rangeX, rangeY, rangeZ,
                offsetX, offsetY, offsetZ, value, enabled, bufferCapacity);
    }

    public NodeSettings withEnabled(boolean value) {
        return new NodeSettings(rate, rangeX, rangeY, rangeZ,
                offsetX, offsetY, offsetZ, showRange, value, bufferCapacity);
    }

    public NodeSettings withBufferCapacity(int value) {
        return new NodeSettings(rate, rangeX, rangeY, rangeZ,
                offsetX, offsetY, offsetZ, showRange, enabled, value);
    }

    /** 写入数据视图；所有字段都显式写入，不依赖默认值。 */
    public void writeTo(DataView target) {
        target.putInt(KEY_RATE, rate);
        target.putInt(KEY_RANGE_X, rangeX);
        target.putInt(KEY_RANGE_Y, rangeY);
        target.putInt(KEY_RANGE_Z, rangeZ);
        target.putInt(KEY_OFFSET_X, offsetX);
        target.putInt(KEY_OFFSET_Y, offsetY);
        target.putInt(KEY_OFFSET_Z, offsetZ);
        target.putBoolean(KEY_SHOW_RANGE, showRange);
        target.putBoolean(KEY_ENABLED, enabled);
        target.putInt(KEY_BUFFER_CAPACITY, bufferCapacity);
    }

    /** 从数据视图读取；缺失字段用 {@link #DEFAULT} 的对应值。 */
    public static NodeSettings readFrom(DataView source) {
        return new NodeSettings(
                source.getInt(KEY_RATE, DEFAULT.rate),
                source.getInt(KEY_RANGE_X, DEFAULT.rangeX),
                source.getInt(KEY_RANGE_Y, DEFAULT.rangeY),
                source.getInt(KEY_RANGE_Z, DEFAULT.rangeZ),
                source.getInt(KEY_OFFSET_X, DEFAULT.offsetX),
                source.getInt(KEY_OFFSET_Y, DEFAULT.offsetY),
                source.getInt(KEY_OFFSET_Z, DEFAULT.offsetZ),
                source.getBoolean(KEY_SHOW_RANGE, DEFAULT.showRange),
                source.getBoolean(KEY_ENABLED, DEFAULT.enabled),
                source.getInt(KEY_BUFFER_CAPACITY, DEFAULT.bufferCapacity));
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof NodeSettings)) {
            return false;
        }
        NodeSettings that = (NodeSettings) other;
        return rate == that.rate
                && rangeX == that.rangeX && rangeY == that.rangeY && rangeZ == that.rangeZ
                && offsetX == that.offsetX && offsetY == that.offsetY && offsetZ == that.offsetZ
                && showRange == that.showRange && enabled == that.enabled
                && bufferCapacity == that.bufferCapacity;
    }

    @Override
    public int hashCode() {
        int result = rate;
        result = 31 * result + rangeX;
        result = 31 * result + rangeY;
        result = 31 * result + rangeZ;
        result = 31 * result + offsetX;
        result = 31 * result + offsetY;
        result = 31 * result + offsetZ;
        result = 31 * result + (showRange ? 1 : 0);
        result = 31 * result + (enabled ? 1 : 0);
        result = 31 * result + bufferCapacity;
        return result;
    }

    @Override
    public String toString() {
        return "NodeSettings{rate=" + rate
                + ", range=[" + rangeX + ',' + rangeY + ',' + rangeZ + ']'
                + ", offset=[" + offsetX + ',' + offsetY + ',' + offsetZ + ']'
                + ", showRange=" + showRange + ", enabled=" + enabled
                + ", bufferCapacity=" + bufferCapacity + '}';
    }
}
