package com.bandybus.topolib.api;

import java.util.UUID;

/** 节点登记成功后派发。 */
public final class NodeRegisteredEvent extends NodeEvent {

    public NodeRegisteredEvent(NodePos pos, NodeType type, UUID owner, long version) {
        super(pos, type, owner, version);
    }
}
