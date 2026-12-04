package com.bandybus.topolib.core;

import com.bandybus.topolib.api.NetworkId;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.ResourceStack;
import com.bandybus.topolib.api.StackStorage;

import java.util.ArrayList;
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

    public static TransferReport settle(Topology topology, Map<NodePos, StackStorage> storages) {
        if (topology == null) {
            throw new NullPointerException("topology 不能为 null");
        }
        if (storages == null) {
            throw new NullPointerException("storages 不能为 null");
        }
        long moved = 0L;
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
                        StackStorage sinkStorage = storages.get(sink);
                        // 先让它枚举一次，注册 variant 对应的原型。
                        sinkStorage.contents();
                        ResourceStack request = stack.withAmount(remaining);
                        long accepted = sinkStorage.insert(request, true);
                        if (accepted <= 0L) {
                            continue;
                        }
                        ResourceStack extracted = sourceStorage.extract(
                                stack.key(), stack.variant(), accepted, false);
                        if (extracted.amount() <= 0L) {
                            continue;
                        }
                        long inserted = sinkStorage.insert(
                                stack.withAmount(extracted.amount()), false);
                        long leftover = extracted.amount() - inserted;
                        if (leftover > 0L) {
                            sourceStorage.insert(stack.withAmount(leftover), false);
                        }
                        networkMoved += inserted;
                        remaining -= extracted.amount();
                    }
                }
            }
            if (networkMoved > 0L) {
                perNetwork.put(network.id(), Long.valueOf(networkMoved));
                moved += networkMoved;
            }
        }
        return new TransferReport(moved, 0L, 0L, sources, sinks, perNetwork);
    }
}
