package com.bandybus.topolib.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 网络成员集合或网络身份发生变化。 */
public final class NetworkChangedEvent implements TopolibEvent {

    public enum Kind {
        CREATED,
        UPDATED,
        REMOVED
    }

    private final NetworkId networkId;
    private final Kind kind;
    private final List<NodePos> members;
    private final long version;

    public NetworkChangedEvent(NetworkId networkId, Kind kind, List<NodePos> members, long version) {
        this.networkId = networkId;
        this.kind = kind;
        this.members = Collections.unmodifiableList(new ArrayList<NodePos>(members));
        this.version = version;
    }

    public NetworkId networkId() {
        return networkId;
    }

    public Kind kind() {
        return kind;
    }

    /** 事件派发时的成员快照，按位置排序。 */
    public List<NodePos> members() {
        return members;
    }

    @Override
    public long topologyVersion() {
        return version;
    }
}
