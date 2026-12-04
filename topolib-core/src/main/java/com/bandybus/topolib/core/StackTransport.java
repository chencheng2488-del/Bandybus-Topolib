package com.bandybus.topolib.core;

import com.bandybus.topolib.api.NetworkId;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.ResourceStack;
import com.bandybus.topolib.api.StackStorage;

import com.bandybus.topolib.graph.Edge;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 多资源结算的第一版：同一连通分量内，把 OFFER/STORE/RELAY 容器的
 * {@link StackStorage#contents()} 搬到 ACCEPT/STORE/RELAY 容器。
 *
 * <p>这是加法入口，不改变 {@link Topology#settle()} 的单资源行为。当前版本尚未接入
 * 边容量、延迟、损耗和节点过滤，只建立“多 key 栈”收集/分发的基本闭环；后续在这些
 * 位置补齐，而不是把它当成完整实现。</p>
 */
public final class StackTransport {

    private StackTransport() {
    }

    /** 0 = 无限；Long.MIN_VALUE = 不可达。 */
    private static final class PathInfo {
        final long capacity;
        final int lossBasisPoints;
        PathInfo(long capacity, int lossBasisPoints) {
            this.capacity = capacity;
            this.lossBasisPoints = lossBasisPoints;
        }
    }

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
                long combined = parent == 0L ? edgeCap : (edgeCap == 0L ? parent : Math.min(parent, edgeCap));
                seen.add(edge.to);
                best.put(edge.to, Long.valueOf(combined));
                loss.put(edge.to, Integer.valueOf(Math.min(10000, loss.get(current).intValue() + edge.attrs.lossBasisPoints)));
                queue.addLast(edge.to);
            }
        }
        return null;
    }

    public static TransferReport settle(Topology topology) {
        return settle(topology, topology.stackStoragesSnapshot());
    }

    public static TransferReport settle(Topology topology, Map<NodePos, StackStorage> storages) {
        if (topology == null) {
            throw new NullPointerException("topology 不能为 null");
        }
        if (storages == null) {
            throw new NullPointerException("storages 不能为 null");
        }
        long moved = 0L;
        long lost = 0L;
        int sources = 0;
        int sinks = 0;
        Map<NetworkId, Long> perNetwork = new LinkedHashMap<NetworkId, Long>();

        for (Network network : topology.networks()) {
            List<NodePos> members = topology.membersOf(network.id());
            List<NodePos> sourceNodes = new ArrayList<NodePos>();
            List<NodePos> sinkNodes = new ArrayList<NodePos>();
            for (NodePos member : members) {
                StackStorage storage = storages.get(member);
                if (storage == null) {
                    continue;
                }
                com.bandybus.topolib.api.NodeType type = topology.typeAt(member);
                if (type == null) {
                    continue;
                }
                if (type.hasRole(NodeRole.OFFER) || type.hasRole(NodeRole.STORE)
                        || type.hasRole(NodeRole.RELAY)) {
                    sourceNodes.add(member);
                }
                if (type.hasRole(NodeRole.ACCEPT) || type.hasRole(NodeRole.STORE)
                        || type.hasRole(NodeRole.RELAY)) {
                    sinkNodes.add(member);
                }
            }
            if (sourceNodes.isEmpty() || sinkNodes.isEmpty()) {
                continue;
            }
            sources += sourceNodes.size();
            sinks += sinkNodes.size();
            long networkMoved = 0L;
            long networkLost = 0L;
            for (NodePos source : sourceNodes) {
                StackStorage sourceStorage = storages.get(source);
                for (ResourceStack stack : sourceStorage.contents()) {
                    if (stack.amount() <= 0L) {
                        continue;
                    }
                    long remaining = stack.amount();
                    for (NodePos sink : sinkNodes) {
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
                        // 先让它枚举一次，注册 variant 对应的原型。
                        sinkStorage.contents();
                        ResourceStack request = stack.withAmount(net);
                        long accepted = sinkStorage.insert(request, true);
                        accepted = Math.min(accepted, net);
                        if (accepted <= 0L) {
                            continue;
                        }
                        ResourceStack extracted = sourceStorage.extract(
                                stack.key(), stack.variant(), allowed, false);
                        if (extracted.amount() <= 0L) {
                            continue;
                        }
                        long inserted = sinkStorage.insert(
                                stack.withAmount(net), false);
                        long leftover = inserted - net;
                        if (leftover > 0L) {
                            sourceStorage.insert(stack.withAmount(leftover), false);
                        }
                        networkMoved += inserted;
                        networkLost += allowed - net;
                        remaining -= extracted.amount();
                        if (extracted.amount() <= 0L) {
                            break;
                        }
                    }
                }
            }
            if (networkMoved > 0L) {
                perNetwork.put(network.id(), Long.valueOf(networkMoved));
                moved += networkMoved;
                lost += networkLost;
            }
        }
        return new TransferReport(moved, lost, 0L, sources, sinks, perNetwork);
    }
}
