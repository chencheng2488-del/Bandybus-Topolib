package com.bandybus.topolib.graph;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 图在某一时刻的不可变快照。
 *
 * <p>快照不持有原图的任何可变结构，可以在图继续变更的同时被读取或序列化。
 * 它的用途是：跨线程读取、缓存、作为测试的比对基准、以及客户端侧的状态拷贝。</p>
 *
 * @param <N> 节点键类型
 */
public final class GraphSnapshot<N> {

    private final long version;
    private final List<N> nodes;
    private final List<Edge<N>> edges;
    private final Map<N, Integer> components;

    GraphSnapshot(long version, List<N> nodes, List<Edge<N>> edges, Map<N, Integer> components) {
        this.version = version;
        this.nodes = Collections.unmodifiableList(new ArrayList<N>(nodes));
        this.edges = Collections.unmodifiableList(new ArrayList<Edge<N>>(edges));
        this.components = Collections.unmodifiableMap(new LinkedHashMap<N, Integer>(components));
    }

    public long version() {
        return version;
    }

    /** 节点，按加入顺序。 */
    public List<N> nodes() {
        return nodes;
    }

    /** 存活边，按加入顺序。 */
    public List<Edge<N>> edges() {
        return edges;
    }

    /** 节点到连通分量标识的映射。 */
    public Map<N, Integer> components() {
        return components;
    }

    /** 分量个数。 */
    public int componentCount() {
        Set<Integer> distinct = new LinkedHashSet<Integer>(components.values());
        return distinct.size();
    }

    /** 由一个分量内是否存在多个节点判断是否有环（多重边与自环都算）。 */
    public int nodeCount() {
        return nodes.size();
    }

    public int edgeCount() {
        return edges.size();
    }

    @Override
    public String toString() {
        return "GraphSnapshot{version=" + version
                + ", nodes=" + nodes.size()
                + ", edges=" + edges.size()
                + ", components=" + componentCount()
                + '}';
    }
}
