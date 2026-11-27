package com.bandybus.topolib.core;

import com.bandybus.topolib.api.NetworkId;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 一次 {@link Topology#settle()} 的结果。
 *
 * <p>只统计"实际发生了什么"，不是"计划做什么"：数字全部来自资源容器真实返回的量。
 * 这让"守恒"可以被外部断言，而不是靠引擎自说自话。</p>
 */
public final class TransferReport {

    private final long moved;
    private final int sourceCount;
    private final int sinkCount;
    private final Map<NetworkId, Long> perNetwork;

    TransferReport(long moved, int sourceCount, int sinkCount, Map<NetworkId, Long> perNetwork) {
        this.moved = moved;
        this.sourceCount = sourceCount;
        this.sinkCount = sinkCount;
        this.perNetwork = Collections.unmodifiableMap(new LinkedHashMap<NetworkId, Long>(perNetwork));
    }

    /** 本次实际搬运的总量。 */
    public long moved() {
        return moved;
    }

    public int sourceCount() {
        return sourceCount;
    }

    public int sinkCount() {
        return sinkCount;
    }

    /** 每个网络各自搬运了多少。 */
    public Map<NetworkId, Long> perNetwork() {
        return perNetwork;
    }

    @Override
    public String toString() {
        return "TransferReport{moved=" + moved
                + ", sources=" + sourceCount
                + ", sinks=" + sinkCount
                + ", networks=" + perNetwork + '}';
    }
}
