package com.bandybus.topolib.core;

import com.bandybus.topolib.api.ConnectDirection;
import com.bandybus.topolib.api.ConnectPolicy;
import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.DataView;
import com.bandybus.topolib.api.MemoryDataView;
import com.bandybus.topolib.api.NodeFilter;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.api.NetworkId;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.graph.Edge;
import com.bandybus.topolib.graph.EdgeAttrs;
import com.bandybus.topolib.graph.SimpleGraph;
import com.bandybus.topolib.graph.alloc.WaterFillingAllocator;
import com.bandybus.topolib.graph.spatial.SpatialHashIndex;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * 拓扑引擎：把图结构、网络身份、连接判定与资源结算组装起来。
 *
 * <p><b>结算模型（v0.2）</b>：两阶段 + 网络缓冲。{@link NodeRole#ACCEPT} /
 * {@link NodeRole#WIRELESS_TX} 节点把<b>入边邻居</b>的资源收进网络缓冲；
 * {@link NodeRole#OFFER} / {@link NodeRole#WIRELESS_RX} 节点把缓冲按最大最小公平
 * 发给<b>出边邻居</b>。{@code RELAY} 仍未实现，只参与连接方向推导。</p>
 *
 * <p><b>结构变更的开销</b>：每次注册、注销、连接、断开之后都会重新协调一次网络归属，
 * 代价是 {@code O(节点数)}。这样做是为了正确性优先；等确有性能压力再改成增量协调。</p>
 *
 * <p><b>确定性</b>：所有遍历都按位置排序，协调过程不使用随机数，因此同样的操作序列
 * 必然得到同样的网络划分与标识。</p>
 *
 * <p>非线程安全：所有调用都应在服务端主线程。</p>
 */
public final class Topology {

    private static final long UNLIMITED = 0L;

    /** 自动扫描建立的边：其余属性取默认，只有 auto 置位。 */
    private static final EdgeAttrs AUTO_ATTRS =
            new EdgeAttrs(0L, 0L, 0, 0, 0, 0, true, true);

    /** 一次扫描里单个扫描器最多建立多少条自动连接，防止大范围扫描卡死。 */
    private static final int MAX_AUTO_LINKS_PER_SCAN = 64;

    private final NodeTypes types;
    private final ConnectPolicy policy;
    private final WorldAccess world;
    private final TopologySettings settings;

    private final SimpleGraph<NodePos> graph = new SimpleGraph<NodePos>();

    /** 节点位置索引；自动扫描靠它做范围查询，避免每次扫描都遍历全部节点。 */
    private final SpatialHashIndex<NodePos> index = new SpatialHashIndex<NodePos>(16.0);
    private final Map<NodePos, NodeState> states = new LinkedHashMap<NodePos, NodeState>();
    private Map<NetworkId, Network> networks = new LinkedHashMap<NetworkId, Network>();
    private Map<NodePos, NetworkId> assignment = new LinkedHashMap<NodePos, NetworkId>();
    private long nextNetworkId;
    private long topologyVersion;

    public Topology(NodeTypes types, ConnectPolicy policy, WorldAccess world, TopologySettings settings) {
        if (types == null) {
            throw new NullPointerException("types 不能为 null");
        }
        if (policy == null) {
            throw new NullPointerException("policy 不能为 null");
        }
        if (world == null) {
            throw new NullPointerException("world 不能为 null");
        }
        if (settings == null) {
            throw new NullPointerException("settings 不能为 null");
        }
        this.types = types;
        this.policy = policy;
        this.world = world;
        this.settings = settings;
    }

    // ------------------------------------------------------------------ 注册

    /**
     * 登记一个节点。
     *
     * @return 该位置此前没有节点时为 {@code true}
     * @throws IllegalStateException 节点类型未注册
     */
    public boolean register(NodePos pos, NodeType type, UUID owner, NodeSettings nodeSettings) {
        if (pos == null) {
            throw new NullPointerException("pos 不能为 null");
        }
        if (type == null) {
            throw new NullPointerException("type 不能为 null");
        }
        if (nodeSettings == null) {
            throw new NullPointerException("settings 不能为 null");
        }
        if (!types.contains(type.id())) {
            throw new IllegalStateException("节点类型未注册：" + type.id());
        }
        if (states.containsKey(pos)) {
            return false;
        }
        // 以注册表里的实例为准：调用方传进来的可能只是"等价的另一个对象"，
        // 统一用注册表那份可以避免同一类型出现两套默认设置。
        NodeType resolved = types.require(type.id());
        states.put(pos, new NodeState(pos, resolved, nodeSettings, owner));
        graph.addNode(pos);
        index.update(pos, pos.x(), pos.y(), pos.z());
        reconcile();
        return true;
    }

    /**
     * 用类型的默认设置登记节点。
     */
    public boolean register(NodePos pos, NodeType type, UUID owner) {
        return register(pos, type, owner, type.defaultSettings());
    }

    /** 注销节点及其全部连接。 */
    public boolean unregister(NodePos pos) {
        if (pos == null) {
            return false;
        }
        if (!states.containsKey(pos)) {
            return false;
        }
        removeNodeInternal(pos);
        reconcile();
        return true;
    }

    private void removeNodeInternal(NodePos pos) {
        states.remove(pos);
        graph.removeNode(pos);
        index.remove(pos);
    }

    // ------------------------------------------------------------------ 查询

    public boolean isRegistered(NodePos pos) {
        return pos != null && states.containsKey(pos);
    }

    /** 该位置的节点类型；未登记返回 null。 */
    public NodeType typeAt(NodePos pos) {
        NodeState state = states.get(pos);
        return state == null ? null : state.type();
    }

    /** 该位置的节点设置；未登记返回 null。 */
    public NodeSettings settingsAt(NodePos pos) {
        NodeState state = states.get(pos);
        return state == null ? null : state.settings();
    }

    /** 该位置的归属者；未登记或无主返回 null。 */
    public UUID ownerAt(NodePos pos) {
        NodeState state = states.get(pos);
        return state == null ? null : state.owner();
    }

    /** 修改节点设置；未登记返回 false。 */
    public boolean updateSettings(NodePos pos, NodeSettings nodeSettings) {
        if (pos == null || nodeSettings == null) {
            return false;
        }
        NodeState state = states.get(pos);
        if (state == null) {
            return false;
        }
        states.put(pos, state.withSettings(nodeSettings));
        topologyVersion++;
        return true;
    }

    /** 全部已登记节点，按位置排序。 */
    public Set<NodePos> nodes() {
        List<NodePos> sorted = sortedStates();
        return Collections.unmodifiableSet(new LinkedHashSet<NodePos>(sorted));
    }

    public int nodeCount() {
        return states.size();
    }

    /** 全部网络，按标识排序。 */
    public Collection<Network> networks() {
        List<NetworkId> ids = sortedNetworkIds();
        List<Network> result = new ArrayList<Network>(ids.size());
        for (int i = 0; i < ids.size(); i++) {
            Network network = networks.get(ids.get(i));
            if (network != null) {
                result.add(network);
            }
        }
        return Collections.unmodifiableList(result);
    }

    /** 该位置所属网络；未登记返回 null。 */
    public Network networkAt(NodePos pos) {
        NetworkId id = assignment.get(pos);
        return id == null ? null : networks.get(id);
    }

    /** 结构版本号；每次注册、注销、连接、断开、改设置都会加一。 */
    public long version() {
        return topologyVersion;
    }

    // ------------------------------------------------------------------ 连接

    /**
     * 连接两个节点。
     *
     * <p>依次检查：自连、节点存在、两侧过滤器、类型方向、资源一致性、网络容量上限。
     * 任何一步不通过都返回具体原因而不是笼统的失败。</p>
     */
    public ConnectResult connect(NodePos a, NodePos b) {
        return connectInternal(a, b, false);
    }

    /**
     * 连接的内部实现。
     *
     * @param auto 是否由自动扫描建立；自动建立的边会被后续扫描回收，手动边不会
     */
    private ConnectResult connectInternal(NodePos a, NodePos b, boolean auto) {
        if (a == null || b == null) {
            throw new NullPointerException("位置参数不能为 null");
        }
        if (a.equals(b)) {
            return ConnectResult.SAME_NODE;
        }
        if (!a.dimension().equals(b.dimension())) {
            // v0.1 不支持跨维度：结算只在单个维度内进行，允许跨维度连接会让
            // 另一侧的容器在结算时被当成"取不到"而误注销。
            return ConnectResult.DIMENSION_MISMATCH;
        }
        NodeState first = states.get(a);
        NodeState second = states.get(b);
        if (first == null || second == null) {
            return ConnectResult.INVALID_NODE;
        }

        NodeFilter firstFilter = first.type().defaultFilter();
        NodeFilter secondFilter = second.type().defaultFilter();
        if (!firstFilter.canConnect(first, second) || !secondFilter.canConnect(second, first)) {
            return ConnectResult.FILTERED;
        }

        List<ConnectDirection> plan = policy.plan(first.type(), second.type());
        if (plan.isEmpty()) {
            return ConnectResult.INVALID_PAIR;
        }

        ResourceStorage firstStorage = world.storageAt(a);
        ResourceStorage secondStorage = world.storageAt(b);
        if (firstStorage != null && secondStorage != null
                && !firstStorage.key().equals(secondStorage.key())) {
            return ConnectResult.RESOURCE_MISMATCH;
        }

        int componentA = graph.componentId(a);
        int componentB = graph.componentId(b);
        if (componentA != componentB) {
            // 强源唯一：合并后如果出现两个无限源就拒绝。弱源（普通容器）不限制。
            int strong = countStrongSources(nodesOfComponent(componentA))
                    + countStrongSources(nodesOfComponent(componentB));
            if (strong > 1) {
                return ConnectResult.STRONG_SOURCE_LIMIT;
            }
        }

        int limit = settings.maxNodesPerNetwork();
        if (limit > 0 && mergedComponentSize(a, b) > limit) {
            return ConnectResult.LIMIT_REACHED;
        }

        boolean added = false;
        graph.beginBatch();
        try {
            for (int i = 0; i < plan.size(); i++) {
                ConnectDirection direction = plan.get(i);
                NodePos from = direction == ConnectDirection.A_TO_B ? a : b;
                NodePos to = direction == ConnectDirection.A_TO_B ? b : a;
                if (!graph.edgesBetween(from, to).isEmpty()) {
                    continue;
                }
                graph.addEdge(from, to, auto ? AUTO_ATTRS : EdgeAttrs.DEFAULT);
                added = true;
            }
        } finally {
            graph.endBatch();
        }

        if (!added) {
            return ConnectResult.ALREADY;
        }
        reconcile();
        return ConnectResult.OK;
    }

    /** 断开两个节点之间的全部直接连接。 */
    public boolean disconnect(NodePos a, NodePos b) {
        if (a == null || b == null) {
            throw new NullPointerException("位置参数不能为 null");
        }
        if (a.equals(b)) {
            return false;
        }
        // 任一端还没进图时必须直接返回 false。
        // 实测踩到过：附属拿一个未注册的位置来断开，removeEdges 里
        // graph.edgesBetween 会抛 NoSuchElementException，把服务端 tick 打崩。
        if (!states.containsKey(a) || !states.containsKey(b)) {
            return false;
        }
        boolean removed = removeEdges(a, b);
        if (!removed) {
            return false;
        }
        reconcile();
        return true;
    }

    /** 两个节点之间是否存在直接连接（任一方向）。 */
    public boolean isDirectlyLinked(NodePos a, NodePos b) {
        if (a == null || b == null || !states.containsKey(a) || !states.containsKey(b)) {
            return false;
        }
        return !graph.edgesBetween(a, b).isEmpty() || !graph.edgesBetween(b, a).isEmpty();
    }

    /**
     * 从该节点指出的全部连接。
     *
     * <p>给界面与命令用：它们需要看到方向与边属性，而不只是"连没连"。</p>
     */
    public List<Edge<NodePos>> linksFrom(NodePos pos) {
        if (pos == null || !states.containsKey(pos)) {
            return Collections.emptyList();
        }
        return graph.outEdges(pos);
    }

    /**
     * 从该位置出发能找到的邻居（去重、按位置排序）。
     *
     * <p>界面需要把"输出 / 输入 / 互联"分开显示，所以这里把出边与入边分开暴露，
     * 由调用方合并判定方向。核心层不替界面决定怎么展示。</p>
     */
    public List<NodePos> successorsOf(NodePos pos) {
        if (pos == null || !states.containsKey(pos)) {
            return Collections.emptyList();
        }
        List<NodePos> values = new ArrayList<NodePos>(graph.successors(pos));
        Collections.sort(values);
        return values;
    }

    /** 能到达该位置的邻居（去重、按位置排序）。 */
    public List<NodePos> predecessorsOf(NodePos pos) {
        if (pos == null || !states.containsKey(pos)) {
            return Collections.emptyList();
        }
        List<NodePos> values = new ArrayList<NodePos>(graph.predecessors(pos));
        Collections.sort(values);
        return values;
    }

    private boolean removeEdges(NodePos a, NodePos b) {
        boolean removed = false;
        List<Edge<NodePos>> forward = graph.edgesBetween(a, b);
        for (int i = 0; i < forward.size(); i++) {
            removed |= graph.removeEdge(forward.get(i));
        }
        List<Edge<NodePos>> backward = graph.edgesBetween(b, a);
        for (int i = 0; i < backward.size(); i++) {
            removed |= graph.removeEdge(backward.get(i));
        }
        return removed;
    }

    // ------------------------------------------------------------------ 网络缓冲的对外存取

    /**
     * 往该位置所属网络的缓冲里存资源。
     *
     * <p><b>为什么需要这个口</b>：真实附属里的信标会把自己抽到的资源塞进网络缓冲，
     * 锚点再取出来——这是它们的核心玩法，不是结算管线的内部细节。没有这个口，
     * 附属就没法把"缓冲"这一层交给引擎。</p>
     *
     * @param capacity 调用方自己的容量上限；{@code <= 0} 表示只受网络容量约束
     * @return 实际存入量
     */
    public long deposit(NodePos pos, long amount, long capacity) {
        if (pos == null || amount <= 0L) {
            return 0L;
        }
        NetworkId id = assignment.get(pos);
        Network network = id == null ? null : networks.get(id);
        if (network == null) {
            return 0L;
        }
        long limit = network.capacity();
        if (capacity > 0L) {
            limit = Math.min(limit, capacity);
        }
        long space = limit - network.buffer();
        if (space <= 0L) {
            return 0L;
        }
        long stored = Math.min(space, amount);
        networks.put(id, network.withBuffer(network.buffer() + stored));
        topologyVersion++;
        return stored;
    }

    /**
     * 从该位置所属网络的缓冲里取资源。
     *
     * @return 实际取出量
     */
    public long withdraw(NodePos pos, long amount) {
        if (pos == null || amount <= 0L) {
            return 0L;
        }
        NetworkId id = assignment.get(pos);
        Network network = id == null ? null : networks.get(id);
        if (network == null) {
            return 0L;
        }
        long taken = Math.min(network.buffer(), amount);
        if (taken <= 0L) {
            return 0L;
        }
        networks.put(id, network.withBuffer(network.buffer() - taken));
        topologyVersion++;
        return taken;
    }

    /**
     * 删除该节点上的全部自动连接（两个方向），手动连接保留。
     *
     * <p>对应附属界面里的「重置自动连接」：扫描建立的关系可以一键清掉，
     * 但玩家手动连的边不该被误删。</p>
     *
     * @return 删除的边数
     */
    public int clearAutoLinks(NodePos pos) {
        if (pos == null || !states.containsKey(pos)) {
            return 0;
        }
        int removed = 0;
        List<Edge<NodePos>> out = new ArrayList<Edge<NodePos>>(graph.outEdges(pos));
        for (int i = 0; i < out.size(); i++) {
            if (out.get(i).attrs.auto && graph.removeEdge(out.get(i))) {
                removed++;
            }
        }
        List<Edge<NodePos>> in = new ArrayList<Edge<NodePos>>(graph.inEdges(pos));
        for (int i = 0; i < in.size(); i++) {
            if (in.get(i).attrs.auto && graph.removeEdge(in.get(i))) {
                removed++;
            }
        }
        if (removed > 0) {
            reconcile();
        }
        return removed;
    }

    /**
     * 建立一条<b>自动</b>连接（边属性 {@code auto = true}）。
     *
     * <p>与 {@link #connect} 的区别只有边的标记：自动边可以被 {@link #clearAutoLinks}
     * 和 {@link #disconnectAuto} 回收，手动边不会。判定规则完全一致——
     * 自动连接不是特权通道。</p>
     */
    public ConnectResult connectAuto(NodePos a, NodePos b) {
        return connectInternal(a, b, true);
    }

    /**
     * 断开两个节点之间的<b>自动</b>连接；手动连接不受影响。
     *
     * @return 是否真的删掉了自动边
     */
    public boolean disconnectAuto(NodePos a, NodePos b) {
        if (a == null || b == null || a.equals(b)) {
            return false;
        }
        boolean removed = false;
        List<Edge<NodePos>> forward = new ArrayList<Edge<NodePos>>(graph.edgesBetween(a, b));
        for (int i = 0; i < forward.size(); i++) {
            if (forward.get(i).attrs.auto && graph.removeEdge(forward.get(i))) {
                removed = true;
            }
        }
        List<Edge<NodePos>> backward = new ArrayList<Edge<NodePos>>(graph.edgesBetween(b, a));
        for (int i = 0; i < backward.size(); i++) {
            if (backward.get(i).attrs.auto && graph.removeEdge(backward.get(i))) {
                removed = true;
            }
        }
        if (removed) {
            reconcile();
        }
        return removed;
    }

    /** 两个节点之间的连接里是否有自动边。 */
    public boolean isAutoLink(NodePos a, NodePos b) {
        if (a == null || b == null) {
            return false;
        }
        List<Edge<NodePos>> forward = graph.edgesBetween(a, b);
        for (int i = 0; i < forward.size(); i++) {
            if (forward.get(i).attrs.auto) {
                return true;
            }
        }
        List<Edge<NodePos>> backward = graph.edgesBetween(b, a);
        for (int i = 0; i < backward.size(); i++) {
            if (backward.get(i).attrs.auto) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ 自动扫描

    /**
     * 做一次自动扫描。
     *
     * <p>具备 {@link NodeRole#SCANNER} 且设置了范围的节点，会在自己的范围盒内查找候选，
     * 通过连接策略与过滤器后建立<b>自动连接</b>（边属性 {@code auto = true}）。
     * 已经不在范围内的目标，其自动连接会被回收；<b>手动建立的连接不会被动</b>。</p>
     *
     * <p><b>调用节奏由调用方决定</b>：引擎不内置节拍，加载器每若干 tick 调一次即可。
     * 这样扫描频率不会被硬编码进内核，测试也能精确控制扫描时机。</p>
     *
     * <p>候选按位置排序、单次每个扫描器最多建 {@value #MAX_AUTO_LINKS_PER_SCAN} 条，
     * 保证同样的状态得到同样的结果。</p>
     *
     * @return 本次新增与删除的连接条数之和
     */
    public int scan() {
        int changed = 0;
        List<NodePos> sorted = sortedStates();
        for (int i = 0; i < sorted.size(); i++) {
            NodePos scanner = sorted.get(i);
            NodeState state = states.get(scanner);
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
            changed += scanOne(scanner, state);
        }
        if (changed > 0) {
            reconcile();
        }
        return changed;
    }

    private int scanOne(NodePos scanner, NodeState state) {
        int rx = Math.max(0, state.settings().rangeX());
        int ry = Math.max(0, state.settings().rangeY());
        int rz = Math.max(0, state.settings().rangeZ());
        TreeSet<NodePos> candidates = candidatesInBox(scanner, rx, ry, rz);

        int changed = 0;
        List<Edge<NodePos>> out = graph.outEdges(scanner);
        for (int i = 0; i < out.size(); i++) {
            Edge<NodePos> edge = out.get(i);
            if (!edge.attrs.auto) {
                continue;
            }
            if (!states.containsKey(edge.to) || !candidates.contains(edge.to)) {
                if (graph.removeEdge(edge)) {
                    changed++;
                }
            }
        }

        int added = 0;
        for (NodePos target : candidates) {
            if (added >= MAX_AUTO_LINKS_PER_SCAN) {
                break;
            }
            if (!graph.edgesBetween(scanner, target).isEmpty()
                    || !graph.edgesBetween(target, scanner).isEmpty()) {
                continue;
            }
            if (connectInternal(scanner, target, true) == ConnectResult.OK) {
                added++;
                changed++;
            }
        }
        return changed;
    }

    /** 范围盒内的候选节点，按位置排序；排除自身、未加载与不承载资源的节点。 */
    private TreeSet<NodePos> candidatesInBox(NodePos scanner, int rx, int ry, int rz) {
        double radius = Math.sqrt((double) rx * rx + (double) ry * ry + (double) rz * rz);
        List<NodePos> raw = index.query(scanner.x(), scanner.y(), scanner.z(), radius);
        TreeSet<NodePos> result = new TreeSet<NodePos>();
        for (int i = 0; i < raw.size(); i++) {
            NodePos candidate = raw.get(i);
            if (candidate.equals(scanner)) {
                continue;
            }
            if (!candidate.dimension().equals(scanner.dimension())) {
                continue;
            }
            if (Math.abs(candidate.x() - scanner.x()) > rx
                    || Math.abs(candidate.y() - scanner.y()) > ry
                    || Math.abs(candidate.z() - scanner.z()) > rz) {
                continue;
            }
            if (!world.isLoaded(candidate) || world.storageAt(candidate) == null) {
                // 不承载资源的节点（纯代理）不参与扫描，否则会在代理之间乱建边
                continue;
            }
            result.add(candidate);
        }
        return result;
    }

    // ------------------------------------------------------------------ 结算

    /**
     * 结算一 tick。
     *
     * <p><b>两阶段模型（v0.2）</b>：</p>
     * <ol>
     *   <li><b>收集</b>：具备 {@link NodeRole#ACCEPT} / {@link NodeRole#WIRELESS_TX} 的节点
     *       从<b>自己的入边邻居</b>抽取资源，放进所属网络的缓冲。</li>
     *   <li><b>分发</b>：具备 {@link NodeRole#OFFER} / {@link NodeRole#WIRELESS_RX} 的节点
     *       从网络缓冲取出资源，按最大最小公平分给<b>自己的出边邻居</b>。</li>
     * </ol>
     *
     * <p>为什么要先汇聚再分散、而不是点对点直传：真实消费者的连线是局部的
     * （信标只连自己的井、锚点只连自己的池）。把整个连通分量当成全连接池，
     * 会让"只连到信标 A 的井被信标 B 抽走"，行为就变了。</p>
     *
     * <p><b>强源唯一</b>：一个网络最多允许一个无限源
     * （{@link ResourceStorage#creative()}）。连边时会拒绝第二个；若通过读档等途径
     * 出现了多个，结算时只让位置最小的那个参与，并由诊断报告出来。</p>
     */
    public TransferReport settle() {
        long moved = 0L;
        int collectorTotal = 0;
        int distributorTotal = 0;
        Map<NetworkId, Long> perNetwork = new LinkedHashMap<NetworkId, Long>();
        List<NodePos> broken = new ArrayList<NodePos>();

        List<NetworkId> ids = sortedNetworkIds();
        for (int i = 0; i < ids.size(); i++) {
            NetworkId id = ids.get(i);
            Network network = networks.get(id);
            if (network == null) {
                continue;
            }
            List<NodePos> members = nodesOfNetwork(id);
            if (members.isEmpty()) {
                continue;
            }

            NodePos chosenStrong = electStrongSource(members);
            long capacity = network.capacity();
            long buffer = collect(members, chosenStrong, network.buffer(), capacity, broken);
            long[] distributed = distribute(members, buffer, broken);
            long inserted = distributed[0];
            buffer = distributed[1];

            networks.put(id, network.withBuffer(buffer));
            if (inserted > 0L) {
                perNetwork.put(id, Long.valueOf(inserted));
                moved += inserted;
            }
            collectorTotal += countRoles(members, NodeRole.ACCEPT, NodeRole.WIRELESS_TX);
            distributorTotal += countRoles(members, NodeRole.OFFER, NodeRole.WIRELESS_RX);
        }

        if (!broken.isEmpty()) {
            for (int i = 0; i < broken.size(); i++) {
                removeNodeInternal(broken.get(i));
            }
            reconcile();
        }
        return new TransferReport(moved, collectorTotal, distributorTotal, perNetwork);
    }

    /** 第一阶段：收集。返回新的缓冲量。 */
    private long collect(List<NodePos> members, NodePos chosenStrong,
                         long buffer, long capacity, List<NodePos> broken) {
        for (int m = 0; m < members.size(); m++) {
            NodePos node = members.get(m);
            NodeState state = states.get(node);
            if (state == null || !state.settings().enabled()) {
                continue;
            }
            if (!world.isLoaded(node)) {
                // 收集方自己没加载就不该动手：否则会替一个不存在的接收方把源抽干，
                // 资源卡在缓冲里，玩家回来时才发现源空了
                continue;
            }
            if (!state.type().hasRole(NodeRole.ACCEPT)
                    && !state.type().hasRole(NodeRole.WIRELESS_TX)) {
                continue;
            }
            long limit = transferLimit(state);
            long remaining = limit;
            List<NodePos> suppliers = graph.predecessors(node);
            for (int s = 0; s < suppliers.size(); s++) {
                NodePos supplier = suppliers.get(s);
                if (!world.isLoaded(supplier)) {
                    continue;
                }
                ResourceStorage storage = world.storageAt(supplier);
                if (storage == null) {
                    // 邻居不是容器（例如另一个代理），跳过；这不代表它失效
                    continue;
                }
                if (!storage.valid()) {
                    broken.add(supplier);
                    continue;
                }
                if (storage.creative() && !supplier.equals(chosenStrong)) {
                    // 强源唯一：本网络已经选了别的强源，这一个不参与
                    continue;
                }
                long space = capacity - buffer;
                if (space <= 0L) {
                    return buffer;
                }
                long want = space;
                if (limit != UNLIMITED) {
                    want = Math.min(want, remaining);
                    if (want <= 0L) {
                        break;
                    }
                }
                long got = storage.extract(want, false);
                if (got < 0L || got > want) {
                    throw new IllegalStateException(
                            "容器 extract 返回越界值：" + got + "（请求 " + want + "）");
                }
                buffer += got;
                if (limit != UNLIMITED) {
                    remaining -= got;
                }
            }
        }
        return buffer;
    }

    /** 第二阶段：分发。返回 {实际分发量, 剩余缓冲}。 */
    private long[] distribute(List<NodePos> members, long buffer, List<NodePos> broken) {
        long insertedTotal = 0L;
        long available = buffer;

        for (int m = 0; m < members.size() && available > 0L; m++) {
            NodePos node = members.get(m);
            NodeState state = states.get(node);
            if (state == null || !state.settings().enabled()) {
                continue;
            }
            if (!world.isLoaded(node)) {
                // 分发方没加载就别动缓冲，否则资源会在无人接手时被算作"已分发"
                continue;
            }
            if (!state.type().hasRole(NodeRole.OFFER)
                    && !state.type().hasRole(NodeRole.WIRELESS_RX)) {
                continue;
            }

            List<ResourceStorage> storages = new ArrayList<ResourceStorage>();
            List<NodePos> targets = graph.successors(node);
            for (int t = 0; t < targets.size(); t++) {
                NodePos target = targets.get(t);
                if (!world.isLoaded(target)) {
                    continue;
                }
                ResourceStorage storage = world.storageAt(target);
                if (storage == null) {
                    continue;
                }
                if (!storage.valid()) {
                    broken.add(target);
                    continue;
                }
                storages.add(storage);
            }
            int count = storages.size();
            if (count == 0) {
                continue;
            }

            long[] demands = new long[count];
            long[] limits = new long[count];
            long totalDemand = 0L;
            for (int i = 0; i < count; i++) {
                long space = Math.max(0L, storages.get(i).space());
                long accepted = storages.get(i).insert(space, true);
                if (accepted < 0L || accepted > space) {
                    throw new IllegalStateException("容器 insert(simulate) 返回越界值："
                            + accepted + "（请求 " + space + "）");
                }
                demands[i] = accepted;
                limits[i] = UNLIMITED;
                totalDemand += accepted;
            }
            if (totalDemand == 0L) {
                continue;
            }

            long budget = available;
            long limit = transferLimit(state);
            if (limit != UNLIMITED) {
                budget = Math.min(budget, limit);
            }
            budget = Math.min(budget, totalDemand);
            if (budget <= 0L) {
                continue;
            }

            long[] allocation = WaterFillingAllocator.allocate(demands, limits, budget);
            long movedHere = 0L;
            for (int i = 0; i < count; i++) {
                if (allocation[i] <= 0L) {
                    continue;
                }
                long got = storages.get(i).insert(allocation[i], false);
                if (got < 0L || got > allocation[i]) {
                    throw new IllegalStateException("容器 insert 返回越界值："
                            + got + "（请求 " + allocation[i] + "）");
                }
                movedHere += got;
            }
            available -= movedHere;
            insertedTotal += movedHere;
        }
        return new long[]{insertedTotal, available};
    }

    /** 一个网络里唯一允许参与的无限源；没有则返回 null。成员已按位置排序，因此结果确定。 */
    private NodePos electStrongSource(List<NodePos> members) {
        for (int i = 0; i < members.size(); i++) {
            NodePos pos = members.get(i);
            if (isStrongSource(pos)) {
                return pos;
            }
        }
        return null;
    }

    private boolean isStrongSource(NodePos pos) {
        if (!world.isLoaded(pos)) {
            return false;
        }
        ResourceStorage storage = world.storageAt(pos);
        return storage != null && storage.valid() && storage.creative();
    }

    /** 统计一组节点里的无限源个数；未加载的位置无法判断，按"不是"处理。 */
    private int countStrongSources(List<NodePos> members) {
        int count = 0;
        for (int i = 0; i < members.size(); i++) {
            if (isStrongSource(members.get(i))) {
                count++;
            }
        }
        return count;
    }

    private int countRoles(List<NodePos> members, NodeRole first, NodeRole second) {
        int count = 0;
        for (int i = 0; i < members.size(); i++) {
            NodeState state = states.get(members.get(i));
            if (state != null && (state.type().hasRole(first) || state.type().hasRole(second))) {
                count++;
            }
        }
        return count;
    }

    private long transferLimit(NodeState state) {
        int rate = state.settings().effectiveRate(settings.defaultTransferRate());
        return rate <= 0 ? UNLIMITED : rate;
    }

    // ------------------------------------------------------------------ 诊断

    /** 生成当前诊断列表，按问题类型与位置排序。 */
    public List<Diagnostic> diagnose() {
        List<Diagnostic> result = new ArrayList<Diagnostic>();
        List<NodePos> sorted = sortedStates();

        for (int i = 0; i < sorted.size(); i++) {
            NodePos pos = sorted.get(i);
            NodeState state = states.get(pos);
            if (state == null) {
                continue;
            }
            if (!world.isLoaded(pos)) {
                // 未加载不算故障；否则玩家一走远，诊断里就全是"容器失效"
                continue;
            }
            ResourceStorage storage = world.storageAt(pos);
            if (storage == null || !storage.valid()) {
                result.add(new Diagnostic(Diagnostic.Kind.INVALID_CONTAINER, pos,
                        "位置上取不到有效的资源容器"));
                continue;
            }
            if (graph.neighbors(pos).isEmpty()) {
                result.add(new Diagnostic(Diagnostic.Kind.ORPHAN_NODE, pos, "节点没有任何连接"));
            }
        }

        List<NetworkId> ids = sortedNetworkIds();
        for (int i = 0; i < ids.size(); i++) {
            NetworkId id = ids.get(i);
            List<NodePos> members = nodesOfNetwork(id);
            ResourceKey resource = null;
            for (int m = 0; m < members.size(); m++) {
                NodePos pos = members.get(m);
                ResourceStorage storage = world.storageAt(pos);
                if (storage == null || !storage.valid()) {
                    continue;
                }
                if (resource == null) {
                    resource = storage.key();
                } else if (!resource.equals(storage.key())) {
                    result.add(new Diagnostic(Diagnostic.Kind.RESOURCE_MISMATCH, pos,
                            "网络 " + id + " 同时承载 " + resource + " 与 " + storage.key()));
                    break;
                }
            }

            NodePos firstStrong = null;
            NodePos extraStrong = null;
            for (int m = 0; m < members.size(); m++) {
                NodePos pos = members.get(m);
                if (!isStrongSource(pos)) {
                    continue;
                }
                if (firstStrong == null) {
                    firstStrong = pos;
                } else {
                    extraStrong = pos;
                    break;
                }
            }
            if (extraStrong != null) {
                result.add(new Diagnostic(Diagnostic.Kind.STRONG_SOURCE_MULTIPLE, extraStrong,
                        "网络 " + id + " 存在多个无限源；结算只会让 " + firstStrong + " 参与"));
            }
        }
        return result;
    }

    // ------------------------------------------------------------------ 持久化

    /** 当前存档格式版本。 */
    public static final int DATA_VERSION = 1;

    private static final String KEY_DATA_VERSION = "dataVersion";
    private static final String KEY_NEXT_NETWORK = "nextNetworkId";
    private static final String KEY_NODES = "nodes";
    private static final String KEY_LINKS = "links";
    private static final String KEY_NETWORKS = "networks";
    private static final String KEY_TYPE = "type";
    private static final String KEY_DIM = "dim";
    private static final String KEY_X = "x";
    private static final String KEY_Y = "y";
    private static final String KEY_Z = "z";
    private static final String KEY_OWNER = "owner";
    private static final String KEY_NETWORK_ID = "network";
    private static final String KEY_SETTINGS = "settings";
    private static final String KEY_FROM = "from";
    private static final String KEY_TO = "to";
    private static final String KEY_ID = "id";
    private static final String KEY_NAME = "name";
    private static final String KEY_BUFFER = "buffer";
    private static final String KEY_CAPACITY = "capacity";
    private static final String KEY_PRIORITY = "priority";
    private static final String KEY_EDGE_CAPACITY = "edgeCapacity";
    private static final String KEY_EDGE_RATE = "edgeRateLimit";
    private static final String KEY_EDGE_LATENCY = "edgeLatency";
    private static final String KEY_EDGE_LOSS = "edgeLoss";
    private static final String KEY_EDGE_PRIORITY = "edgePriority";
    private static final String KEY_EDGE_TIER = "edgeTier";
    private static final String KEY_EDGE_AUTO = "auto";
    private static final String KEY_EDGE_ENABLED = "enabled";

    /** 上一次读入或写出的根数据，用于保留引擎不认识的字段。 */
    private DataView rawRoot;

    /**
     * 把当前状态写入存储。
     *
     * <p><b>未知字段保留</b>：以上次读入的数据为底本重写，引擎不认识的顶层键、
     * 条目内字段、以及类型未注册而没能加载的节点/连接/网络都会被原样写回。
     * 这条是设计不变量 I6 的要求——一次版本升级不该把玩家的数据洗掉。</p>
     */
    public void saveTo(DataStore store, String name) {
        if (store == null) {
            throw new NullPointerException("store 不能为 null");
        }
        if (name == null) {
            throw new NullPointerException("name 不能为 null");
        }
        DataView previousRoot = rawRoot;
        DataView root = previousRoot == null ? new MemoryDataView() : previousRoot.copy();
        root.remove(KEY_NODES);
        root.remove(KEY_LINKS);
        root.remove(KEY_NETWORKS);
        root.putInt(KEY_DATA_VERSION, DATA_VERSION);
        root.putLong(KEY_NEXT_NETWORK, nextNetworkId);

        List<NodePos> sorted = sortedStates();
        Set<String> writtenNodes = new LinkedHashSet<String>();
        for (int i = 0; i < sorted.size(); i++) {
            NodePos pos = sorted.get(i);
            NodeState state = states.get(pos);
            String key = keyOf(pos);
            writtenNodes.add(key);
            DataView entry = root.appendChild(KEY_NODES);
            copyUnknownFields(previousRoot, KEY_NODES, nodeMatcher(pos), nodeKeyExtractor, entry);
            entry.putString(KEY_TYPE, state.type().id().toString());
            writePos(entry, pos);
            if (state.owner() != null) {
                entry.putString(KEY_OWNER, state.owner().toString());
            } else {
                entry.remove(KEY_OWNER);
            }
            NetworkId networkId = assignment.get(pos);
            entry.putLong(KEY_NETWORK_ID, networkId == null ? -1L : networkId.value());
            DataView settingsView = entry.child(KEY_SETTINGS);
            if (settingsView == null) {
                settingsView = entry.createChild(KEY_SETTINGS);
            }
            state.settings().writeTo(settingsView);
        }
        appendUnknownEntries(root, previousRoot, KEY_NODES, writtenNodes, nodeKeyExtractor);

        Set<String> writtenLinks = new LinkedHashSet<String>();
        for (int i = 0; i < sorted.size(); i++) {
            List<Edge<NodePos>> edges = graph.outEdges(sorted.get(i));
            for (int e = 0; e < edges.size(); e++) {
                Edge<NodePos> edge = edges.get(e);
                String key = keyOf(edge.from) + '>' + keyOf(edge.to);
                writtenLinks.add(key);
                DataView entry = root.appendChild(KEY_LINKS);
                copyUnknownFields(previousRoot, KEY_LINKS, linkMatcher(edge.from, edge.to),
                        linkKeyExtractor, entry);
                DataView from = entry.child(KEY_FROM);
                if (from == null) {
                    from = entry.createChild(KEY_FROM);
                }
                writePos(from, edge.from);
                DataView to = entry.child(KEY_TO);
                if (to == null) {
                    to = entry.createChild(KEY_TO);
                }
                writePos(to, edge.to);
                writeAttrs(entry, edge.attrs);
            }
        }
        appendUnknownEntries(root, previousRoot, KEY_LINKS, writtenLinks, linkKeyExtractor);

        Set<String> writtenNetworks = new LinkedHashSet<String>();
        List<NetworkId> ids = sortedNetworkIds();
        for (int i = 0; i < ids.size(); i++) {
            NetworkId id = ids.get(i);
            Network network = networks.get(id);
            writtenNetworks.add(Long.toString(id.value()));
            DataView entry = root.appendChild(KEY_NETWORKS);
            copyUnknownFields(previousRoot, KEY_NETWORKS, networkMatcher(id),
                    networkKeyExtractor, entry);
            entry.putLong(KEY_ID, id.value());
            if (network.displayName() != null) {
                entry.putString(KEY_NAME, network.displayName());
            } else {
                entry.remove(KEY_NAME);
            }
            if (network.owner() != null) {
                entry.putString(KEY_OWNER, network.owner().toString());
            } else {
                entry.remove(KEY_OWNER);
            }
            entry.putLong(KEY_BUFFER, network.buffer());
            entry.putLong(KEY_CAPACITY, network.capacity());
            entry.putInt(KEY_PRIORITY, network.priority());
        }
        appendUnknownEntries(root, previousRoot, KEY_NETWORKS, writtenNetworks, networkKeyExtractor);

        rawRoot = root.copy();
        store.save(name, root);
        store.markDirty();
    }

    /**
     * 从存储读取。
     *
     * @return 存储里没有数据时返回 {@code false}
     * @throws IllegalStateException 存档版本高于代码版本（拒绝硬读），
     *                               或存档里引用了未注册的节点类型
     */
    public boolean loadFrom(DataStore store, String name) {
        if (store == null) {
            throw new NullPointerException("store 不能为 null");
        }
        if (name == null) {
            throw new NullPointerException("name 不能为 null");
        }
        DataView root = store.load(name);
        if (root == null) {
            return false;
        }
        int version = root.getInt(KEY_DATA_VERSION, 0);
        if (version > DATA_VERSION) {
            throw new IllegalStateException("存档格式版本 " + version
                    + " 高于本代码支持的 " + DATA_VERSION + "，拒绝读取以免损坏数据");
        }
        // 版本 0 与 1 布局相同（0 是本字段出现之前写下的初版），无需搬运。

        resetState();
        rawRoot = root.copy();
        nextNetworkId = Math.max(0L, root.getLong(KEY_NEXT_NETWORK, 0L));

        List<DataView> nodeEntries = root.children(KEY_NODES);
        for (int i = 0; i < nodeEntries.size(); i++) {
            DataView entry = nodeEntries.get(i);
            NodePos pos = readPos(entry);
            TypeId typeId = TypeId.parse(entry.getString(KEY_TYPE, ""));
            NodeType type = types.get(typeId);
            if (type == null) {
                // 类型没注册：跳过，但保存时会原样写回，不丢玩家数据
                continue;
            }
            NodeSettings nodeSettings = entry.child(KEY_SETTINGS) == null
                    ? type.defaultSettings()
                    : NodeSettings.readFrom(entry.child(KEY_SETTINGS));
            UUID owner = parseUuid(entry.getString(KEY_OWNER, null));
            long networkId = entry.getLong(KEY_NETWORK_ID, -1L);
            states.put(pos, new NodeState(pos, type, nodeSettings, owner));
            graph.addNode(pos);
            index.update(pos, pos.x(), pos.y(), pos.z());
            if (networkId >= 0L) {
                assignment.put(pos, NetworkId.of(networkId));
                nextNetworkId = Math.max(nextNetworkId, networkId + 1L);
            }
        }

        List<DataView> linkEntries = root.children(KEY_LINKS);
        for (int i = 0; i < linkEntries.size(); i++) {
            DataView entry = linkEntries.get(i);
            DataView fromView = entry.child(KEY_FROM);
            DataView toView = entry.child(KEY_TO);
            if (fromView == null || toView == null) {
                continue;
            }
            NodePos from = readPos(fromView);
            NodePos to = readPos(toView);
            if (!states.containsKey(from) || !states.containsKey(to)) {
                continue;
            }
            graph.addEdge(from, to, readAttrs(entry));
        }

        List<DataView> networkEntries = root.children(KEY_NETWORKS);
        for (int i = 0; i < networkEntries.size(); i++) {
            DataView entry = networkEntries.get(i);
            long id = entry.getLong(KEY_ID, -1L);
            if (id < 0L) {
                continue;
            }
            Network network = Network.restore(NetworkId.of(id),
                    entry.getString(KEY_NAME, null),
                    parseUuid(entry.getString(KEY_OWNER, null)),
                    entry.getLong(KEY_BUFFER, 0L),
                    entry.getLong(KEY_CAPACITY, settings.networkCapacity()),
                    entry.getInt(KEY_PRIORITY, 0));
            networks.put(network.id(), network);
            nextNetworkId = Math.max(nextNetworkId, id + 1L);
        }

        reconcile();
        return true;
    }

    private void resetState() {
        states.clear();
        graph.clear();
        index.clear();
        networks.clear();
        assignment.clear();
        nextNetworkId = 0L;
        rawRoot = null;
    }

    private static String keyOf(NodePos pos) {
        return pos.dimension() + "|" + pos.x() + "|" + pos.y() + "|" + pos.z();
    }

    private static void writePos(DataView target, NodePos pos) {
        target.putString(KEY_DIM, pos.dimension().toString());
        target.putInt(KEY_X, pos.x());
        target.putInt(KEY_Y, pos.y());
        target.putInt(KEY_Z, pos.z());
    }

    private static NodePos readPos(DataView source) {
        TypeId dimension = TypeId.parse(source.getString(KEY_DIM, ""));
        return new NodePos(dimension,
                source.getInt(KEY_X, 0), source.getInt(KEY_Y, 0), source.getInt(KEY_Z, 0));
    }

    private static UUID parseUuid(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("存档里的 UUID 非法：" + text, exception);
        }
    }

    private static void writeAttrs(DataView target, EdgeAttrs attrs) {
        target.putLong(KEY_EDGE_CAPACITY, attrs.capacity);
        target.putLong(KEY_EDGE_RATE, attrs.rateLimit);
        target.putInt(KEY_EDGE_LATENCY, attrs.latencyTicks);
        target.putInt(KEY_EDGE_LOSS, attrs.lossBasisPoints);
        target.putInt(KEY_EDGE_PRIORITY, attrs.priority);
        target.putInt(KEY_EDGE_TIER, attrs.tier);
        target.putBoolean(KEY_EDGE_AUTO, attrs.auto);
        target.putBoolean(KEY_EDGE_ENABLED, attrs.enabled);
    }

    private static EdgeAttrs readAttrs(DataView source) {
        return new EdgeAttrs(
                source.getLong(KEY_EDGE_CAPACITY, 0L),
                source.getLong(KEY_EDGE_RATE, 0L),
                source.getInt(KEY_EDGE_LATENCY, 0),
                source.getInt(KEY_EDGE_LOSS, 0),
                source.getInt(KEY_EDGE_PRIORITY, 0),
                source.getInt(KEY_EDGE_TIER, 0),
                source.getBoolean(KEY_EDGE_AUTO, false),
                source.getBoolean(KEY_EDGE_ENABLED, true));
    }

    private static DataView findChild(DataView root, String listKey,
                                      java.util.function.Predicate<DataView> matcher) {
        if (root == null) {
            return null;
        }
        List<DataView> children = root.children(listKey);
        for (int i = 0; i < children.size(); i++) {
            if (matcher.test(children.get(i))) {
                return children.get(i);
            }
        }
        return null;
    }

    private static void copyUnknownFields(DataView previousRoot, String listKey,
                                          java.util.function.Predicate<DataView> matcher,
                                          java.util.function.Function<DataView, String> keyExtractor,
                                          DataView target) {
        DataView previous = findChild(previousRoot, listKey, matcher);
        if (previous == null) {
            return;
        }
        String[] keys = previous.keys();
        for (int i = 0; i < keys.length; i++) {
            target.copyKey(previous, keys[i]);
        }
    }

    private static void appendUnknownEntries(DataView root, DataView previousRoot, String listKey,
                                             Set<String> written,
                                             java.util.function.Function<DataView, String> keyExtractor) {
        if (previousRoot == null) {
            return;
        }
        List<DataView> children = previousRoot.children(listKey);
        for (int i = 0; i < children.size(); i++) {
            DataView child = children.get(i);
            String key = keyExtractor.apply(child);
            if (key != null && written.contains(key)) {
                continue;
            }
            DataView entry = root.appendChild(listKey);
            String[] keys = child.keys();
            for (int k = 0; k < keys.length; k++) {
                entry.copyKey(child, keys[k]);
            }
        }
    }

    private static final java.util.function.Predicate<DataView> nodeMatcher(final NodePos expected) {
        return new java.util.function.Predicate<DataView>() {
            @Override
            public boolean test(DataView candidate) {
                try {
                    return readPos(candidate).equals(expected);
                } catch (RuntimeException exception) {
                    return false;
                }
            }
        };
    }

    private static final java.util.function.Predicate<DataView> linkMatcher(
            final NodePos from, final NodePos to) {
        return new java.util.function.Predicate<DataView>() {
            @Override
            public boolean test(DataView candidate) {
                try {
                    DataView fromView = candidate.child(KEY_FROM);
                    DataView toView = candidate.child(KEY_TO);
                    return fromView != null && toView != null
                            && readPos(fromView).equals(from) && readPos(toView).equals(to);
                } catch (RuntimeException exception) {
                    return false;
                }
            }
        };
    }

    private static final java.util.function.Predicate<DataView> networkMatcher(final NetworkId id) {
        return new java.util.function.Predicate<DataView>() {
            @Override
            public boolean test(DataView candidate) {
                return candidate.getLong(KEY_ID, -1L) == id.value();
            }
        };
    }

    private static final java.util.function.Function<DataView, String> nodeKeyExtractor =
            new java.util.function.Function<DataView, String>() {
                @Override
                public String apply(DataView entry) {
                    try {
                        return keyOf(readPos(entry));
                    } catch (RuntimeException exception) {
                        return null;
                    }
                }
            };

    private static final java.util.function.Function<DataView, String> linkKeyExtractor =
            new java.util.function.Function<DataView, String>() {
                @Override
                public String apply(DataView entry) {
                    try {
                        DataView fromView = entry.child(KEY_FROM);
                        DataView toView = entry.child(KEY_TO);
                        if (fromView == null || toView == null) {
                            return null;
                        }
                        return keyOf(readPos(fromView)) + '>' + keyOf(readPos(toView));
                    } catch (RuntimeException exception) {
                        return null;
                    }
                }
            };

    private static final java.util.function.Function<DataView, String> networkKeyExtractor =
            new java.util.function.Function<DataView, String>() {
                @Override
                public String apply(DataView entry) {
                    long id = entry.getLong(KEY_ID, -1L);
                    return id < 0L ? null : Long.toString(id);
                }
            };

    // ------------------------------------------------------------------ 内部

    private void reconcile() {
        List<NodePos> sorted = sortedStates();
        Map<Integer, List<NodePos>> byComponent = new LinkedHashMap<Integer, List<NodePos>>();
        for (int i = 0; i < sorted.size(); i++) {
            NodePos pos = sorted.get(i);
            Integer key = Integer.valueOf(graph.componentId(pos));
            List<NodePos> list = byComponent.get(key);
            if (list == null) {
                list = new ArrayList<NodePos>();
                byComponent.put(key, list);
            }
            list.add(pos);
        }

        Map<NodePos, UUID> owners = new LinkedHashMap<NodePos, UUID>();
        for (int i = 0; i < sorted.size(); i++) {
            NodePos pos = sorted.get(i);
            NodeState state = states.get(pos);
            if (state != null && state.owner() != null) {
                owners.put(pos, state.owner());
            }
        }

        NetworkReconciler.ReconcileResult result = NetworkReconciler.reconcile(
                new ArrayList<List<NodePos>>(byComponent.values()),
                assignment, networks, owners, nextNetworkId, settings.networkCapacity());

        assignment = new LinkedHashMap<NodePos, NetworkId>(result.assignment);
        networks = new LinkedHashMap<NetworkId, Network>(result.networks);
        nextNetworkId = result.nextNetworkId;
        topologyVersion++;
    }

    private List<NodePos> sortedStates() {
        List<NodePos> sorted = new ArrayList<NodePos>(states.keySet());
        Collections.sort(sorted);
        return sorted;
    }

    private List<NetworkId> sortedNetworkIds() {
        List<NetworkId> ids = new ArrayList<NetworkId>(networks.keySet());
        Collections.sort(ids);
        return ids;
    }

    private List<NodePos> nodesOfNetwork(NetworkId id) {
        List<NodePos> result = new ArrayList<NodePos>();
        List<NodePos> sorted = sortedStates();
        for (int i = 0; i < sorted.size(); i++) {
            NodePos pos = sorted.get(i);
            if (id.equals(assignment.get(pos))) {
                result.add(pos);
            }
        }
        return result;
    }

    private int mergedComponentSize(NodePos a, NodePos b) {
        int componentA = graph.componentId(a);
        int componentB = graph.componentId(b);
        if (componentA == componentB) {
            return countComponent(componentA);
        }
        return countComponent(componentA) + countComponent(componentB);
    }

    private int countComponent(int component) {
        int count = 0;
        List<NodePos> sorted = sortedStates();
        for (int i = 0; i < sorted.size(); i++) {
            if (graph.componentId(sorted.get(i)) == component) {
                count++;
            }
        }
        return count;
    }

    /** 某个连通分量里的全部位置，按位置排序。 */
    private List<NodePos> nodesOfComponent(int component) {
        List<NodePos> result = new ArrayList<NodePos>();
        List<NodePos> sorted = sortedStates();
        for (int i = 0; i < sorted.size(); i++) {
            NodePos pos = sorted.get(i);
            if (graph.componentId(pos) == component) {
                result.add(pos);
            }
        }
        return result;
    }
}
