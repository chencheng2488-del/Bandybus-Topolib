package com.bandybus.topolib.core;

/**
 * 引擎级默认参数。
 *
 * <p>节点自己的 {@link com.bandybus.topolib.api.NodeSettings} 里没设的项会回落到这里的值。</p>
 *
 * <p>数值约定：{@code 0} 表示"不限"。</p>
 */
public final class TopologySettings {

    /**
     * 默认参数：不限速率、网络缓冲 10000、不限节点数。
     *
     * <p>缓冲容量必须为正——v0.2 的结算管线依赖网络缓冲，容量为 0 时什么都搬不动。
     * 这条容易踩：早期默认值曾写成 0（按"不限"理解），接上新管线后会表现为"结算不动"。</p>
     */
    public static final TopologySettings DEFAULT = new TopologySettings(0, 10000L, 0);

    private final int defaultTransferRate;
    private final long networkCapacity;
    private final int maxNodesPerNetwork;

    public TopologySettings(int defaultTransferRate, long networkCapacity, int maxNodesPerNetwork) {
        if (defaultTransferRate < 0) {
            throw new IllegalArgumentException("defaultTransferRate 不能为负：" + defaultTransferRate);
        }
        if (networkCapacity < 0L) {
            throw new IllegalArgumentException("networkCapacity 不能为负：" + networkCapacity);
        }
        if (maxNodesPerNetwork < 0) {
            throw new IllegalArgumentException("maxNodesPerNetwork 不能为负：" + maxNodesPerNetwork);
        }
        this.defaultTransferRate = defaultTransferRate;
        this.networkCapacity = networkCapacity;
        this.maxNodesPerNetwork = maxNodesPerNetwork;
    }

    /** 每 tick 默认传输上限；0 表示不限。 */
    public int defaultTransferRate() {
        return defaultTransferRate;
    }

    /** 网络共享缓冲容量；0 表示不启用缓冲（此时结算搬不动任何东西）。 */
    public long networkCapacity() {
        return networkCapacity;
    }

    /** 单网络节点数上限；0 表示不限。 */
    public int maxNodesPerNetwork() {
        return maxNodesPerNetwork;
    }

    public TopologySettings withDefaultTransferRate(int value) {
        return new TopologySettings(value, networkCapacity, maxNodesPerNetwork);
    }

    public TopologySettings withNetworkCapacity(long value) {
        return new TopologySettings(defaultTransferRate, value, maxNodesPerNetwork);
    }

    public TopologySettings withMaxNodesPerNetwork(int value) {
        return new TopologySettings(defaultTransferRate, networkCapacity, value);
    }

    @Override
    public String toString() {
        return "TopologySettings{rate=" + defaultTransferRate
                + ", capacity=" + networkCapacity
                + ", maxNodes=" + maxNodesPerNetwork + '}';
    }
}
