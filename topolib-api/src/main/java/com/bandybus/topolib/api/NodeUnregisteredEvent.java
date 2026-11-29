package com.bandybus.topolib.api;

import java.util.UUID;

/** 节点注销后派发；type / owner 是注销前的快照。 */
public final class NodeUnregisteredEvent extends NodeEvent {

    public NodeUnregisteredEvent(NodePos pos, NodeType type, UUID owner, long version) {
        super(pos, type, owner, version);
    }
}
