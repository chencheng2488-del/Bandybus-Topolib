package com.bandybus.topolib.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** 一次结算完成后的汇总。 */
public final class SettlementEvent implements TopolibEvent {

    private final long moved;
    private final long lost;
    private final long created;
    private final int sourceCount;
    private final int sinkCount;
    private final Map<NetworkId, Long> perNetwork;
    private final long version;

    public SettlementEvent(long moved, long lost, long created, int sourceCount, int sinkCount,
                           Map<NetworkId, Long> perNetwork, long version) {
        this.moved = moved;
        this.lost = lost;
        this.created = created;
        this.sourceCount = sourceCount;
        this.sinkCount = sinkCount;
        this.perNetwork = Collections.unmodifiableMap(new LinkedHashMap<NetworkId, Long>(perNetwork));
        this.version = version;
    }

    public long moved() {
        return moved;
    }

    public long lost() {
        return lost;
    }

    public long created() {
        return created;
    }

    public int sourceCount() {
        return sourceCount;
    }

    public int sinkCount() {
        return sinkCount;
    }

    /** 每个网络本次搬运量；没有结算的网络不会出现。 */
    public Map<NetworkId, Long> perNetwork() {
        return perNetwork;
    }

    @Override
    public long topologyVersion() {
        return version;
    }
}
