package com.bandybus.topolib.core;

import com.bandybus.topolib.api.NetworkId;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.ResourceStack;
import com.bandybus.topolib.api.StackStorage;
import com.bandybus.topolib.graph.Edge;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 多资源结算：按节点角色收集/分发 {@link StackStorage} 中的栈，按路径边容量、损耗和
 * 目标节点过滤约束，不依赖旧单资源 Network 缓冲。
 *
 * <p>这是加法入口；{@link Topology#settle()} 的单资源行为不变。</p>
 */
public final class StackTransport {

    private StackTransport() {
    }

    public static TransferReport settle(Topology topology) {
        return settle(topology, topology.stackStoragesSnapshot());
    }

    public static TransferReport settle(Topology topology, Map<NodePos, StackStorage> storages) {
        if (topology == null || storages == null) {
            throw new NullPointerException("topology/storages 不能为 null");
        }
        List<NodePos> sources = new ArrayList<NodePos>();
        List<NodePos> sinks = new ArrayList<NodePos>();
        for (NodePos node : topology.nodes()) {
            if (storages.get(node) == null || topology.typeAt(node) == null) {
                continue;
            }
            com.bandybus.topolib.api.StackDirection direction = topology.stackDirectionAt(node);
            boolean sourceRole = direction != null
                    ? direction != com.bandybus.topolib.api.StackDirection.SINK
                    : topology.typeAt(node).hasRole(NodeRole.OFFER)
                    || topology.typeAt(node).hasRole(NodeRole.STORE)
                    || topology.typeAt(node).hasRole(NodeRole.RELAY);
            boolean sinkRole = direction != null
                    ? direction != com.bandybus.topolib.api.StackDirection.SOURCE
                    : topology.typeAt(node).hasRole(NodeRole.ACCEPT)
                    || topology.typeAt(node).hasRole(NodeRole.STORE)
                    || topology.typeAt(node).hasRole(NodeRole.RELAY);
            if (sourceRole) {
                sources.add(node);
            }
            if (sinkRole) {
                sinks.add(node);
            }
        }
        long moved = 0L;
        long lost = 0L;
        Map<NodePos, StackStorage> sourceStorages = new LinkedHashMap<NodePos, StackStorage>();
        for (NodePos source : sources) {
            sourceStorages.put(source, storages.get(source));
        }
        for (NodePos source : sources) {
            StackStorage sourceStorage = storages.get(source);
            for (ResourceStack stack : sourceStorage.contents()) {
                if (stack.amount() <= 0L) {
                    continue;
                }
                if (!topology.nodeFilterSpec(source).toFilter().accepts(stack.key())) {
                    continue;
                }
                long remaining = stack.amount();
                for (NodePos sink : sinks) {
                    if (remaining <= 0L) {
                        break;
                    }
                    if (sink.equals(source)) {
                        continue;
                    }
                    PathInfo path = pathInfo(topology, source, sink);
                    if (path == null) {
                        continue;
                    }
                    long allowed = path.capacity == 0L
                            ? remaining : Math.min(remaining, path.capacity);
                    long net = path.lossBasisPoints == 0 ? allowed
                            : allowed - (allowed * path.lossBasisPoints / 10000L);
                    if (net <= 0L) {
                        continue;
                    }
                    StackStorage sinkStorage = storages.get(sink);
                    if (!topology.nodeFilterSpec(sink).toFilter().accepts(stack.key())) {
                        continue;
                    }
                    sinkStorage.contents();
                    long accepted = Math.min(sinkStorage.insert(stack.withAmount(net), true), net);
                    if (accepted <= 0L) {
                        continue;
                    }
                    ResourceStack extracted = sourceStorage.extract(
                            stack.key(), stack.variant(), allowed, false);
                    if (extracted.amount() <= 0L) {
                        continue;
                    }
                    long inserted = sinkStorage.insert(stack.withAmount(net), false);
                    long leftover = inserted - net;
                    if (leftover > 0L) {
                        sourceStorage.insert(stack.withAmount(leftover), false);
                    }
                    moved += inserted;
                    lost += allowed - net;
                    remaining -= extracted.amount();
                }
            }
        }
        Map<NetworkId, Long> perNetwork = new LinkedHashMap<NetworkId, Long>();
        return new TransferReport(moved, lost, 0L, sources.size(), sinks.size(), perNetwork);
    }

    private static final class PathInfo {
        final long capacity;
        final int lossBasisPoints;

        PathInfo(long capacity, int lossBasisPoints) {
            this.capacity = capacity;
            this.lossBasisPoints = lossBasisPoints;
        }
    }

    /** 0 = 无限；null = 不可达。 */
    private static PathInfo pathInfo(Topology topology, NodePos from, NodePos to) {
        ArrayDeque<NodePos> queue = new ArrayDeque<NodePos>();
        Map<NodePos, Long> best = new HashMap<NodePos, Long>();
        Map<NodePos, Integer> loss = new HashMap<NodePos, Integer>();
        Set<NodePos> seen = new HashSet<NodePos>();
        queue.add(from);
        seen.add(from);
        best.put(from, Long.valueOf(0L));
        loss.put(from, Integer.valueOf(0));
        while (!queue.isEmpty()) {
            NodePos current = queue.removeFirst();
            if (current.equals(to)) {
                return new PathInfo(best.get(current).longValue(), loss.get(current).intValue());
            }
            for (Edge<NodePos> edge : topology.linksFrom(current)) {
                if (!edge.attrs.enabled || seen.contains(edge.to)) {
                    continue;
                }
                long edgeCap = edge.attrs.capacity;
                if (edgeCap == 0L && edge.attrs.rateLimit > 0L) {
                    edgeCap = Math.max(1L, edge.attrs.rateLimit / 20L);
                }
                long parent = best.get(current).longValue();
                long combined = parent == 0L ? edgeCap
                        : (edgeCap == 0L ? parent : Math.min(parent, edgeCap));
                seen.add(edge.to);
                best.put(edge.to, Long.valueOf(combined));
                loss.put(edge.to, Integer.valueOf(Math.min(10000,
                        loss.get(current).intValue() + edge.attrs.lossBasisPoints)));
                queue.addLast(edge.to);
            }
        }
        return null;
    }
}
