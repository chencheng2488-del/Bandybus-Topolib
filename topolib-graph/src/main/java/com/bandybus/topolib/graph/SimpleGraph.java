package com.bandybus.topolib.graph;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;

/**
 * {@link MutableGraph} 的默认实现。
 *
 * <p><b>结构</b>：节点 slot（可复用）→ 出边/入边的边编号列表；边记录存在一个只增不减的表里，
 * 删除靠存活标记。边编号因此永不重复使用，过期句柄不会被"复活"成别的边。</p>
 *
 * <p><b>已知取舍</b>：删除的边只标记失效、不从表里摘除，因此长时间高频增删会让边表缓慢增长。
 * 对模组场景（单网络数百条边）可以忽略；真需要时再加周期性压缩。</p>
 *
 * <p><b>版本语义</b>：{@link #version()} 在每次<b>事件派发</b>时加一。批量区间内所有变更
 * 合成一次派发，所以一次批量只加一。这意味着批量区间内读到的版本号可能是变更前的值——
 * 这是刻意的：版本号表示"对外可见的状态代次"，不是内部计数器。</p>
 *
 * <p><b>线程</b>：本类不是线程安全的。设计要求所有变更都在服务端主线程完成。</p>
 *
 * @param <N> 节点键类型；必须有稳定的 {@code equals} / {@code hashCode}
 */
public final class SimpleGraph<N> implements MutableGraph<N> {

    private static final class EdgeRec {

        final int from;
        final int to;
        final EdgeAttrs attrs;
        boolean tree;
        boolean alive = true;

        EdgeRec(int from, int to, EdgeAttrs attrs) {
            this.from = from;
            this.to = to;
            this.attrs = attrs;
        }
    }

    private static final class Event<N> {

        static final int NODE_ADDED = 0;
        static final int NODE_REMOVED = 1;
        static final int EDGE_ADDED = 2;
        static final int EDGE_REMOVED = 3;
        static final int CLEARED = 4;

        final int kind;
        final N node;
        final Edge<N> edge;

        Event(int kind, N node, Edge<N> edge) {
            this.kind = kind;
            this.node = node;
            this.edge = edge;
        }
    }

    private final class AccessImpl implements ComponentIndex.Access {

        @Override
        public IntList outEdges(int slot) {
            return out.get(slot);
        }

        @Override
        public IntList inEdges(int slot) {
            return in.get(slot);
        }

        @Override
        public int edgeSource(int edgeId) {
            return edges.get(edgeId).from;
        }

        @Override
        public int edgeTarget(int edgeId) {
            return edges.get(edgeId).to;
        }

        @Override
        public boolean edgeAlive(int edgeId) {
            return edges.get(edgeId).alive;
        }

        @Override
        public boolean edgeTree(int edgeId) {
            return edges.get(edgeId).tree;
        }

        @Override
        public void markTree(int edgeId, boolean tree) {
            edges.get(edgeId).tree = tree;
        }
    }

    private final Map<N, Integer> slotOf = new LinkedHashMap<N, Integer>();
    private final List<N> keyOf = new ArrayList<N>();
    private final List<IntList> out = new ArrayList<IntList>();
    private final List<IntList> in = new ArrayList<IntList>();
    private final List<EdgeRec> edges = new ArrayList<EdgeRec>();
    private final IntList freeSlots = new IntList(4);
    private final List<MutationListener<N>> listeners = new ArrayList<MutationListener<N>>();
    private final List<Event<N>> pending = new ArrayList<Event<N>>();
    private final ComponentIndex components;

    private int aliveNodes;
    private int aliveEdges;
    private long version;
    private int batchDepth;
    private boolean componentsDirty;

    public SimpleGraph() {
        this.components = new ComponentIndex(new AccessImpl());
    }

    // ------------------------------------------------------------------ 读取

    @Override
    public int nodeCount() {
        return aliveNodes;
    }

    @Override
    public int edgeCount() {
        return aliveEdges;
    }

    @Override
    public boolean containsNode(Object node) {
        return node != null && slotOf.containsKey(node);
    }

    @Override
    public Set<N> nodes() {
        return new LinkedHashSet<N>(slotOf.keySet());
    }

    @Override
    public List<N> successors(N node) {
        int slot = requireSlot(node);
        IntList ids = out.get(slot);
        Set<N> result = new LinkedHashSet<N>();
        for (int i = 0; i < ids.size(); i++) {
            EdgeRec rec = edges.get(ids.get(i));
            result.add(keyOf.get(rec.to));
        }
        return new ArrayList<N>(result);
    }

    @Override
    public List<N> predecessors(N node) {
        int slot = requireSlot(node);
        IntList ids = in.get(slot);
        Set<N> result = new LinkedHashSet<N>();
        for (int i = 0; i < ids.size(); i++) {
            EdgeRec rec = edges.get(ids.get(i));
            result.add(keyOf.get(rec.from));
        }
        return new ArrayList<N>(result);
    }

    @Override
    public List<N> neighbors(N node) {
        int slot = requireSlot(node);
        Set<N> result = new LinkedHashSet<N>();
        IntList outs = out.get(slot);
        for (int i = 0; i < outs.size(); i++) {
            result.add(keyOf.get(edges.get(outs.get(i)).to));
        }
        IntList ins = in.get(slot);
        for (int i = 0; i < ins.size(); i++) {
            result.add(keyOf.get(edges.get(ins.get(i)).from));
        }
        return new ArrayList<N>(result);
    }

    @Override
    public int outDegree(N node) {
        return out.get(requireSlot(node)).size();
    }

    @Override
    public int inDegree(N node) {
        return in.get(requireSlot(node)).size();
    }

    @Override
    public List<Edge<N>> edgesBetween(N from, N to) {
        int fromSlot = requireSlot(from);
        int toSlot = requireSlot(to);
        IntList ids = out.get(fromSlot);
        List<Edge<N>> result = new ArrayList<Edge<N>>();
        for (int i = 0; i < ids.size(); i++) {
            EdgeRec rec = edges.get(ids.get(i));
            if (rec.to == toSlot) {
                result.add(toEdge(ids.get(i)));
            }
        }
        return result;
    }

    @Override
    public List<Edge<N>> outEdges(N node) {
        int slot = requireSlot(node);
        IntList ids = out.get(slot);
        List<Edge<N>> result = new ArrayList<Edge<N>>(ids.size());
        for (int i = 0; i < ids.size(); i++) {
            result.add(toEdge(ids.get(i)));
        }
        return result;
    }

    @Override
    public List<Edge<N>> inEdges(N node) {
        int slot = requireSlot(node);
        IntList ids = in.get(slot);
        List<Edge<N>> result = new ArrayList<Edge<N>>(ids.size());
        for (int i = 0; i < ids.size(); i++) {
            result.add(toEdge(ids.get(i)));
        }
        return result;
    }

    @Override
    public int componentId(N node) {
        return components.componentOf(requireSlot(node));
    }

    @Override
    public long version() {
        return version;
    }

    @Override
    public GraphSnapshot<N> snapshot() {
        List<N> nodeList = new ArrayList<N>(aliveNodes);
        Map<N, Integer> comps = new LinkedHashMap<N, Integer>();
        for (Map.Entry<N, Integer> entry : slotOf.entrySet()) {
            nodeList.add(entry.getKey());
            comps.put(entry.getKey(), components.componentOf(entry.getValue().intValue()));
        }
        List<Edge<N>> edgeList = new ArrayList<Edge<N>>(aliveEdges);
        for (int i = 0; i < edges.size(); i++) {
            if (edges.get(i).alive) {
                edgeList.add(toEdge(i));
            }
        }
        return new GraphSnapshot<N>(version, nodeList, edgeList, comps);
    }

    // ------------------------------------------------------------------ 变更

    @Override
    public boolean addNode(N node) {
        if (node == null) {
            throw new NullPointerException("node 不能为 null");
        }
        if (slotOf.containsKey(node)) {
            return false;
        }
        int slot;
        if (freeSlots.isEmpty()) {
            slot = keyOf.size();
            keyOf.add(node);
            out.add(new IntList(4));
            in.add(new IntList(4));
        } else {
            slot = freeSlots.removeLast();
            keyOf.set(slot, node);
            out.get(slot).clear();
            in.get(slot).clear();
        }
        slotOf.put(node, Integer.valueOf(slot));
        components.onSlotAdded(slot);
        aliveNodes++;
        componentsDirty = true;
        record(new Event<N>(Event.NODE_ADDED, node, null));
        return true;
    }

    @Override
    public boolean removeNode(N node) {
        Integer slotBox = slotOf.get(node);
        if (slotBox == null) {
            return false;
        }
        int slot = slotBox.intValue();
        // 先拷出来：删除边会改动这两个列表，边遍历边删会错位。
        int[] outgoing = out.get(slot).toArray();
        int[] incoming = in.get(slot).toArray();
        for (int i = 0; i < outgoing.length; i++) {
            removeEdgeById(outgoing[i]);
        }
        for (int i = 0; i < incoming.length; i++) {
            removeEdgeById(incoming[i]);
        }
        slotOf.remove(node);
        keyOf.set(slot, null);
        out.get(slot).clear();
        in.get(slot).clear();
        freeSlots.add(slot);
        components.onSlotRemoved(slot);
        aliveNodes--;
        componentsDirty = true;
        record(new Event<N>(Event.NODE_REMOVED, node, null));
        return true;
    }

    @Override
    public Edge<N> addEdge(N from, N to, EdgeAttrs attrs) {
        if (from == null) {
            throw new NullPointerException("from 不能为 null");
        }
        if (to == null) {
            throw new NullPointerException("to 不能为 null");
        }
        if (attrs == null) {
            throw new NullPointerException("attrs 不能为 null，需要默认值请用 EdgeAttrs.DEFAULT");
        }
        int fromSlot = requireSlot(from);
        int toSlot = requireSlot(to);
        int id = edges.size();
        edges.add(new EdgeRec(fromSlot, toSlot, attrs));
        out.get(fromSlot).add(id);
        in.get(toSlot).add(id);
        aliveEdges++;
        components.onEdgeAdded(id, fromSlot, toSlot);
        componentsDirty = true;
        Edge<N> edge = new Edge<N>(id, from, to, attrs);
        record(new Event<N>(Event.EDGE_ADDED, null, edge));
        return edge;
    }

    @Override
    public boolean removeEdge(Edge<N> edge) {
        if (edge == null) {
            return false;
        }
        if (edge.id < 0 || edge.id >= edges.size()) {
            return false;
        }
        EdgeRec rec = edges.get(edge.id);
        if (!rec.alive) {
            return false;
        }
        Integer fromSlot = slotOf.get(edge.from);
        Integer toSlot = slotOf.get(edge.to);
        if (fromSlot == null || toSlot == null) {
            return false;
        }
        // 句柄的两端必须与记录一致，否则是一个过期句柄，不能让它删掉别的边。
        if (rec.from != fromSlot.intValue() || rec.to != toSlot.intValue()) {
            return false;
        }
        removeEdgeById(edge.id);
        return true;
    }

    @Override
    public boolean containsEdge(Edge<N> edge) {
        if (edge == null || edge.id < 0 || edge.id >= edges.size()) {
            return false;
        }
        EdgeRec rec = edges.get(edge.id);
        if (!rec.alive) {
            return false;
        }
        Integer fromSlot = slotOf.get(edge.from);
        Integer toSlot = slotOf.get(edge.to);
        return fromSlot != null && toSlot != null
                && rec.from == fromSlot.intValue()
                && rec.to == toSlot.intValue();
    }

    @Override
    public void clear() {
        slotOf.clear();
        keyOf.clear();
        out.clear();
        in.clear();
        edges.clear();
        freeSlots.clear();
        aliveNodes = 0;
        aliveEdges = 0;
        components.reset();
        componentsDirty = true;
        pending.clear();
        record(new Event<N>(Event.CLEARED, null, null));
    }

    // ------------------------------------------------------------------ 监听与批量

    @Override
    public void addListener(MutationListener<N> listener) {
        if (listener == null) {
            throw new NullPointerException("listener 不能为 null");
        }
        for (int i = 0; i < listeners.size(); i++) {
            if (listeners.get(i) == listener) {
                return;
            }
        }
        listeners.add(listener);
    }

    @Override
    public boolean removeListener(MutationListener<N> listener) {
        for (int i = 0; i < listeners.size(); i++) {
            if (listeners.get(i) == listener) {
                listeners.remove(i);
                return true;
            }
        }
        return false;
    }

    @Override
    public void beginBatch() {
        batchDepth++;
    }

    @Override
    public void endBatch() {
        if (batchDepth == 0) {
            throw new IllegalStateException("endBatch() 调用次数多于 beginBatch()");
        }
        batchDepth--;
        if (batchDepth == 0) {
            flush();
        }
    }

    // ------------------------------------------------------------------ 内部

    private void removeEdgeById(int id) {
        EdgeRec rec = edges.get(id);
        if (!rec.alive) {
            return;
        }
        boolean wasTree = rec.tree;
        rec.alive = false;
        out.get(rec.from).removeValue(id);
        in.get(rec.to).removeValue(id);
        aliveEdges--;
        components.onEdgeRemoved(id, rec.from, rec.to, wasTree);
        rec.tree = false;
        componentsDirty = true;
        record(new Event<N>(Event.EDGE_REMOVED, null,
                new Edge<N>(id, keyOf.get(rec.from), keyOf.get(rec.to), rec.attrs)));
    }

    private void record(Event<N> event) {
        pending.add(event);
        if (batchDepth == 0) {
            flush();
        }
    }

    private void flush() {
        if (pending.isEmpty()) {
            return;
        }
        version++;
        List<Event<N>> batch = new ArrayList<Event<N>>(pending);
        pending.clear();
        boolean componentsChanged = componentsDirty;
        componentsDirty = false;
        List<MutationListener<N>> targets = new ArrayList<MutationListener<N>>(listeners);
        for (int i = 0; i < batch.size(); i++) {
            dispatch(batch.get(i), targets);
        }
        if (componentsChanged) {
            long current = version;
            for (int i = 0; i < targets.size(); i++) {
                targets.get(i).onComponentsChanged(current);
            }
        }
    }

    private void dispatch(Event<N> event, List<MutationListener<N>> targets) {
        for (int i = 0; i < targets.size(); i++) {
            MutationListener<N> listener = targets.get(i);
            switch (event.kind) {
                case Event.NODE_ADDED:
                    listener.onNodeAdded(event.node);
                    break;
                case Event.NODE_REMOVED:
                    listener.onNodeRemoved(event.node);
                    break;
                case Event.EDGE_ADDED:
                    listener.onEdgeAdded(event.edge);
                    break;
                case Event.EDGE_REMOVED:
                    listener.onEdgeRemoved(event.edge);
                    break;
                case Event.CLEARED:
                    listener.onCleared();
                    break;
                default:
                    throw new IllegalStateException("未知事件类型：" + event.kind);
            }
        }
    }

    private int requireSlot(N node) {
        Integer slot = slotOf.get(node);
        if (slot == null) {
            throw new NoSuchElementException("节点不在图中：" + node);
        }
        return slot.intValue();
    }

    private Edge<N> toEdge(int id) {
        EdgeRec rec = edges.get(id);
        return new Edge<N>(id, keyOf.get(rec.from), keyOf.get(rec.to), rec.attrs);
    }

    // ------------------------------------------------------------------ 内部不变量（测试用）

    /**
     * 校验内部不变量，违反时抛出 {@link AssertionError}。
     *
     * <p>只供测试调用。它检查三件事：</p>
     * <ol>
     *   <li>每个存活节点都有有效的分量标识；</li>
     *   <li>分量记账的节点数、成员表长度、实际节点数三者一致；</li>
     *   <li>被标记为树边的边只连接同一分量，并且在每个分量内构成一棵连通的生成树。</li>
     * </ol>
     *
     * <p>第三条是增量连通性算法的核心前提：只有树边真的张成了整数个分量，
     * "沿树边 BFS 找小侧"才可能是正确的。</p>
     */
    void checkInvariants() {
        Map<Integer, Integer> actualCounts = new LinkedHashMap<Integer, Integer>();
        for (Integer slot : slotOf.values()) {
            int id = components.componentOf(slot.intValue());
            if (id < 0) {
                throw new AssertionError("存活节点 " + keyOf.get(slot.intValue()) + " 的分量标识为 -1");
            }
            Integer key = Integer.valueOf(id);
            Integer previous = actualCounts.get(key);
            actualCounts.put(key, Integer.valueOf(previous == null ? 1 : previous.intValue() + 1));
        }
        for (Map.Entry<Integer, Integer> entry : actualCounts.entrySet()) {
            int id = entry.getKey().intValue();
            int expected = entry.getValue().intValue();
            if (components.componentSize(id) != expected) {
                throw new AssertionError("分量 " + id + " 记账节点数 " + components.componentSize(id)
                        + " 与实际 " + expected + " 不一致");
            }
            if (components.memberCount(id) != expected) {
                throw new AssertionError("分量 " + id + " 成员表长度 " + components.memberCount(id)
                        + " 与实际 " + expected + " 不一致");
            }
        }

        List<List<Integer>> treeNeighbors = new ArrayList<List<Integer>>();
        for (int i = 0; i < keyOf.size(); i++) {
            treeNeighbors.add(new ArrayList<Integer>());
        }
        Map<Integer, Integer> treeEdgeCount = new LinkedHashMap<Integer, Integer>();
        for (int id = 0; id < edges.size(); id++) {
            EdgeRec rec = edges.get(id);
            if (!rec.alive || !rec.tree) {
                continue;
            }
            int fromComponent = components.componentOf(rec.from);
            int toComponent = components.componentOf(rec.to);
            if (fromComponent != toComponent) {
                throw new AssertionError("树边 #" + id + " 跨越了分量 " + fromComponent + " 与 " + toComponent);
            }
            Integer key = Integer.valueOf(fromComponent);
            Integer previous = treeEdgeCount.get(key);
            treeEdgeCount.put(key, Integer.valueOf(previous == null ? 1 : previous.intValue() + 1));
            treeNeighbors.get(rec.from).add(Integer.valueOf(rec.to));
            treeNeighbors.get(rec.to).add(Integer.valueOf(rec.from));
        }

        // 生成森林里一个分量必须恰好有 (节点数 - 1) 条树边：少了不连通，多了就有环。
        // 有环时"删树边后两侧分开"这个前提失效，而连通性检查依然能通过——
        // 所以这一条必须单独验。
        for (Map.Entry<Integer, Integer> entry : actualCounts.entrySet()) {
            int id = entry.getKey().intValue();
            int nodes = entry.getValue().intValue();
            Integer counted = treeEdgeCount.get(Integer.valueOf(id));
            int treeEdges = counted == null ? 0 : counted.intValue();
            if (treeEdges != nodes - 1) {
                throw new AssertionError("分量 " + id + " 有 " + nodes + " 个节点但 " + treeEdges
                        + " 条树边，生成森林" + (treeEdges > nodes - 1 ? "存在环" : "不连通"));
            }
        }

        Map<Integer, Integer> componentRepresentative = new LinkedHashMap<Integer, Integer>();
        for (Integer slot : slotOf.values()) {
            int id = components.componentOf(slot.intValue());
            Integer key = Integer.valueOf(id);
            if (!componentRepresentative.containsKey(key)) {
                componentRepresentative.put(key, slot);
            }
        }
        for (Map.Entry<Integer, Integer> entry : componentRepresentative.entrySet()) {
            int id = entry.getKey().intValue();
            int start = entry.getValue().intValue();
            Set<Integer> reached = new LinkedHashSet<Integer>();
            List<Integer> stack = new ArrayList<Integer>();
            stack.add(Integer.valueOf(start));
            reached.add(Integer.valueOf(start));
            while (!stack.isEmpty()) {
                int current = stack.remove(stack.size() - 1).intValue();
                List<Integer> neighbors = treeNeighbors.get(current);
                for (int i = 0; i < neighbors.size(); i++) {
                    Integer next = neighbors.get(i);
                    if (reached.add(next)) {
                        stack.add(next);
                    }
                }
            }
            int expected = actualCounts.get(Integer.valueOf(id)).intValue();
            if (reached.size() != expected) {
                throw new AssertionError("分量 " + id + " 的树边只覆盖了 " + reached.size()
                        + " 个节点，应有 " + expected + " 个——生成森林没有张成该分量");
            }
        }
    }
}
