package com.bandybus.topolib.graph;

/**
 * 边属性：一条边的全部可配置数值。
 *
 * <p>不可变值类型。所有字段都是公有的 final，避免为纯数据写一堆 getter。</p>
 *
 * <p><b>取值约束：</b>{@code capacity}、{@code rateLimit}、{@code latencyTicks}、
 * {@code lossBasisPoints}、{@code priority} 均不得为负，{@code lossBasisPoints} 不得大于 10000
 * （即 100%）。违反时构造器抛出 {@link IllegalArgumentException}。</p>
 */
public final class EdgeAttrs {

    /** 所有字段取中性值：不限速、无延迟、无损耗、优先级 0、等级 0、非自动边、启用。 */
    public static final EdgeAttrs DEFAULT = new EdgeAttrs(0L, 0L, 0, 0, 0, 0, false, true);

    /** 每 tick 上限；0 表示不限。 */
    public final long capacity;

    /** 每秒上限；0 表示不限。 */
    public final long rateLimit;

    /** 延迟，单位 tick。 */
    public final int latencyTicks;

    /** 损耗，万分比；10000 表示 100%。 */
    public final int lossBasisPoints;

    /** 优先级，越大越优先。 */
    public final int priority;

    /** 等级，用于不匹配诊断。 */
    public final int tier;

    /** 是否由自动扫描产生。 */
    public final boolean auto;

    /** 是否启用。 */
    public final boolean enabled;

    public EdgeAttrs(long capacity,
                     long rateLimit,
                     int latencyTicks,
                     int lossBasisPoints,
                     int priority,
                     int tier,
                     boolean auto,
                     boolean enabled) {
        if (capacity < 0L) {
            throw new IllegalArgumentException("capacity 不能为负：" + capacity);
        }
        if (rateLimit < 0L) {
            throw new IllegalArgumentException("rateLimit 不能为负：" + rateLimit);
        }
        if (latencyTicks < 0) {
            throw new IllegalArgumentException("latencyTicks 不能为负：" + latencyTicks);
        }
        if (lossBasisPoints < 0 || lossBasisPoints > 10000) {
            throw new IllegalArgumentException("lossBasisPoints 必须在 0 到 10000 之间：" + lossBasisPoints);
        }
        if (priority < 0) {
            throw new IllegalArgumentException("priority 不能为负：" + priority);
        }
        if (tier < 0) {
            throw new IllegalArgumentException("tier 不能为负：" + tier);
        }
        this.capacity = capacity;
        this.rateLimit = rateLimit;
        this.latencyTicks = latencyTicks;
        this.lossBasisPoints = lossBasisPoints;
        this.priority = priority;
        this.tier = tier;
        this.auto = auto;
        this.enabled = enabled;
    }

    /** 便捷构造：只指定自动边标记。 */
    public static EdgeAttrs auto(boolean auto) {
        return new EdgeAttrs(DEFAULT.capacity, DEFAULT.rateLimit, DEFAULT.latencyTicks,
                DEFAULT.lossBasisPoints, DEFAULT.priority, DEFAULT.tier, auto, DEFAULT.enabled);
    }

    /** 便捷构造：只指定启用状态。 */
    public static EdgeAttrs enabled(boolean enabled) {
        return new EdgeAttrs(DEFAULT.capacity, DEFAULT.rateLimit, DEFAULT.latencyTicks,
                DEFAULT.lossBasisPoints, DEFAULT.priority, DEFAULT.tier, DEFAULT.auto, enabled);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof EdgeAttrs)) {
            return false;
        }
        EdgeAttrs that = (EdgeAttrs) other;
        return capacity == that.capacity
                && rateLimit == that.rateLimit
                && latencyTicks == that.latencyTicks
                && lossBasisPoints == that.lossBasisPoints
                && priority == that.priority
                && tier == that.tier
                && auto == that.auto
                && enabled == that.enabled;
    }

    @Override
    public int hashCode() {
        int result = 17;
        result = 31 * result + (int) (capacity ^ (capacity >>> 32));
        result = 31 * result + (int) (rateLimit ^ (rateLimit >>> 32));
        result = 31 * result + latencyTicks;
        result = 31 * result + lossBasisPoints;
        result = 31 * result + priority;
        result = 31 * result + tier;
        result = 31 * result + (auto ? 1 : 0);
        result = 31 * result + (enabled ? 1 : 0);
        return result;
    }

    @Override
    public String toString() {
        return "EdgeAttrs{capacity=" + capacity
                + ", rateLimit=" + rateLimit
                + ", latencyTicks=" + latencyTicks
                + ", lossBasisPoints=" + lossBasisPoints
                + ", priority=" + priority
                + ", tier=" + tier
                + ", auto=" + auto
                + ", enabled=" + enabled
                + '}';
    }
}
