package com.bandybus.topolib.core;

import com.bandybus.topolib.graph.EdgeAttrs;

/**
 * 引擎级默认参数。
 *
 * <p>节点自己的 {@link com.bandybus.topolib.api.NodeSettings} 里没记的项会回落到这里的值。</p>
 *
 * <p>数值约定：{@code 0} 表示"不限"。</p>
 *
 * <p>除了默认速率/缓冲容量/单网络节点上限，这里还有几项属于<b>服务端或消费者策略</b>
 * 而不是节点设置：每玩家节点上限、是否允许创造源、总开关、<b>新建边的默认属性</b>
 * （损耗/限速）。它们由加载器或消费者填进来，引擎只负责执行——
 * 把这些判定放在每个方块里会出现"每个方块各写一套、行为不一致"。</p>
 */
public final class TopologySettings {

    /**
     * 默认参数：不限速率、网络缓冲 10000、不限节点数、不限每玩家节点数、允许创造源、总开关打开、
     * 新建边用中性属性（不限速、无损耗）。
     *
     * <p>缓冲容量必须为正——v0.2 的结算管线依赖网络缓冲，容量为 0 时什么都搬不动。
     * 这条容易踩：早期默认值曾写成 0（按"不限"理解），接上新管线后会表现为"结算不动"。</p>
     */
    public static final TopologySettings DEFAULT =
            new TopologySettings(0, 10000L, 0, 0, true, true, EdgeAttrs.DEFAULT, false);

    private final int defaultTransferRate;
    private final long networkCapacity;
    private final int maxNodesPerNetwork;
    private final int maxNodesPerPlayer;
    private final boolean allowCreativeStorage;
    private final boolean enabled;
    private final EdgeAttrs defaultEdgeAttrs;
    private final boolean uniqueStrongSource;

    /** 兼容构造器：每玩家不限、允许创造源、总开关打开、新建边中性。 */
    public TopologySettings(int defaultTransferRate, long networkCapacity, int maxNodesPerNetwork) {
        this(defaultTransferRate, networkCapacity, maxNodesPerNetwork, 0, true, true);
    }

    /** 兼容构造器：新建边中性。 */
    public TopologySettings(int defaultTransferRate,
                            long networkCapacity,
                            int maxNodesPerNetwork,
                            int maxNodesPerPlayer,
                            boolean allowCreativeStorage,
                            boolean enabled) {
        this(defaultTransferRate, networkCapacity, maxNodesPerNetwork, maxNodesPerPlayer,
                allowCreativeStorage, enabled, EdgeAttrs.DEFAULT);
    }

    public TopologySettings(int defaultTransferRate,
                            long networkCapacity,
                            int maxNodesPerNetwork,
                            int maxNodesPerPlayer,
                            boolean allowCreativeStorage,
                            boolean enabled,
                            EdgeAttrs defaultEdgeAttrs) {
        this(defaultTransferRate, networkCapacity, maxNodesPerNetwork, maxNodesPerPlayer,
                allowCreativeStorage, enabled, defaultEdgeAttrs, false);
    }

    /**
     * @param uniqueStrongSource 是否强制"一个网络最多一个无限源"；默认关闭（允许多个）
     */
    public TopologySettings(int defaultTransferRate,
                            long networkCapacity,
                            int maxNodesPerNetwork,
                            int maxNodesPerPlayer,
                            boolean allowCreativeStorage,
                            boolean enabled,
                            EdgeAttrs defaultEdgeAttrs,
                            boolean uniqueStrongSource) {
        if (defaultTransferRate < 0) {
            throw new IllegalArgumentException("defaultTransferRate 不能为负：" + defaultTransferRate);
        }
        if (networkCapacity < 0L) {
            throw new IllegalArgumentException("networkCapacity 不能为负：" + networkCapacity);
        }
        if (maxNodesPerNetwork < 0) {
            throw new IllegalArgumentException("maxNodesPerNetwork 不能为负：" + maxNodesPerNetwork);
        }
        if (maxNodesPerPlayer < 0) {
            throw new IllegalArgumentException("maxNodesPerPlayer 不能为负：" + maxNodesPerPlayer);
        }
        if (defaultEdgeAttrs == null) {
            throw new NullPointerException("defaultEdgeAttrs 不能为 null");
        }
        this.defaultTransferRate = defaultTransferRate;
        this.networkCapacity = networkCapacity;
        this.maxNodesPerNetwork = maxNodesPerNetwork;
        this.maxNodesPerPlayer = maxNodesPerPlayer;
        this.allowCreativeStorage = allowCreativeStorage;
        this.enabled = enabled;
        this.defaultEdgeAttrs = defaultEdgeAttrs;
        this.uniqueStrongSource = uniqueStrongSource;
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

    /** 单个归属者的节点数上限；0 表示不限。只统计有 owner 的节点。 */
    public int maxNodesPerPlayer() {
        return maxNodesPerPlayer;
    }

    /** 是否允许创造/无限源（{@link com.bandybus.topolib.api.ResourceStorage#creative()}）。 */
    public boolean allowCreativeStorage() {
        return allowCreativeStorage;
    }

    /** 总开关；关闭时连接、扫描、结算都不产生效果。 */
    public boolean enabled() {
        return enabled;
    }

    /**
     * 新建边（手动或自动扫描建立）的默认属性。
     *
     * <p>只有 {@code auto} 与 {@code enabled} 会被改写：前者按建立方式，后者沿用这里的值。
     * 其余字段（限速、损耗、优先级、等级）原样带给新边——这样"整张网默认 10% 损耗"
     * 只需要配一处，而不是连接之后逐条改。</p>
     */
    public EdgeAttrs defaultEdgeAttrs() {
        return defaultEdgeAttrs;
    }

    /** 是否强制一个网络最多一个无限源；默认关闭。 */
    public boolean uniqueStrongSource() {
        return uniqueStrongSource;
    }

    public TopologySettings withDefaultTransferRate(int value) {
        return new TopologySettings(value, networkCapacity, maxNodesPerNetwork,
                maxNodesPerPlayer, allowCreativeStorage, enabled, defaultEdgeAttrs, uniqueStrongSource);
    }

    public TopologySettings withNetworkCapacity(long value) {
        return new TopologySettings(defaultTransferRate, value, maxNodesPerNetwork,
                maxNodesPerPlayer, allowCreativeStorage, enabled, defaultEdgeAttrs, uniqueStrongSource);
    }

    public TopologySettings withMaxNodesPerNetwork(int value) {
        return new TopologySettings(defaultTransferRate, networkCapacity, value,
                maxNodesPerPlayer, allowCreativeStorage, enabled, defaultEdgeAttrs, uniqueStrongSource);
    }

    public TopologySettings withMaxNodesPerPlayer(int value) {
        return new TopologySettings(defaultTransferRate, networkCapacity, maxNodesPerNetwork,
                value, allowCreativeStorage, enabled, defaultEdgeAttrs, uniqueStrongSource);
    }

    public TopologySettings withAllowCreativeStorage(boolean value) {
        return new TopologySettings(defaultTransferRate, networkCapacity, maxNodesPerNetwork,
                maxNodesPerPlayer, value, enabled, defaultEdgeAttrs, uniqueStrongSource);
    }

    public TopologySettings withEnabled(boolean value) {
        return new TopologySettings(defaultTransferRate, networkCapacity, maxNodesPerNetwork,
                maxNodesPerPlayer, allowCreativeStorage, value, defaultEdgeAttrs, uniqueStrongSource);
    }

    public TopologySettings withDefaultEdgeAttrs(EdgeAttrs value) {
        return new TopologySettings(defaultTransferRate, networkCapacity, maxNodesPerNetwork,
                maxNodesPerPlayer, allowCreativeStorage, enabled, value, uniqueStrongSource);
    }

    public TopologySettings withUniqueStrongSource(boolean value) {
        return new TopologySettings(defaultTransferRate, networkCapacity, maxNodesPerNetwork,
                maxNodesPerPlayer, allowCreativeStorage, enabled, defaultEdgeAttrs, value);
    }

    @Override
    public String toString() {
        return "TopologySettings{rate=" + defaultTransferRate
                + ", capacity=" + networkCapacity
                + ", maxNodes=" + maxNodesPerNetwork
                + ", maxNodesPerPlayer=" + maxNodesPerPlayer
                + ", allowCreative=" + allowCreativeStorage
                + ", enabled=" + enabled
                + ", defaultEdgeAttrs=" + defaultEdgeAttrs
                + ", uniqueStrongSource=" + uniqueStrongSource + '}';
    }
}
