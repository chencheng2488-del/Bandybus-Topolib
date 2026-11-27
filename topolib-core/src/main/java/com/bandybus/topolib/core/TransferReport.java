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
 *
 * <p><b>守恒等式</b>（单次结算，逐网络求和）：</p>
 * <pre>
 *   实际输入 = 实际输出(moved) + 损耗(lost) + 网络缓冲增量
 * </pre>
 * <p>损耗是真实消失的量（边属性 {@code lossBasisPoints}），必须单列，
 * 否则接上线损后守恒断言会误报。<b>接 GT/IC2 那种"线损"时这就是要看的字段。</b></p>
 */
public final class TransferReport {

    private final long moved;
    private final long lost;
    private final int sourceCount;
    private final int sinkCount;
    private final Map<NetworkId, Long> perNetwork;

    TransferReport(long moved, long lost, int sourceCount, int sinkCount,
                   Map<NetworkId, Long> perNetwork) {
        this.moved = moved;
        this.lost = lost;
        this.sourceCount = sourceCount;
        this.sinkCount = sinkCount;
        this.perNetwork = Collections.unmodifiableMap(new LinkedHashMap<NetworkId, Long>(perNetwork));
    }

    /** 本次实际搬运到端点容器的总量。 */
    public long moved() {
        return moved;
    }

    /** 本次在传输途中损耗掉的总量；没有配损耗时恒为 0。 */
    public long lost() {
        return lost;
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
                + ", lost=" + lost
                + ", sources=" + sourceCount
                + ", sinks=" + sinkCount
                + ", networks=" + perNetwork + '}';
    }
}
