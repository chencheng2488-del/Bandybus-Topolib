package com.bandybus.topolib.core;

import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeFilter;
import com.bandybus.topolib.api.NodeFilterSpec;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.NodeView;

import java.util.UUID;

/**
 * 引擎持有的节点状态。
 *
 * <p>这是节点类型、设置与归属的<b>唯一来源</b>：世界访问 SPI 只提供资源容器，
 * 不提供这些信息，避免同一份状态有两个地方可以改。</p>
 */
final class NodeState implements NodeView {

    private final NodePos pos;
    private final NodeType type;
    private final NodeSettings settings;
    private final UUID owner;
    private final NodeFilterSpec filterSpec;

    NodeState(NodePos pos, NodeType type, NodeSettings settings, UUID owner) {
        this(pos, type, settings, owner, NodeFilterSpec.EMPTY);
    }

    NodeState(NodePos pos, NodeType type, NodeSettings settings, UUID owner,
              NodeFilterSpec filterSpec) {
        this.pos = pos;
        this.type = type;
        this.settings = settings;
        this.owner = owner;
        this.filterSpec = filterSpec == null ? NodeFilterSpec.EMPTY : filterSpec;
    }

    @Override
    public NodePos pos() {
        return pos;
    }

    @Override
    public NodeType type() {
        return type;
    }

    @Override
    public NodeSettings settings() {
        return settings;
    }

    @Override
    public UUID owner() {
        return owner;
    }

    NodeFilterSpec filterSpec() {
        return filterSpec;
    }

    NodeFilter effectiveFilter() {
        return filterSpec.isEmpty() ? type.defaultFilter() : filterSpec.toFilter();
    }

    NodeState withSettings(NodeSettings newSettings) {
        return new NodeState(pos, type, newSettings, owner, filterSpec);
    }

    NodeState withFilterSpec(NodeFilterSpec value) {
        return new NodeState(pos, type, settings, owner, value);
    }
}
