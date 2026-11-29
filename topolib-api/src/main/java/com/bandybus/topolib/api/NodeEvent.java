package com.bandybus.topolib.api;

import java.util.UUID;

/** 节点登记/注销事件的公共字段。 */
public abstract class NodeEvent implements TopolibEvent {

    private final NodePos pos;
    private final NodeType type;
    private final UUID owner;
    private final long version;

    protected NodeEvent(NodePos pos, NodeType type, UUID owner, long version) {
        this.pos = pos;
        this.type = type;
        this.owner = owner;
        this.version = version;
    }

    public NodePos pos() {
        return pos;
    }

    public NodeType type() {
        return type;
    }

    /** 无主节点返回 {@code null}。 */
    public UUID owner() {
        return owner;
    }

    @Override
    public long topologyVersion() {
        return version;
    }
}
