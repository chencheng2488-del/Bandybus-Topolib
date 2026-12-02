package com.bandybus.topolib.core;

import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.graph.Edge;
import com.bandybus.topolib.graph.SimpleGraph;
import com.bandybus.topolib.graph.spatial.SpatialHashIndex;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * {@link Topology} 的自动扫描实现：按范围盒找候选并建立/回收自动连接。
 *
 * <p>具备 {@link NodeRole#SCANNER} 且设置了范围的节点，会在自己的范围盒内查找候选，
 * 通过连接策略与过滤器后建立<b>自动连接</b>（边属性 {@code auto = true}）。
 * 已经不在范围内的目标，其自动连接会被回收；<b>手动建立的连接不会被动</b>。</p>
 *
 * <p><b>批处理</b>：一次扫描里的自动连边合并成一个批次，结束时只协调一次网络；
 * 只有"回收自动边"这种情况会在批次结束后额外协调一次并逐条补发
 * {@link com.bandybus.topolib.api.LinkChangedEvent}，顺序与原先一致。</p>
 *
 * <p>包内私有：扫描不是公开 API，外部只能通过 {@link Topology#scan()} 使用。
 * 本类不依赖 Minecraft 或任何加载器，只依赖 core / api / graph 三层。</p>
 */
final class TopologyScanner {

    private final Topology topology;

    TopologyScanner(Topology topology) {
        if (topology == null) {
            throw new NullPointerException("topology 不能为 null");
        }
        this.topology = topology;
    }

    int scan() {
        WorldAccess world = topology.worldForScanner();
        int changed = 0;
        List<NodePos[]> removedAuto = new ArrayList<NodePos[]>();
        List<NodePos> sorted = topology.sortedStatesForScanner();
        // 一次扫描里的自动连边必须合并协调：否则每条边都会触发一次全量 reconcile。
        topology.beginBatch();
        try {
            for (int i = 0; i < sorted.size(); i++) {
                NodePos scanner = sorted.get(i);
                NodeState state = topology.stateForScanner(scanner);
                if (state == null || !state.settings().enabled()) {
                    continue;
                }
                if (!state.type().hasRole(NodeRole.SCANNER)) {
                    continue;
                }
                if (!state.settings().hasRange()) {
                    continue;
                }
                if (!world.isLoaded(scanner)) {
                    continue;
                }
                changed += scanOne(scanner, state, removedAuto);
            }
        } finally {
            topology.endBatch();
        }
        if (!removedAuto.isEmpty()) {
            // 回收自动边不会进入 pendingLinkChanges；只有这种情况才需要额外协调一次。
            topology.reconcileForScanner();
            for (int i = 0; i < removedAuto.size(); i++) {
                topology.fireAutoLinkRemoved(removedAuto.get(i)[0], removedAuto.get(i)[1]);
            }
        }
        return changed;
    }

    private int scanOne(NodePos scanner, NodeState state, List<NodePos[]> removedAuto) {
        SimpleGraph<NodePos> graph = topology.graphForScanner();
        WorldAccess world = topology.worldForScanner();
        int rx = Math.max(0, state.settings().rangeX());
        int ry = Math.max(0, state.settings().rangeY());
        int rz = Math.max(0, state.settings().rangeZ());
        // 范围盒的中心是"节点 + 偏移"：偏移让玩家把扫描区推到墙的另一侧，
        // 之前只存不生效，是"设置页里有个框但怎么调都没反应"的那类坑。
        int cx = scanner.x() + state.settings().offsetX();
        int cy = scanner.y() + state.settings().offsetY();
        int cz = scanner.z() + state.settings().offsetZ();
        TreeSet<NodePos> candidates = candidatesInBox(scanner, cx, cy, cz, rx, ry, rz);
        Set<NodePos> excludedTargets = topology.excludedOf(scanner);

        int changed = 0;
        List<Edge<NodePos>> out = graph.outEdges(scanner);
        for (int i = 0; i < out.size(); i++) {
            Edge<NodePos> edge = out.get(i);
            if (!edge.attrs.auto) {
                continue;
            }
            // 目标所在区块未加载时不能当成"已失效"回收：否则下线/重进一次，
            // 自动连接的边会被第一次扫描全部删掉。注销节点由 unregister 负责删边。
            if (!world.isLoaded(edge.to) || !topology.isRegisteredForScanner(edge.to)) {
                continue;
            }
            boolean keep = candidates.contains(edge.to)
                    && !excludedTargets.contains(edge.to);
            if (!keep && graph.removeEdge(edge)) {
                removedAuto.add(new NodePos[]{edge.from, edge.to});
                changed++;
            }
        }

        int added = 0;
        for (NodePos target : candidates) {
            if (added >= Topology.MAX_AUTO_LINKS_PER_SCAN) {
                break;
            }
            if (excludedTargets.contains(target)) {
                // 玩家手动断开过的目标：不连，且不进下面的"已连"判断
                continue;
            }
            if (!graph.edgesBetween(scanner, target).isEmpty()
                    || !graph.edgesBetween(target, scanner).isEmpty()) {
                continue;
            }
            if (topology.connectAutoForScanner(scanner, target) == ConnectResult.OK) {
                added++;
                changed++;
            }
        }
        return changed;
    }

    /**
     * 范围盒内的候选节点，按位置排序；排除自身、未加载、不承载资源的节点。
     *
     * @param center 盒子中心（= 扫描器位置 + 偏移）
     */
    private TreeSet<NodePos> candidatesInBox(NodePos scanner, int centerX, int centerY, int centerZ,
                                             int rx, int ry, int rz) {
        WorldAccess world = topology.worldForScanner();
        TopologySettings settings = topology.settingsForScanner();
        double radius = Math.sqrt((double) rx * rx + (double) ry * ry + (double) rz * rz);
        List<NodePos> raw = topology.indexForScanner().query(centerX, centerY, centerZ, radius);
        TreeSet<NodePos> result = new TreeSet<NodePos>();
        for (int i = 0; i < raw.size(); i++) {
            NodePos candidate = raw.get(i);
            if (candidate.equals(scanner)) {
                continue;
            }
            if (!candidate.dimension().equals(scanner.dimension())) {
                continue;
            }
            if (Math.abs(candidate.x() - centerX) > rx
                    || Math.abs(candidate.y() - centerY) > ry
                    || Math.abs(candidate.z() - centerZ) > rz) {
                continue;
            }
            if (!world.isLoaded(candidate)) {
                continue;
            }
            NodeState candidateState = topology.stateForScanner(candidate);
            if (candidateState != null && topology.isCreativeNodeForScanner(candidateState)) {
                // 创造源不参与自动扫描：它不是接收端，连上来只会多一条没用的线
                continue;
            }
            if (candidateState != null && !candidateState.settings().enabled()) {
                // 关闭的节点也不该被扫描连上
                continue;
            }
            ResourceStorage storage = world.storageAt(candidate);
            if (storage == null) {
                // 不承载资源的节点（纯代理）不参与扫描，否则会在代理之间乱建边
                continue;
            }
            if (!settings.allowCreativeStorage() && storage.valid() && storage.creative()) {
                // 服务端不允许创造源时，扫描也不该把它自动接进网络
                continue;
            }
            result.add(candidate);
        }
        return result;
    }
}
