package com.bandybus.topolib.core;

/**
 * 引擎级默认参数。
 *
 * <p>节点自己的 {@link com.bandybus.topolib.api.NodeSettings} 里没设的项会回落到这里的值。</p>
 *
 * <p>数值约定：{@code 0} 表示"不限"。</p>
 */
public final class TopologySettings {

    public static final TopologySettings DEFAULT = new TopologySettings(0, 0L, 0);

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

    /** 网络共享缓冲容量；0 表示不启用缓冲。 */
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
