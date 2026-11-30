package com.bandybus.topolib.core;

import com.bandybus.topolib.api.ConnectDirection;
import com.bandybus.topolib.api.ConnectPolicy;
import com.bandybus.topolib.api.CorePriority;
import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.DataView;
import com.bandybus.topolib.api.MemoryDataView;
import com.bandybus.topolib.api.NodeFilter;
import com.bandybus.topolib.api.NodeFilterSpec;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeRule;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.api.NetworkId;
import com.bandybus.topolib.api.PullContext;
import com.bandybus.topolib.api.PullRule;
import com.bandybus.topolib.api.PushContext;
import com.bandybus.topolib.api.PushRule;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.api.StorageRef;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.api.EventBus;
import com.bandybus.topolib.api.LinkChangedEvent;
import com.bandybus.topolib.api.NetworkChangedEvent;
import com.bandybus.topolib.api.NodeRegisteredEvent;
import com.bandybus.topolib.api.NodeUnregisteredEvent;
import com.bandybus.topolib.api.SettlementEvent;
import com.bandybus.topolib.api.TopolibEvent;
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
 * <p><b>结算模型（v0.2）</b>：两阶段 + 网络缓冲。会"向内取"的角色（{@link NodeRole#ACCEPT} /
 * {@link NodeRole#WIRELESS_TX} / {@link NodeRole#RELAY}）把<b>入边邻居</b>的资源收进网络缓冲；
 * 会"向外推"的角色（{@link NodeRole#OFFER} / {@link NodeRole#WIRELESS_RX} /
 * {@link NodeRole#RELAY}）把缓冲按最大最小公平发给出边邻居。角色语义集中在
 * {@link NodeRole#pulls()} / {@link NodeRole#pushes()} 两处，结算不再写死角色名。</p>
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

    /** 一次扫描里单个扫描器最多建立多少条自动连接，防止大范围扫描卡死。 */
    private static final int MAX_AUTO_LINKS_PER_SCAN = 64;

    private final NodeTypes types;
    private final ConnectPolicy policy;
    private final WorldAccess world;
    private final TopologySettings settings;

    private final SimpleGraph<NodePos> graph = new SimpleGraph<NodePos>();
    private final SimpleEventBus eventBus = new SimpleEventBus();

    /** 节点位置索引；自动扫描靠它做范围查询，避免每次扫描都遍历全部节点。 */
    private final SpatialHashIndex<NodePos> index = new SpatialHashIndex<NodePos>(16.0);
    private final Map<NodePos, NodeState> states = new LinkedHashMap<NodePos, NodeState>();

    /** 节点本地缓冲；每个节点自己攒、自己吐，边只负责相邻搬运。 */
    private final Map<NodePos, Long> nodeBuffers = new LinkedHashMap<NodePos, Long>();
    /**
     * 自动扫描的排除表：扫描器 → 它<b>不该再连</b>的目标。
     *
     * <p>为什么需要：玩家手动断开一条自动连接后，下一次扫描会立刻把它连回来——
     * 那等于"断开按钮没有用"。所以断开时把这目标记进排除表，扫描跳过它；
     * 玩家点「重置自动连接」时排除表与自动边一起清空，扫描重新接管。</p>
     */
    private final Map<NodePos, Set<NodePos>> excluded = new LinkedHashMap<NodePos, Set<NodePos>>();
    private Map<NetworkId, Network> networks = new LinkedHashMap<NetworkId, Network>();
    private Map<NodePos, NetworkId> assignment = new LinkedHashMap<NodePos, NetworkId>();
    private long nextNetworkId;
    private long topologyVersion;
    private int batchDepth;
    private final List<PendingLink> pendingLinkChanges = new ArrayList<PendingLink>();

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

    /**
     * 拓扑事件总线。事件同步派发、异常隔离；监听器不要在这里直接改拓扑。
     */
    public EventBus events() {
        return eventBus;
    }

    private void fire(TopolibEvent event) {
        eventBus.publish(event);
    }

    /**
     * 批量执行结构操作，结束时只协调一次网络。
     *
     * <p>用于脚本/测试/一次性建大量边。批内的 {@code connect} 不逐个重算网络，
     * 但参数校验、过滤器、资源一致性仍然逐条执行；失败原因照常返回。</p>
     *
     * <p>批内不要调用 {@code settle}/{@code scan}/读网络；它们看到的是尚未协调的中间态。
     * 该接口是实验 API，主要给批量建网和基准使用。</p>
     */
    public void batch(Runnable action) {
        if (action == null) {
            throw new NullPointerException("action 不能为 null");
        }
        beginBatch();
        try {
            action.run();
        } finally {
            endBatch();
        }
    }

    public void beginBatch() {
        batchDepth++;
    }

    public void endBatch() {
        if (batchDepth <= 0) {
            throw new IllegalStateException("endBatch 调用次数多于 beginBatch");
        }
        batchDepth--;
        if (batchDepth > 0) {
            return;
        }
        if (pendingLinkChanges.isEmpty()) {
            return;
        }
        reconcile();
        List<PendingLink> changes = new ArrayList<PendingLink>(pendingLinkChanges);
        pendingLinkChanges.clear();
        for (int i = 0; i < changes.size(); i++) {
            PendingLink change = changes.get(i);
            fire(new LinkChangedEvent(change.from, change.to, true, change.auto, topologyVersion));
        }
    }

    private static final class PendingLink {
        private final NodePos from;
        private final NodePos to;
        private final boolean auto;

        private PendingLink(NodePos from, NodePos to, boolean auto) {
            this.from = from;
            this.to = to;
            this.auto = auto;
        }
    }

    // ------------------------------------------------------------------ 注册

    /**
     * 登记一个节点。
     *
     * <p>等价于 {@link #registerNode}，但把"类型未注册"当成编程错误抛出来
     * （消费者忘了在初始化阶段注册类型，静默失败只会更难查）。</p>
     *
     * @return 该位置此前没有节点时为 {@code true}
     * @throws IllegalStateException 节点类型未注册
     */
    public boolean register(NodePos pos, NodeType type, UUID owner, NodeSettings nodeSettings) {
        RegisterResult result = registerNode(pos, type, owner, nodeSettings);
        if (result == RegisterResult.TYPE_NOT_REGISTERED) {
            throw new IllegalStateException("节点类型未注册：" + type.id());
        }
        return result == RegisterResult.OK;
    }

    /**
     * 登记一个节点，并给出失败的具体原因。
     *
     * <p>比返回布尔多出来的两件事：类型没注册、该玩家节点数超限。
     * 它们的处理方式完全不同（编错代码 / 玩法限制），不该都压成一个 {@code false}。</p>
     *
     * <p><b>总开关关闭时登记照常进行</b>：关掉引擎是"不结算"，不是"假装世界上没有节点"。
     * 如果这里也拒登记，下一次存档就会把已有节点全部写成空列表——关一下配置等于删档。</p>
     */
    public RegisterResult registerNode(NodePos pos, NodeType type, UUID owner,
                                       NodeSettings nodeSettings) {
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
            return RegisterResult.TYPE_NOT_REGISTERED;
        }
        if (states.containsKey(pos)) {
            return RegisterResult.ALREADY;
        }
        int limit = settings.maxNodesPerPlayer();
        if (limit > 0 && owner != null && nodesOfOwner(owner) >= limit) {
            // 只统计有 owner 的节点：无主节点（命令/测试造出来的）不算在某个人头上
            return RegisterResult.PLAYER_LIMIT;
        }
        // 以注册表里的实例为准：调用方传进来的可能只是"等价的另一个对象"，
        // 统一用注册表那份可以避免同一类型出现两套默认设置。
        NodeType resolved = types.require(type.id());
        states.put(pos, new NodeState(pos, resolved, nodeSettings, owner));
        nodeBuffers.put(pos, 0L);
        graph.addNode(pos);
        index.update(pos, pos.x(), pos.y(), pos.z());
        // 新节点此刻没有任何边：它不可能改变已有连通分量或网络划分。
        // 以前这里每次都 reconcile，批量登记 N 个节点就是 O(N^2)；
        // 真正的网络变化由 connect / scan / unregister 触发。
        topologyVersion++;
        fire(new NodeRegisteredEvent(pos, resolved, owner, topologyVersion));
        return RegisterResult.OK;
    }

    /**
     * 用类型的默认设置登记节点。
     */
    public boolean register(NodePos pos, NodeType type, UUID owner) {
        return register(pos, type, owner, type.defaultSettings());
    }

    /** 该归属者当前登记了多少个节点；{@code null} 表示无主节点，返回 0。 */
    public int nodesOfOwner(UUID owner) {
        if (owner == null) {
            return 0;
        }
        int count = 0;
        for (NodeState state : states.values()) {
            if (owner.equals(state.owner())) {
                count++;
            }
        }
        return count;
    }

    /** 注销节点及其全部连接。 */
    public boolean unregister(NodePos pos) {
        if (pos == null) {
            return false;
        }
        if (!states.containsKey(pos)) {
            return false;
        }
        NodeState removed = states.get(pos);
        removeNodeInternal(pos);
        reconcile();
        fire(new NodeUnregisteredEvent(pos, removed.type(), removed.owner(), topologyVersion));
        return true;
    }

    private void removeNodeInternal(NodePos pos) {
        states.remove(pos);
        nodeBuffers.remove(pos);
        graph.removeNode(pos);
        index.remove(pos);
        // 排除表里不能留下已注销的位置：否则玩家拆了又放，新放的节点会继承旧的排除记录
        excluded.remove(pos);
        java.util.Iterator<Set<NodePos>> iterator = excluded.values().iterator();
        while (iterator.hasNext()) {
            iterator.next().remove(pos);
        }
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

    /** 节点本地缓冲当前量；未登记返回 0。 */
    public long nodeBuffer(NodePos pos) {
        Long value = nodeBuffers.get(pos);
        return value == null ? 0L : value;
    }

    /**
     * 节点本地缓冲容量。
     *
     * <p>正值是容量，0 表示不缓冲，负数表示不设上限。</p>
     */
    public int nodeBufferCapacity(NodePos pos) {
        NodeState state = states.get(pos);
        if (state == null) {
            return 0;
        }
        return state.settings().effectiveBufferCapacity(NodeSettings.DEFAULT_BUFFER_CAPACITY);
    }

    /** 设置节点本地缓冲（按容量夹取）；未登记返回 false。 */
    public boolean setNodeBuffer(NodePos pos, long amount) {
        NodeState state = states.get(pos);
        if (state == null) {
            return false;
        }
        nodeBuffers.put(pos, clampBuffer(state.settings(), amount));
        return true;
    }

    private static long clampBuffer(NodeSettings settings, long amount) {
        long clamped = Math.max(0L, amount);
        int capacity = settings.effectiveBufferCapacity(NodeSettings.DEFAULT_BUFFER_CAPACITY);
        if (capacity < 0) {
            return clamped;
        }
        return Math.min(clamped, capacity);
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
        boolean wasEnabled = state.settings().enabled();
        states.put(pos, state.withSettings(nodeSettings));
        Long current = nodeBuffers.get(pos);
        if (current != null) {
            nodeBuffers.put(pos, clampBuffer(nodeSettings, current));
        }
        if (wasEnabled != nodeSettings.enabled()) {
            // 开关会影响"网络是否成立 / 本体是谁"，必须立刻重算
            reconcile();
        }
        topologyVersion++;
        return true;
    }

    /** 该节点的可持久化过滤规则；未登记或未配置返回 {@link NodeFilterSpec#EMPTY}。 */
    public NodeFilterSpec nodeFilterSpec(NodePos pos) {
        NodeState state = states.get(pos);
        return state == null ? NodeFilterSpec.EMPTY : state.filterSpec();
    }

    /**
     * 设置节点的过滤规则。空 spec 表示回落到节点类型的默认过滤器。
     *
     * <p>只影响后续 connect 判定；已经建立的边不会在这里被主动断开。</p>
     */
    public boolean setNodeFilter(NodePos pos, NodeFilterSpec filterSpec) {
        if (pos == null) {
            return false;
        }
        NodeState state = states.get(pos);
        if (state == null) {
            return false;
        }
        NodeFilterSpec value = filterSpec == null ? NodeFilterSpec.EMPTY : filterSpec;
        if (value.equals(state.filterSpec())) {
            return true;
        }
        states.put(pos, state.withFilterSpec(value));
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

    /**
     * 给网络改显示名。
     *
     * <p>身份是 {@link NetworkId}，名字只是标签：改名不影响缓冲、连通性、任何判定
     * （设计不变量 I3）。把"身份 = 名字"拆开之后必须给出这个入口——
     * 拆开了却不提供改名的方法，等于把能力留在图纸上。</p>
     *
     * @return 网络不存在时返回 {@code false}
     */
    public boolean renameNetwork(NetworkId id, String displayName) {
        if (id == null) {
            return false;
        }
        Network network = networks.get(id);
        if (network == null) {
            return false;
        }
        networks.put(id, network.withDisplayName(displayName));
        topologyVersion++;
        return true;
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
        if (!settings.enabled()) {
            return ConnectResult.DISABLED;
        }
        if (auto && (isExcludedAuto(a, b) || isExcludedAuto(b, a))) {
            // 玩家手动断开过的目标，自动扫描不该再连回来（两个方向都算）
            return ConnectResult.EXCLUDED;
        }

        NodeFilter firstFilter = first.effectiveFilter();
        NodeFilter secondFilter = second.effectiveFilter();
        if (!firstFilter.canConnect(first, second) || !secondFilter.canConnect(second, first)) {
            return ConnectResult.FILTERED;
        }

        List<ConnectDirection> plan = policy.plan(first.type(), second.type());
        if (plan.isEmpty()) {
            return ConnectResult.INVALID_PAIR;
        }

        ResourceStorage firstStorage = world.storageAt(a);
        ResourceStorage secondStorage = world.storageAt(b);
        // 资源身份：容器有 key 就用容器的；创造源这类没有容器的节点用类型上声明的 key。
        ResourceKey firstKey = effectiveResourceKey(first, firstStorage);
        ResourceKey secondKey = effectiveResourceKey(second, secondStorage);
        // accepts() 是过滤器的一半；以前只查了 canConnect，资源白/黑名单等于没生效。
        if (firstKey != null && !firstFilter.accepts(firstKey)) {
            return ConnectResult.FILTERED;
        }
        if (secondKey != null && !secondFilter.accepts(secondKey)) {
            return ConnectResult.FILTERED;
        }
        if (firstKey != null && secondKey != null && !firstKey.equals(secondKey)) {
            return ConnectResult.RESOURCE_MISMATCH;
        }
        if (!settings.allowCreativeStorage()
                && (isCreativeStorage(firstStorage) || isCreativeStorage(secondStorage)
                || isCreativeNode(first) || isCreativeNode(second))) {
            // 服务端策略：不允许创造/无限源参与网络（专用服务器常见要求）
            return ConnectResult.CREATIVE_DISABLED;
        }

        int componentA = graph.componentId(a);
        int componentB = graph.componentId(b);
        if (componentA != componentB && settings.uniqueStrongSource()) {
            // 可选的强源唯一策略（默认关闭）。弱源（普通容器）不受限制。
            int strongA = countStrongSources(nodesOfComponent(componentA));
            int strongB = countStrongSources(nodesOfComponent(componentB));
            if (strongA + strongB > 1) {
                // 两侧都已经是"有强源的网络"→ 合并；否则是往已有网络里塞第二个强源
                boolean bothNetworks = componentHasNetwork(componentA)
                        && componentHasNetwork(componentB);
                return bothNetworks ? ConnectResult.STRONG_SOURCE_MERGE
                        : ConnectResult.STRONG_SOURCE_LIMIT;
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
                graph.addEdge(from, to, newEdgeAttrs(auto));
                added = true;
            }
        } finally {
            graph.endBatch();
        }

        if (!added) {
            return ConnectResult.ALREADY;
        }
        if (batchDepth > 0) {
            pendingLinkChanges.add(new PendingLink(a, b, auto));
            return ConnectResult.OK;
        }
        reconcile();
        fire(new LinkChangedEvent(a, b, true, auto, topologyVersion));
        return ConnectResult.OK;
    }

    /**
     * 按设置里的默认边属性造一条新边的属性。
     *
     * <p>{@code auto} 由建立方式决定（自动扫描 / 手动连接），{@code enabled} 沿用默认值，
     * 其余字段（限速、损耗、优先级、等级）原样带给新边。这样"整张网默认 10% 损耗"
     * 只需要配一处，而不是连完再逐条改。</p>
     */
    private EdgeAttrs newEdgeAttrs(boolean auto) {
        EdgeAttrs base = settings.defaultEdgeAttrs();
        return new EdgeAttrs(base.capacity, base.rateLimit, base.latencyTicks,
                base.lossBasisPoints, base.priority, base.tier, auto, base.enabled);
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
        fire(new LinkChangedEvent(a, b, false, false, topologyVersion));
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
    /** 指向该节点的边（与 {@link #linksFrom(NodePos)} 对称，供 GUI/适配层列连接）。 */
    public List<Edge<NodePos>> linksTo(NodePos pos) {
        return graph.inEdges(pos);
    }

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
    /** 网络成员（只读副本），供加载器迁移/诊断使用。 */
    public List<NodePos> membersOf(NetworkId id) {
        return nodesOfNetwork(id);
    }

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
     * 但玩家手动连的边不该被误删。<b>同时清空这个节点的排除表</b>——
     * "重置"的语义就是让扫描重新接管，留着排除表会让重置后照样连不上。</p>
     *
     * @return 删除的边数
     */
    public int clearAutoLinks(NodePos pos) {
        if (pos == null || !states.containsKey(pos)) {
            return 0;
        }
        int removed = 0;
        List<NodePos[]> changed = new ArrayList<NodePos[]>();
        List<Edge<NodePos>> out = new ArrayList<Edge<NodePos>>(graph.outEdges(pos));
        for (int i = 0; i < out.size(); i++) {
            Edge<NodePos> edge = out.get(i);
            if (edge.attrs.auto && graph.removeEdge(edge)) {
                changed.add(new NodePos[]{edge.from, edge.to});
                removed++;
            }
        }
        List<Edge<NodePos>> in = new ArrayList<Edge<NodePos>>(graph.inEdges(pos));
        for (int i = 0; i < in.size(); i++) {
            Edge<NodePos> edge = in.get(i);
            if (edge.attrs.auto && graph.removeEdge(edge)) {
                changed.add(new NodePos[]{edge.from, edge.to});
                removed++;
            }
        }
        excluded.remove(pos);
        if (removed > 0) {
            reconcile();
            for (int i = 0; i < changed.size(); i++) {
                fire(new LinkChangedEvent(changed.get(i)[0], changed.get(i)[1], false, true, topologyVersion));
            }
        }
        return removed;
    }

    // ------------------------------------------------------------------ 排除表

    /**
     * 把一个目标写进扫描器的排除表，并断掉两者之间已有的自动边。
     *
     * <p>这是玩家"我就是要断开这条线"的落点：只记一条边不够，因为下一次扫描会重新建边。
     * 排除表只影响<b>自动</b>连接，玩家手动连接不受限制。</p>
     *
     * @return 排除表是否因此发生变化（重复排除返回 {@code false}）
     */
    public boolean excludeAuto(NodePos scanner, NodePos target) {
        if (scanner == null || target == null || scanner.equals(target)) {
            return false;
        }
        if (!states.containsKey(scanner) || !states.containsKey(target)) {
            return false;
        }
        boolean changed = excludedSetFor(scanner).add(target);
        // 已经连上的自动边要立刻断掉，否则"排除"要等下一次扫描才生效
        List<NodePos[]> removedAuto = new ArrayList<NodePos[]>();
        List<Edge<NodePos>> forward = new ArrayList<Edge<NodePos>>(graph.edgesBetween(scanner, target));
        for (int i = 0; i < forward.size(); i++) {
            Edge<NodePos> edge = forward.get(i);
            if (edge.attrs.auto && graph.removeEdge(edge)) {
                removedAuto.add(new NodePos[]{edge.from, edge.to});
                changed = true;
            }
        }
        if (changed) {
            reconcile();
            for (int i = 0; i < removedAuto.size(); i++) {
                fire(new LinkChangedEvent(removedAuto.get(i)[0], removedAuto.get(i)[1],
                        false, true, topologyVersion));
            }
        }
        return changed;
    }

    /**
     * 清空某个扫描器的排除表（界面上的「重置自动」）。
     *
     * <p>只清排除表，不删已有的自动边：调用方通常先 {@link #clearAutoLinks} 再调这里，
     * 也有人只想"允许扫描重新发现"，那就单调这一个。</p>
     *
     * @return 被清掉的条目数
     */
    public int clearExcluded(NodePos scanner) {
        Set<NodePos> set = scanner == null ? null : excluded.remove(scanner);
        return set == null ? 0 : set.size();
    }

    /** 目标是否在扫描器的排除表里。 */
    public boolean isExcludedAuto(NodePos scanner, NodePos target) {
        if (scanner == null || target == null) {
            return false;
        }
        Set<NodePos> set = excluded.get(scanner);
        return set != null && set.contains(target);
    }

    /** 某个扫描器的排除表，按位置排序；没有则返回空集合。 */
    public Set<NodePos> excludedOf(NodePos scanner) {
        Set<NodePos> set = scanner == null ? null : excluded.get(scanner);
        if (set == null || set.isEmpty()) {
            return Collections.emptySet();
        }
        return Collections.unmodifiableSet(new TreeSet<NodePos>(set));
    }

    private Set<NodePos> excludedSetFor(NodePos scanner) {
        Set<NodePos> set = excluded.get(scanner);
        if (set == null) {
            set = new LinkedHashSet<NodePos>();
            excluded.put(scanner, set);
        }
        return set;
    }

    private void recordExclusionsBetween(NodePos from, NodePos to) {
        excludedSetFor(from).add(to);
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
     * <p>断掉的每一条自动边都会写进<b>排除表</b>（起点 → 终点），
     * 这样下一次扫描不会把玩家刚断开的线原样连回来。</p>
     *
     * @return 是否真的删掉了自动边
     */
    public boolean disconnectAuto(NodePos a, NodePos b) {
        if (a == null || b == null || a.equals(b)) {
            return false;
        }
        boolean removed = false;
        List<NodePos[]> changed = new ArrayList<NodePos[]>();
        List<Edge<NodePos>> forward = new ArrayList<Edge<NodePos>>(graph.edgesBetween(a, b));
        for (int i = 0; i < forward.size(); i++) {
            Edge<NodePos> edge = forward.get(i);
            if (edge.attrs.auto && graph.removeEdge(edge)) {
                recordExclusionsBetween(edge.from, edge.to);
                changed.add(new NodePos[]{edge.from, edge.to});
                removed = true;
            }
        }
        List<Edge<NodePos>> backward = new ArrayList<Edge<NodePos>>(graph.edgesBetween(b, a));
        for (int i = 0; i < backward.size(); i++) {
            Edge<NodePos> edge = backward.get(i);
            if (edge.attrs.auto && graph.removeEdge(edge)) {
                recordExclusionsBetween(edge.from, edge.to);
                changed.add(new NodePos[]{edge.from, edge.to});
                removed = true;
            }
        }
        if (removed) {
            reconcile();
            for (int i = 0; i < changed.size(); i++) {
                fire(new LinkChangedEvent(changed.get(i)[0], changed.get(i)[1], false, true, topologyVersion));
            }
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

    /**
     * 修改两个节点之间直接边的属性（速率、损耗、优先级、是否启用）。
     *
     * <p>边是不可变值类型，所以做法是"删掉重加"；方向不变。
     * 有多条平行边时会合并成一条（当前没有"选第几条"的界面，合并比留一半新一半旧更好解释）。</p>
     *
     * <p>没有这个入口的话，{@link EdgeAttrs} 里那些字段就只是存档里的装饰——
     * "配置了限速但完全没效果"比"没做限速"更糟。</p>
     *
     * @return 是否真的改到了边（没有边、位置未登记、参数非法都返回 {@code false}）
     */
    public boolean setEdgeAttrs(NodePos from, NodePos to, EdgeAttrs attrs) {
        if (from == null || to == null || attrs == null || from.equals(to)) {
            return false;
        }
        if (!states.containsKey(from) || !states.containsKey(to)) {
            return false;
        }
        List<Edge<NodePos>> existing = new ArrayList<Edge<NodePos>>(graph.edgesBetween(from, to));
        if (existing.isEmpty()) {
            return false;
        }
        graph.beginBatch();
        try {
            for (int i = 0; i < existing.size(); i++) {
                graph.removeEdge(existing.get(i));
            }
            graph.addEdge(from, to, attrs);
        } finally {
            graph.endBatch();
        }
        topologyVersion++;
        return true;
    }

    /** 两个节点之间第一条边的属性；没有边返回 {@code null}。 */
    public EdgeAttrs edgeAttrsBetween(NodePos from, NodePos to) {
        if (from == null || to == null) {
            return null;
        }
        List<Edge<NodePos>> edges = graph.edgesBetween(from, to);
        return edges.isEmpty() ? null : edges.get(0).attrs;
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
        List<NodePos[]> removedAuto = new ArrayList<NodePos[]>();
        List<NodePos> sorted = sortedStates();
        // 一次扫描里的自动连边必须合并协调：否则每条边都会触发一次全量 reconcile。
        beginBatch();
        try {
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
                changed += scanOne(scanner, state, removedAuto);
            }
        } finally {
            endBatch();
        }
        if (!removedAuto.isEmpty()) {
            // 回收自动边不会进入 pendingLinkChanges；只有这种情况才需要额外协调一次。
            reconcile();
            for (int i = 0; i < removedAuto.size(); i++) {
                fire(new LinkChangedEvent(removedAuto.get(i)[0], removedAuto.get(i)[1],
                        false, true, topologyVersion));
            }
        }
        return changed;
    }

    private int scanOne(NodePos scanner, NodeState state, List<NodePos[]> removedAuto) {
        int rx = Math.max(0, state.settings().rangeX());
        int ry = Math.max(0, state.settings().rangeY());
        int rz = Math.max(0, state.settings().rangeZ());
        // 范围盒的中心是"节点 + 偏移"：偏移让玩家把扫描区推到墙的另一侧，
        // 之前只存不生效，是"设置页里有个框但怎么调都没反应"的那类坑。
        int cx = scanner.x() + state.settings().offsetX();
        int cy = scanner.y() + state.settings().offsetY();
        int cz = scanner.z() + state.settings().offsetZ();
        TreeSet<NodePos> candidates = candidatesInBox(scanner, cx, cy, cz, rx, ry, rz);
        Set<NodePos> excludedTargets = excludedOf(scanner);

        int changed = 0;
        List<Edge<NodePos>> out = graph.outEdges(scanner);
        for (int i = 0; i < out.size(); i++) {
            Edge<NodePos> edge = out.get(i);
            if (!edge.attrs.auto) {
                continue;
            }
            // 目标所在区块未加载时不能当成"已失效"回收：否则下线/重进一次，
            // 自动连接的边会被第一次扫描全部删掉。注销节点由 unregister 负责删边。
            if (!world.isLoaded(edge.to) || !states.containsKey(edge.to)) {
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
            if (added >= MAX_AUTO_LINKS_PER_SCAN) {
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
            if (connectInternal(scanner, target, true) == ConnectResult.OK) {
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
        double radius = Math.sqrt((double) rx * rx + (double) ry * ry + (double) rz * rz);
        List<NodePos> raw = index.query(centerX, centerY, centerZ, radius);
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
            NodeState candidateState = states.get(candidate);
            if (candidateState != null && isCreativeNode(candidateState)) {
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

    // ------------------------------------------------------------------ 结算

    /**
     * 结算一 tick。
     *
     * <p><b>两阶段模型（v0.2）</b>：</p>
     * <ol>
     *   <li><b>收集</b>：角色会"向内取"的节点（{@link NodeRole#ACCEPT} /
     *       {@link NodeRole#WIRELESS_TX} / {@link NodeRole#RELAY}）从<b>自己的入边邻居</b>
     *       抽取资源，放进所属网络的缓冲。</li>
     *   <li><b>分发</b>：角色会"向外推"的节点（{@link NodeRole#OFFER} /
     *       {@link NodeRole#WIRELESS_RX} / {@link NodeRole#RELAY}）从网络缓冲取出资源，
     *       按最大最小公平分给<b>自己的出边邻居</b>。</li>
     * </ol>
     *
     * <p>为什么要先汇聚再分散、而不是点对点直传：真实消费者的连线是局部的
     * （信标只连自己的井、锚点只连自己的池）。把整个连通分量当成全连接池，
     * 会让"只连到信标 A 的井被信标 B 抽走"，行为就变了。</p>
     *
     * <p><b>边属性在这里生效</b>：{@code enabled = false} 的边整条跳过；
     * 每 tick 上限（{@code capacity}，或 {@code rateLimit / 20}）限制这一 tick 能过多少；
     * {@code lossBasisPoints} 在途中真实吃掉一部分，并记进 {@link TransferReport#lost()}。
     * 损耗会打破"总量不变"，所以必须单列，不能让守恒断言把它算成丢数据。</p>
     *
     * <p><b>强源唯一</b>：一个网络最多允许一个无限源
     * （{@link ResourceStorage#creative()}）。连边时会拒绝第二个；若通过读档等途径
     * 出现了多个，结算时只让位置最小的那个参与，并由诊断报告出来。</p>
     */
    public TransferReport settle() {
        long moved = 0L;
        long lost = 0L;
        long created = 0L;
        int collectorTotal = 0;
        int distributorTotal = 0;
        Map<NetworkId, Long> perNetwork = new LinkedHashMap<NetworkId, Long>();
        List<NodePos> broken = new ArrayList<NodePos>();
        if (!settings.enabled()) {
            TransferReport report = new TransferReport(0L, 0L, 0L, 0, 0, perNetwork);
            fireSettlement(report);
            return report;
        }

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
            long[] collected = collect(members, chosenStrong, network.buffer(), capacity, broken);
            long[] distributed = distribute(members, collected[0], broken);
            long inserted = distributed[0];
            long buffer = distributed[1];
            long networkLost = collected[1] + distributed[2];

            networks.put(id, network.withBuffer(buffer));
            if (inserted > 0L) {
                perNetwork.put(id, Long.valueOf(inserted));
                moved += inserted;
            }
            lost += networkLost;
            created += collected[2];
            collectorTotal += countByDirection(members, true);
            distributorTotal += countByDirection(members, false);
        }

        // 残留缓冲排水：没有网络的分量（输入被关掉、本体解散之后）不再收集，
        // 但节点缓冲里已经收到的资源仍应推给相邻容器，否则会永久卡在节点里。
        Set<NodePos> settledNodes = new LinkedHashSet<NodePos>();
        for (int i = 0; i < ids.size(); i++) {
            settledNodes.addAll(nodesOfNetwork(ids.get(i)));
        }
        List<List<NodePos>> leftoverComponents = activeComponents(sortedStates());
        for (int c = 0; c < leftoverComponents.size(); c++) {
            List<NodePos> component = leftoverComponents.get(c);
            boolean alreadySettled = false;
            for (int i = 0; i < component.size(); i++) {
                if (settledNodes.contains(component.get(i))) {
                    alreadySettled = true;
                    break;
                }
            }
            if (alreadySettled) {
                continue;
            }
            long[] drained = distribute(component, 0L, broken);
            moved += drained[0];
            lost += drained[2];
            distributorTotal += countByDirection(component, false);
        }

        if (!broken.isEmpty()) {
            for (int i = 0; i < broken.size(); i++) {
                removeNodeInternal(broken.get(i));
            }
            reconcile();
        }
        TransferReport report = new TransferReport(moved, lost, created, collectorTotal,
                distributorTotal, perNetwork);
        fireSettlement(report);
        return report;
    }

    private void fireSettlement(TransferReport report) {
        fire(new SettlementEvent(report.moved(), report.lost(), report.created(),
                report.sourceCount(), report.sinkCount(), report.perNetwork(), topologyVersion));
    }

    /** 第一阶段：收集。返回 {新的缓冲量, 途中损耗, 创造源产出}。 */
    private long[] collect(List<NodePos> members, NodePos chosenStrong,
                           long buffer, long capacity, List<NodePos> broken) {
        long lost = 0L;
        long created = 0L;
        for (int m = 0; m < members.size(); m++) {
            NodePos node = members.get(m);
            NodeState state = states.get(node);
            if (state == null || !state.settings().enabled() || !world.isLoaded(node)) {
                continue;
            }
            if (!pulls(state.type())) {
                continue;
            }
            // 自定义拉取规则：上下文操作节点自己的缓冲
            List<PullRule> customPull = state.type().customPullRules();
            if (!customPull.isEmpty()) {
                long[] custom = collectWithRules(node, state, customPull, buffer, capacity, broken);
                buffer = custom[0];
                continue;
            }
            // 严格模型：每个节点只有自己的内部缓冲区；容器只是"外部端点"。
            ResourceStorage own = nodeStore(node, state);
            long limit = transferLimit(state);
            long remaining = limit;
            List<NodePos> suppliers = graph.predecessors(node);
            for (int s = 0; s < suppliers.size(); s++) {
                NodePos supplier = suppliers.get(s);
                if (!isNodeEnabled(supplier) || !world.isLoaded(supplier)) {
                    continue;
                }
                long space = Math.max(0L, own.space());
                if (space <= 0L) {
                    break;
                }
                if (isCreativeNode(supplier)) {
                    // 创造源只能被沿边抽；收集端关掉 = 没人抽 = 不产出
                    if (!settings.allowCreativeStorage()
                            || (settings.uniqueStrongSource() && !supplier.equals(chosenStrong))) {
                        continue;
                    }
                    NodeState supplierState = states.get(supplier);
                    if (supplierState == null) {
                        continue;
                    }
                    EdgePlan plan = edgePlan(supplier, node);
                    if (plan == null) {
                        continue;
                    }
                    long want = space;
                    if (limit != UNLIMITED) {
                        want = Math.min(want, remaining);
                        if (want <= 0L) {
                            break;
                        }
                    }
                    long sourceLimit = transferLimit(supplierState);
                    if (sourceLimit != UNLIMITED) {
                        want = Math.min(want, sourceLimit);
                    }
                    if (plan.capacity != UNLIMITED) {
                        want = Math.min(want, plan.capacity);
                    }
                    if (want <= 0L) {
                        continue;
                    }
                    long loss = lossOf(want, plan.lossBasisPoints);
                    long arrived = want - loss;
                    long inserted = own.insert(arrived, false);
                    if (inserted < 0L || inserted > arrived) {
                        throw new IllegalStateException(
                                "节点缓冲 insert 返回越界值：" + inserted + "（请求 " + arrived + "）");
                    }
                    created += inserted;
                    // 创造源没有外部退款路径；没有进入缓冲的部分必须计入损耗。
                    lost += loss + (arrived - inserted);
                    if (limit != UNLIMITED) {
                        remaining -= inserted;
                    }
                    continue;
                }
                ResourceStorage storage = world.storageAt(supplier);
                if (storage == null) {
                    continue;
                }
                if (!storage.valid()) {
                    broken.add(supplier);
                    continue;
                }
                if (!settings.allowCreativeStorage() && storage.creative()) {
                    continue;
                }
                if (storage.creative() && settings.uniqueStrongSource()
                        && !supplier.equals(chosenStrong)) {
                    continue;
                }
                EdgePlan plan = edgePlan(supplier, node);
                if (plan == null) {
                    continue;
                }
                long want = space;
                if (limit != UNLIMITED) {
                    want = Math.min(want, remaining);
                    if (want <= 0L) {
                        break;
                    }
                }
                if (plan.capacity != UNLIMITED) {
                    want = Math.min(want, plan.capacity);
                }
                // 以实际抽到的数量为准；模拟抽取量不能作为守恒账本的收入。
                long got = storage.extract(want, false);
                if (got < 0L || got > want) {
                    throw new IllegalStateException(
                            "容器 extract 返回越界值：" + got + "（请求 " + want + "）");
                }
                if (got <= 0L) {
                    continue;
                }
                long loss = lossOf(got, plan.lossBasisPoints);
                long arrived = got - loss;
                long inserted = own.insert(arrived, false);
                if (inserted < 0L || inserted > arrived) {
                    throw new IllegalStateException(
                            "节点缓冲 insert 返回越界值：" + inserted + "（请求 " + arrived + "）");
                }
                long refunded = 0L;
                long unaccepted = arrived - inserted;
                if (unaccepted > 0L) {
                    refunded = storage.insert(unaccepted, false);
                    if (refunded < 0L || refunded > unaccepted) {
                        throw new IllegalStateException(
                                "容器退款 insert 返回越界值：" + refunded + "（请求 " + unaccepted + "）");
                    }
                }
                lost += loss + (unaccepted - refunded);
                if (limit != UNLIMITED) {
                    remaining -= inserted;
                }
            }
            // 无线发送端：把本地缓冲搬进网络通道
            if (state.type().hasRole(NodeRole.WIRELESS_TX)) {
                long room = Math.max(0L, capacity - buffer);
                long amount = Math.min(own.amount(), room);
                if (limit != UNLIMITED) {
                    amount = Math.min(amount, limit);
                }
                if (amount > 0L) {
                    buffer += own.extract(amount, false);
                }
            }
        }
        return new long[]{buffer, lost, created};
    }

    private long[] distribute(List<NodePos> members, long buffer, List<NodePos> broken) {
        long insertedTotal = 0L;
        long lostTotal = 0L;
        long available = buffer;

        for (int m = 0; m < members.size(); m++) {
            NodePos node = members.get(m);
            NodeState state = states.get(node);
            if (state == null || !state.settings().enabled() || !world.isLoaded(node)) {
                continue;
            }
            if (!pushes(state.type())) {
                continue;
            }
            List<PushRule> customPush = state.type().customPushRules();
            if (!customPush.isEmpty()) {
                long[] custom = distributeWithRules(node, state, customPush, available, broken);
                available = custom[0];
                insertedTotal += custom[1];
                lostTotal += custom[2];
                continue;
            }

            ResourceStorage own = nodeStore(node, state);
            long limit = transferLimit(state);
            // 无线接收端：先从网络通道取进本地缓冲
            if (state.type().hasRole(NodeRole.WIRELESS_RX)) {
                long amount = Math.min(available, Math.max(0L, own.space()));
                if (limit != UNLIMITED) {
                    amount = Math.min(amount, limit);
                }
                if (amount > 0L) {
                    available -= own.insert(amount, false);
                }
            }

            List<ResourceStorage> storages = new ArrayList<ResourceStorage>();
            List<EdgePlan> plans = new ArrayList<EdgePlan>();
            List<NodePos> targets = graph.successors(node);
            for (int t = 0; t < targets.size(); t++) {
                NodePos target = targets.get(t);
                if (isCreativeNode(target) || !isNodeEnabled(target) || !world.isLoaded(target)) {
                    continue;
                }
                NodeState targetState = states.get(target);
                if (targetState == null) {
                    continue;
                }
                // 同一条边一 tick 只走一个方向：对端能拉、且本端有容器时，由对端拉。
                if (pulls(targetState.type()) && hasContainer(node)) {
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
                if (!settings.allowCreativeStorage() && storage.creative()) {
                    continue;
                }
                EdgePlan plan = edgePlan(node, target);
                if (plan == null) {
                    continue;
                }
                storages.add(storage);
                plans.add(plan);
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
                long demand = accepted;
                EdgePlan plan = plans.get(i);
                if (plan.capacity != UNLIMITED) {
                    demand = Math.min(demand, plan.capacity);
                }
                demands[i] = demand;
                limits[i] = UNLIMITED;
                totalDemand += demand;
            }
            if (totalDemand == 0L) {
                continue;
            }

            long budget = Math.min(own.amount(), totalDemand);
            if (limit != UNLIMITED) {
                budget = Math.min(budget, limit);
            }
            if (budget <= 0L) {
                continue;
            }

            long[] allocation = WaterFillingAllocator.allocate(demands, limits, budget);
            for (int i = 0; i < count; i++) {
                if (allocation[i] <= 0L) {
                    continue;
                }
                long loss = lossOf(allocation[i], plans.get(i).lossBasisPoints);
                long arrived = allocation[i] - loss;
                long taken = own.extract(allocation[i], false);
                long got = arrived > 0L ? storages.get(i).insert(arrived, false) : 0L;
                if (got < 0L || got > arrived) {
                    throw new IllegalStateException("容器 insert 返回越界值："
                            + got + "（请求 " + arrived + "）");
                }
                if (got < arrived) {
                    own.insert(arrived - got, false);
                }
                if (taken < allocation[i]) {
                    own.insert(allocation[i] - taken, false);
                }
                lostTotal += loss;
                insertedTotal += got;
            }
        }
        return new long[]{insertedTotal, available, lostTotal};
    }

    /** 节点内部缓冲（严格模型）：容器不再充当节点的缓冲区，只作为抽/推的外部端点。 */
    private ResourceStorage nodeStore(NodePos pos, NodeState state) {
        return new NodeBufferStorage(pos, state);
    }

    /** 该节点是否带外部容器（决定"拉 vs 推"由哪一侧执行）。 */
    private boolean hasContainer(NodePos pos) {
        ResourceStorage storage = world.storageAt(pos);
        return storage != null && storage.valid();
    }

    /** 把节点内部缓冲包装成 ResourceStorage；容量来自 NodeSettings.bufferCapacity。 */
    private final class NodeBufferStorage implements ResourceStorage {

        private final NodePos pos;
        private final NodeState state;

        NodeBufferStorage(NodePos pos, NodeState state) {
            this.pos = pos;
            this.state = state;
        }

        @Override
        public ResourceKey key() {
            return state.type().resource();
        }

        @Override
        public long amount() {
            return nodeBuffer(pos);
        }

        @Override
        public long capacity() {
            int capacity = nodeBufferCapacity(pos);
            return capacity < 0 ? Long.MAX_VALUE : capacity;
        }

        @Override
        public long space() {
            long capacity = capacity();
            return capacity == Long.MAX_VALUE ? Long.MAX_VALUE
                    : Math.max(0L, capacity - amount());
        }

        @Override
        public long insert(long amount, boolean simulate) {
            if (amount <= 0L) {
                return 0L;
            }
            long accepted = Math.min(amount, space());
            if (!simulate) {
                setNodeBuffer(pos, amount() + accepted);
            }
            return accepted;
        }

        @Override
        public long extract(long amount, boolean simulate) {
            if (amount <= 0L) {
                return 0L;
            }
            long taken = Math.min(amount, amount());
            if (!simulate) {
                setNodeBuffer(pos, amount() - taken);
            }
            return taken;
        }

        @Override
        public boolean valid() {
            return true;
        }

        @Override
        public boolean creative() {
            return false;
        }

        @Override
        public com.bandybus.topolib.api.LocalizedText label() {
            return state.type().displayName();
        }
    }

    /**
     * 该类型在拉取阶段是否有行为。
     *
     * <p>判定顺序：自定义拉取规则 → 预制规则 → 角色（兼容只声明角色的旧类型）。
     * 自定义规则存在时由 {@link #collectWithRules} 执行，这里只负责"要不要进入收集阶段"。</p>
     */
    private static boolean pulls(NodeType type) {
        if (!type.customPullRules().isEmpty()) {
            return true;
        }
        for (NodeRule rule : type.rules()) {
            if (rule.pulls()) {
                return true;
            }
        }
        for (NodeRole role : type.roles()) {
            if (role.pulls()) {
                return true;
            }
        }
        return false;
    }

    /** 该类型在推送阶段是否有行为（判定顺序同 {@link #pulls}）。 */
    private static boolean pushes(NodeType type) {
        if (!type.customPushRules().isEmpty()) {
            return true;
        }
        for (NodeRule rule : type.rules()) {
            if (rule.pushes()) {
                return true;
            }
        }
        for (NodeRole role : type.roles()) {
            if (role.pushes()) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ 自定义规则执行

    /**
     * 用自定义规则做收集。
     *
     * <p>引擎只做三件事：筛出合法的入边容器、守住"缓冲容量 + 本 tick 预算"、
     * 把规则存进来的量记进缓冲。规则自己决定抽谁、抽多少、按什么顺序——
     * 这正是"不同 mod 有不同规则"的落点。</p>
     *
     * @return {新的缓冲量, 本阶段损耗（收集不计损，恒为 0，保留形状）}
     */
    private long[] collectWithRules(NodePos node, NodeState state, List<PullRule> rules,
                                    long buffer, long capacity, List<NodePos> broken) {
        List<StorageRef> suppliers = new ArrayList<StorageRef>();
        List<NodePos> candidates = graph.predecessors(node);
        for (int i = 0; i < candidates.size(); i++) {
            NodePos supplier = candidates.get(i);
            if (isCreativeNode(supplier)) {
                continue;
            }
            if (!isNodeEnabled(supplier)) {
                continue;
            }
            if (!world.isLoaded(supplier)) {
                continue;
            }
            ResourceStorage storage = world.storageAt(supplier);
            if (storage == null) {
                continue;
            }
            if (!storage.valid()) {
                broken.add(supplier);
                continue;
            }
            if (!settings.allowCreativeStorage() && storage.creative()) {
                continue;
            }
            EdgePlan plan = edgePlan(supplier, node);
            if (plan == null) {
                continue;
            }
            suppliers.add(new StorageRef(supplier, storage));
        }
        if (suppliers.isEmpty()) {
            return new long[]{buffer, 0L};
        }
        long budget = transferLimit(state);
        CustomPullContext context = new CustomPullContext(node, budget, suppliers);
        for (int i = 0; i < rules.size(); i++) {
            long moved = rules.get(i).pull(context);
            if (moved < 0L) {
                throw new IllegalStateException("自定义拉取规则返回负值：" + moved);
            }
        }
        return new long[]{buffer, 0L};
    }

    /**
     * 用自定义规则做分发。
     *
     * <p>规则取出的量由 {@link PushContext#withdraw} 记账，报给 {@link PushContext#lost} 的量
     * 会进 {@link TransferReport#lost()}。规则返回值只用于报告，账本以缓冲为准，
     * 所以"规则算错自己说搬了多少"不会污染守恒。</p>
     *
     * @return {新的缓冲余量, 实际分发量, 损耗}
     */
    private long[] distributeWithRules(NodePos node, NodeState state, List<PushRule> rules,
                                       long available, List<NodePos> broken) {
        List<StorageRef> targets = new ArrayList<StorageRef>();
        List<NodePos> candidates = graph.successors(node);
        for (int i = 0; i < candidates.size(); i++) {
            NodePos target = candidates.get(i);
            if (isCreativeNode(target)) {
                continue;
            }
            if (!isNodeEnabled(target)) {
                continue;
            }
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
            if (!settings.allowCreativeStorage() && storage.creative()) {
                continue;
            }
            EdgePlan plan = edgePlan(node, target);
            if (plan == null) {
                continue;
            }
            targets.add(new StorageRef(target, storage));
        }
        if (targets.isEmpty()) {
            return new long[]{available, 0L, 0L};
        }
        long budget = transferLimit(state);
        CustomPushContext context = new CustomPushContext(node, budget, targets);
        long reportedMoved = 0L;
        for (int i = 0; i < rules.size(); i++) {
            long moved = rules.get(i).push(context);
            if (moved < 0L) {
                throw new IllegalStateException("自定义推送规则返回负值：" + moved);
            }
            reportedMoved += moved;
        }
        // 自定义推送从节点自己的缓冲取，不再触碰网络缓冲
        return new long[]{available, reportedMoved, context.lost()};
    }

    /** 拉取规则的上下文：预算与节点缓冲容量由引擎守住，规则只能通过 deposit 入账。 */
    private final class CustomPullContext implements PullContext {

        private final NodePos self;
        private final long budget;
        private final List<StorageRef> suppliers;
        private long deposited;

        CustomPullContext(NodePos self, long budget, List<StorageRef> suppliers) {
            this.self = self;
            this.budget = budget;
            this.suppliers = suppliers;
        }

        @Override
        public NodePos self() {
            return self;
        }

        @Override
        public long budget() {
            return budget;
        }

        @Override
        public long bufferSpace() {
            int capacity = nodeBufferCapacity(self);
            if (capacity < 0) {
                return Long.MAX_VALUE;
            }
            return Math.max(0L, capacity - nodeBuffer(self));
        }

        @Override
        public long bufferAmount() {
            return nodeBuffer(self);
        }

        @Override
        public List<StorageRef> suppliers() {
            return suppliers;
        }

        @Override
        public long deposit(long amount) {
            if (amount <= 0L) {
                return 0L;
            }
            long space = bufferSpace();
            if (budget != UNLIMITED) {
                space = Math.min(space, Math.max(0L, budget - deposited));
            }
            long stored = Math.min(space, amount);
            if (stored > 0L) {
                setNodeBuffer(self, nodeBuffer(self) + stored);
                deposited += stored;
            }
            return stored;
        }
    }

    /** 推送规则的上下文：预算、节点缓冲余量、"取走多少"与"损耗多少"由引擎记账。 */
    private final class CustomPushContext implements PushContext {

        private final NodePos self;
        private final long budget;
        private final List<StorageRef> targets;
        private long withdrawn;
        private long lost;

        CustomPushContext(NodePos self, long budget, List<StorageRef> targets) {
            this.self = self;
            this.budget = budget;
            this.targets = targets;
        }

        @Override
        public NodePos self() {
            return self;
        }

        @Override
        public long budget() {
            return budget;
        }

        @Override
        public long bufferAmount() {
            return nodeBuffer(self);
        }

        @Override
        public List<StorageRef> targets() {
            return targets;
        }

        @Override
        public long withdraw(long amount) {
            if (amount <= 0L) {
                return 0L;
            }
            long room = nodeBuffer(self);
            if (budget != UNLIMITED) {
                room = Math.min(room, Math.max(0L, budget - withdrawn));
            }
            long taken = Math.min(room, amount);
            if (taken > 0L) {
                setNodeBuffer(self, nodeBuffer(self) - taken);
                withdrawn += taken;
            }
            return taken;
        }

        @Override
        public void lost(long amount) {
            if (amount > 0L) {
                lost += amount;
            }
        }

        long withdrawn() {
            return withdrawn;
        }

        long lost() {
            return lost;
        }
    }

    /** 一对节点之间"实际生效"的边参数；多条平行边合并。 */
    private static final class EdgePlan {

        /** 每 tick 上限；{@link #UNLIMITED} 表示不限。 */
        final long capacity;

        /** 损耗，万分比。 */
        final int lossBasisPoints;

        EdgePlan(long capacity, int lossBasisPoints) {
            this.capacity = capacity;
            this.lossBasisPoints = lossBasisPoints;
        }
    }

    /**
     * 汇总 {@code from → to} 之间所有<b>启用的</b>平行边。
     *
     * <p>规则：容量按可用边求和（两条并联就是更大的带宽）；损耗取最小值（走最好那条）。
     * 全部边都停用时返回 {@code null}——这比返回"容量 0"更能表达"这条路被关掉了"，
     * 调用方也就不会把它当成"这个端点满了"。</p>
     */
    private EdgePlan edgePlan(NodePos from, NodePos to) {
        List<Edge<NodePos>> edges = graph.edgesBetween(from, to);
        boolean any = false;
        boolean limited = false;
        long capacity = 0L;
        int loss = 0;
        boolean lossSeen = false;
        for (int i = 0; i < edges.size(); i++) {
            EdgeAttrs attrs = edges.get(i).attrs;
            if (!attrs.enabled) {
                continue;
            }
            any = true;
            long perTick = perTickCapacity(attrs);
            if (perTick != UNLIMITED) {
                limited = true;
                capacity = saturatedAdd(capacity, perTick);
            }
            if (!lossSeen || attrs.lossBasisPoints < loss) {
                loss = attrs.lossBasisPoints;
                lossSeen = true;
            }
        }
        if (!any) {
            return null;
        }
        return new EdgePlan(limited ? capacity : UNLIMITED, loss);
    }

    /**
     * 一条边的每 tick 上限。
     *
     * <p>{@code capacity} 本身就是每 tick 上限；{@code rateLimit} 是每秒上限，
     * 换算成每 tick（向下取整，<b>至少 1</b>——否则配 10/t 会得到 0，表现为"怎么都不传"）。
     * 两者都是 0 表示不限。</p>
     */
    private static long perTickCapacity(EdgeAttrs attrs) {
        if (attrs.capacity > 0L) {
            return attrs.capacity;
        }
        if (attrs.rateLimit > 0L) {
            return Math.max(1L, attrs.rateLimit / 20L);
        }
        return UNLIMITED;
    }

    private static long saturatedAdd(long a, long b) {
        long sum = a + b;
        return sum < 0L ? Long.MAX_VALUE : sum;
    }

    /** 按万分比算损耗量；先除后乘，避免 {@code amount * basisPoints} 溢出。 */
    private static long lossOf(long amount, int basisPoints) {
        if (amount <= 0L || basisPoints <= 0) {
            return 0L;
        }
        if (basisPoints >= 10000) {
            return amount;
        }
        long whole = amount / 10000L;
        long rest = amount % 10000L;
        return whole * basisPoints + rest * basisPoints / 10000L;
    }

    /** 一个网络里唯一允许参与的无限源；没有或服务端禁用创造源时返回 null。 */
    private NodePos electStrongSource(List<NodePos> members) {
        if (!settings.allowCreativeStorage()) {
            return null;
        }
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
        NodeState state = states.get(pos);
        if (state != null && isCreativeNode(state)) {
            // 创造节点本身就是强源；策略关掉时按"不参与"处理
            return settings.allowCreativeStorage();
        }
        ResourceStorage storage = world.storageAt(pos);
        return storage != null && storage.valid() && storage.creative();
    }

    /** 节点是否处于启用状态；取不到节点按"未启用"处理。 */
    private boolean isNodeEnabled(NodePos pos) {
        NodeState state = states.get(pos);
        return state != null && state.settings().enabled();
    }

    /** 该节点是否声明了创造规则（{@link NodeRole#CREATIVE}）。 */
    private boolean isCreativeNode(NodePos pos) {
        NodeState state = states.get(pos);
        return state != null && isCreativeNode(state);
    }

    private static boolean isCreativeNode(NodeState state) {
        return state != null && state.type().hasRole(NodeRole.CREATIVE);
    }

    /**
     * 节点的资源身份：容器优先，没有容器时用类型上声明的 {@link ResourceKey}。
     *
     * <p>创造源通常没有容器，资源身份只能由注册时声明的 key 提供；
     * 这也是"注册任意 mod 的任何资源"的落点。</p>
     */
    private static ResourceKey effectiveResourceKey(NodeState state, ResourceStorage storage) {
        if (storage != null && storage.valid()) {
            return storage.key();
        }
        return state == null ? null : state.type().resource();
    }

    /** 该位置上的容器是不是创造/无限源；取不到容器按"不是"处理。 */
    private static boolean isCreativeStorage(ResourceStorage storage) {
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

    /**
     * 统计一组节点里"会向内取"或"会向外推"的节点数。
     *
     * @param pull {@code true} 统计取料方，{@code false} 统计推料方
     */
    private int countByDirection(List<NodePos> members, boolean pull) {
        int count = 0;
        for (int i = 0; i < members.size(); i++) {
            NodeState state = states.get(members.get(i));
            if (state != null && (pull ? pulls(state.type()) : pushes(state.type()))) {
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
            if (isCreativeNode(state)) {
                // 创造源本来就没有容器，不能报"容器失效"；孤立仍然值得提醒
                if (graph.neighbors(pos).isEmpty()) {
                    result.add(new Diagnostic(Diagnostic.Kind.ORPHAN_NODE, pos, "节点没有任何连接"));
                }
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

        // 被停用的边要单独报：玩家关掉一条边之后，"不传"和"根本没连"在界面上看起来一样
        for (int i = 0; i < sorted.size(); i++) {
            NodePos pos = sorted.get(i);
            List<Edge<NodePos>> out = graph.outEdges(pos);
            for (int e = 0; e < out.size(); e++) {
                Edge<NodePos> edge = out.get(e);
                if (!edge.attrs.enabled) {
                    result.add(new Diagnostic(Diagnostic.Kind.BLOCKED_EDGE, pos,
                            "到 " + edge.to + " 的边已被停用"));
                }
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
                // 没有容器的节点（创造源等）用类型上声明的资源参与一致性检查
                ResourceKey key = storage != null && storage.valid()
                        ? storage.key() : effectiveResourceKey(states.get(pos), null);
                if (key == null) {
                    continue;
                }
                if (resource == null) {
                    resource = key;
                } else if (!resource.equals(key)) {
                    result.add(new Diagnostic(Diagnostic.Kind.RESOURCE_MISMATCH, pos,
                            "网络 " + id + " 同时承载 " + resource + " 与 " + key));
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
    private static final String KEY_FILTER = "filter";
    private static final String KEY_FILTER_ALLOW_TYPES = "allowTypes";
    private static final String KEY_FILTER_DENY_TYPES = "denyTypes";
    private static final String KEY_FILTER_ALLOW_DIMENSIONS = "allowDimensions";
    private static final String KEY_FILTER_DENY_DIMENSIONS = "denyDimensions";
    private static final String KEY_FILTER_ALLOW_OWNERS = "allowOwners";
    private static final String KEY_FILTER_DENY_OWNERS = "denyOwners";
    private static final String KEY_FILTER_ALLOW_RESOURCES = "allowResources";
    private static final String KEY_FILTER_DENY_RESOURCES = "denyResources";
    private static final String KEY_NODE_BUFFER = "nodeBuffer";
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
    private static final String KEY_EXCLUSIONS = "exclusions";
    private static final String KEY_SCANNER = "scanner";
    private static final String KEY_TARGET = "target";

    /** 上一次读入或写出的根数据，用于保留引擎不认识的字段。 */
    private DataView rawRoot;

    /**
     * 读档时因"节点类型没注册"而没能加载的节点键。
     *
     * <p>写回时<b>只</b>保留这些条目。为什么不能保留"所有没写出来的条目"：
     * 玩家拆掉一个节点之后，它的条目同样不在"本次写出"的集合里，
     * 两者在数据上无法区分——全保留等于拆了又复活，全丢则会在附属没装时删档。
     * 只有存档里记录的"类型找不到"是真正的读档失败，才值得原样留着。</p>
     */
    private final Set<String> orphanNodes = new LinkedHashSet<String>();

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
        root.remove(KEY_EXCLUSIONS);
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
            entry.putLong(KEY_NODE_BUFFER, nodeBuffer(pos));
            entry.remove(KEY_FILTER);
            if (!state.filterSpec().isEmpty()) {
                writeFilter(entry.createChild(KEY_FILTER), state.filterSpec());
            }
        }
        appendOrphanEntries(root, previousRoot, KEY_NODES, orphanNodes, writtenNodes, nodeKeyExtractor);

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
        appendOrphanLinks(root, previousRoot, writtenLinks);

        List<NetworkId> ids = sortedNetworkIds();
        for (int i = 0; i < ids.size(); i++) {
            NetworkId id = ids.get(i);
            Network network = networks.get(id);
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

        // 排除表：扫描器的"别再连它"清单。按位置排序写出，保证同一状态得到同样的字节。
        List<NodePos> scanners = new ArrayList<NodePos>(excluded.keySet());
        Collections.sort(scanners);
        for (int i = 0; i < scanners.size(); i++) {
            NodePos scanner = scanners.get(i);
            Set<NodePos> targets = excluded.get(scanner);
            if (targets == null) {
                continue;
            }
            List<NodePos> sortedTargets = new ArrayList<NodePos>(targets);
            Collections.sort(sortedTargets);
            for (int t = 0; t < sortedTargets.size(); t++) {
                DataView entry = root.appendChild(KEY_EXCLUSIONS);
                writePos(entry.createChild(KEY_SCANNER), scanner);
                writePos(entry.createChild(KEY_TARGET), sortedTargets.get(t));
            }
        }

        rawRoot = root.copy();
        store.save(name, root);
        store.markChanged();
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
                orphanNodes.add(keyOf(pos));
                continue;
            }
            NodeSettings nodeSettings = entry.child(KEY_SETTINGS) == null
                    ? type.defaultSettings()
                    : NodeSettings.readFrom(entry.child(KEY_SETTINGS));
            UUID owner = parseUuid(entry.getString(KEY_OWNER, null));
            long networkId = entry.getLong(KEY_NETWORK_ID, -1L);
            NodeFilterSpec filterSpec;
            try {
                filterSpec = readFilter(entry.child(KEY_FILTER));
            } catch (RuntimeException exception) {
                // 过滤规则坏掉不能把整个节点/存档拖死；回落到空过滤器，
                // 但必须留下可追踪证据：过滤规则丢失会改变连接/传输语义。
                java.util.logging.Logger.getLogger("Topolib").log(
                        java.util.logging.Level.WARNING,
                        "读取节点过滤器失败，已回落到空过滤器：node=" + pos, exception);
                filterSpec = NodeFilterSpec.EMPTY;
            }
            states.put(pos, new NodeState(pos, type, nodeSettings, owner, filterSpec));
            nodeBuffers.put(pos, entry.getLong(KEY_NODE_BUFFER, 0L));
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

        List<DataView> exclusionEntries = root.children(KEY_EXCLUSIONS);
        for (int i = 0; i < exclusionEntries.size(); i++) {
            DataView entry = exclusionEntries.get(i);
            DataView scannerView = entry.child(KEY_SCANNER);
            DataView targetView = entry.child(KEY_TARGET);
            if (scannerView == null || targetView == null) {
                continue;
            }
            NodePos scanner = readPos(scannerView);
            if (!states.containsKey(scanner)) {
                // 扫描器没登记（类型未注册或方块已拆）：这条排除记录已经没有宿主，直接丢掉，
                // 否则会随着存档一直增长
                continue;
            }
            excludedSetFor(scanner).add(readPos(targetView));
        }

        reconcile();
        return true;
    }

    private void resetState() {
        states.clear();
        nodeBuffers.clear();
        graph.clear();
        index.clear();
        networks.clear();
        assignment.clear();
        excluded.clear();
        orphanNodes.clear();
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

    private static void writeFilter(DataView target, NodeFilterSpec spec) {
        writeStringSet(target, KEY_FILTER_ALLOW_TYPES, typeIds(spec.allowTypes()));
        writeStringSet(target, KEY_FILTER_DENY_TYPES, typeIds(spec.denyTypes()));
        writeStringSet(target, KEY_FILTER_ALLOW_DIMENSIONS, typeIds(spec.allowDimensions()));
        writeStringSet(target, KEY_FILTER_DENY_DIMENSIONS, typeIds(spec.denyDimensions()));
        writeStringSet(target, KEY_FILTER_ALLOW_OWNERS, uuids(spec.allowOwners()));
        writeStringSet(target, KEY_FILTER_DENY_OWNERS, uuids(spec.denyOwners()));
        writeStringSet(target, KEY_FILTER_ALLOW_RESOURCES, resources(spec.allowResources()));
        writeStringSet(target, KEY_FILTER_DENY_RESOURCES, resources(spec.denyResources()));
    }

    private static NodeFilterSpec readFilter(DataView source) {
        if (source == null) {
            return NodeFilterSpec.EMPTY;
        }
        NodeFilterSpec.Builder builder = NodeFilterSpec.builder();
        for (String value : readStringSet(source, KEY_FILTER_ALLOW_TYPES)) {
            builder.allowType(TypeId.parse(value));
        }
        for (String value : readStringSet(source, KEY_FILTER_DENY_TYPES)) {
            builder.denyType(TypeId.parse(value));
        }
        for (String value : readStringSet(source, KEY_FILTER_ALLOW_DIMENSIONS)) {
            builder.allowDimension(TypeId.parse(value));
        }
        for (String value : readStringSet(source, KEY_FILTER_DENY_DIMENSIONS)) {
            builder.denyDimension(TypeId.parse(value));
        }
        for (String value : readStringSet(source, KEY_FILTER_ALLOW_OWNERS)) {
            builder.allowOwner(UUID.fromString(value));
        }
        for (String value : readStringSet(source, KEY_FILTER_DENY_OWNERS)) {
            builder.denyOwner(UUID.fromString(value));
        }
        for (String value : readStringSet(source, KEY_FILTER_ALLOW_RESOURCES)) {
            builder.allowResource(ResourceKey.of(TypeId.parse(value)));
        }
        for (String value : readStringSet(source, KEY_FILTER_DENY_RESOURCES)) {
            builder.denyResource(ResourceKey.of(TypeId.parse(value)));
        }
        return builder.build();
    }

    private static List<String> typeIds(Collection<TypeId> values) {
        List<String> result = new ArrayList<String>(values.size());
        for (TypeId value : values) {
            result.add(value.toString());
        }
        return result;
    }

    private static List<String> uuids(Collection<UUID> values) {
        List<String> result = new ArrayList<String>(values.size());
        for (UUID value : values) {
            result.add(value.toString());
        }
        return result;
    }

    private static List<String> resources(Collection<ResourceKey> values) {
        List<String> result = new ArrayList<String>(values.size());
        for (ResourceKey value : values) {
            result.add(value.toString());
        }
        return result;
    }

    private static void writeStringSet(DataView target, String key, List<String> values) {
        for (int i = 0; i < values.size(); i++) {
            target.appendChild(key).putString("v", values.get(i));
        }
    }

    private static List<String> readStringSet(DataView source, String key) {
        List<DataView> entries = source.children(key);
        List<String> result = new ArrayList<String>(entries.size());
        for (int i = 0; i < entries.size(); i++) {
            String value = entries.get(i).getString("v", "");
            if (!value.isEmpty()) {
                result.add(value);
            }
        }
        return result;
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

    /**
     * 把上一份数据里"读档时就加载不了"的条目原样写回。
     *
     * @param preserve 只保留这些键；为空的集合表示一条都不保留
     * @param written  本次已经写出的键；避免同一个键写两遍
     */
    private static void appendOrphanEntries(DataView root, DataView previousRoot, String listKey,
                                            Set<String> preserve, Set<String> written,
                                            java.util.function.Function<DataView, String> keyExtractor) {
        if (previousRoot == null || preserve.isEmpty()) {
            return;
        }
        List<DataView> children = previousRoot.children(listKey);
        for (int i = 0; i < children.size(); i++) {
            DataView child = children.get(i);
            String key = keyExtractor.apply(child);
            if (key == null || written.contains(key) || !preserve.contains(key)) {
                continue;
            }
            appendCopy(root, listKey, child);
        }
    }

    /**
     * 保留"两端有一端是未知类型节点"的连接。
     *
     * <p>其余没写出来的连接一律按删除处理：玩家断开一条边之后它同样不在本次写出的集合里，
     * 若也保留，下一次读档就会把断开的边连回来。</p>
     */
    private void appendOrphanLinks(DataView root, DataView previousRoot, Set<String> written) {
        if (previousRoot == null || orphanNodes.isEmpty()) {
            return;
        }
        List<DataView> children = previousRoot.children(KEY_LINKS);
        for (int i = 0; i < children.size(); i++) {
            DataView child = children.get(i);
            String key = linkKeyExtractor.apply(child);
            if (key == null || written.contains(key)) {
                continue;
            }
            DataView fromView = child.child(KEY_FROM);
            DataView toView = child.child(KEY_TO);
            if (fromView == null || toView == null) {
                continue;
            }
            boolean touchesOrphan = orphanNodes.contains(keyOf(readPos(fromView)))
                    || orphanNodes.contains(keyOf(readPos(toView)));
            if (touchesOrphan) {
                appendCopy(root, KEY_LINKS, child);
            }
        }
    }

    private static void appendCopy(DataView root, String listKey, DataView source) {
        DataView entry = root.appendChild(listKey);
        String[] keys = source.keys();
        for (int k = 0; k < keys.length; k++) {
            entry.copyKey(source, keys[k]);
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
        Map<NetworkId, List<NodePos>> before = snapshotNetworkMembers();
        List<NodePos> sorted = sortedStates();
        // 关闭的节点等于从连通性里摘掉：它不再把两侧接成同一个网络。
        List<List<NodePos>> components = activeComponents(sorted);

        Map<NodePos, UUID> owners = new LinkedHashMap<NodePos, UUID>();
        for (int i = 0; i < sorted.size(); i++) {
            NodePos pos = sorted.get(i);
            NodeState state = states.get(pos);
            if (state != null && state.settings().enabled() && state.owner() != null) {
                owners.put(pos, state.owner());
            }
        }

        NetworkReconciler.ReconcileResult result = NetworkReconciler.reconcile(
                components, assignment, networks, owners, nextNetworkId, settings.networkCapacity());

        assignment = new LinkedHashMap<NodePos, NetworkId>(result.assignment);
        networks = new LinkedHashMap<NetworkId, Network>(result.networks);
        nextNetworkId = result.nextNetworkId;

        // 关闭的节点不能保留网络标记
        Set<NodePos> active = new LinkedHashSet<NodePos>();
        for (int i = 0; i < components.size(); i++) {
            active.addAll(components.get(i));
        }
        List<NodePos> inactive = new ArrayList<NodePos>();
        List<NodePos> assigned = new ArrayList<NodePos>(assignment.keySet());
        for (int i = 0; i < assigned.size(); i++) {
            if (!active.contains(assigned.get(i))) {
                inactive.add(assigned.get(i));
            }
        }
        dropNetwork(inactive);

        // 本体规则：分量至少 2 个节点、且存在"启用且分数够"的本体，才保留网络；
        // 否则移除网络标记（孤立节点、只有锚点/容器的分量都没有网络）。
        for (int c = 0; c < components.size(); c++) {
            List<NodePos> members = components.get(c);
            NodePos core = members.size() < 2 ? null : electCore(members);
            if (core == null) {
                dropNetwork(members);
                continue;
            }
            NetworkId id = assignment.get(core);
            Network network = id == null ? null : networks.get(id);
            if (network == null) {
                dropNetwork(members);
                continue;
            }
            NodeState coreState = states.get(core);
            UUID coreOwner = coreState == null ? null : coreState.owner();
            if (network.owner() == null ? coreOwner != null : !network.owner().equals(coreOwner)) {
                networks.put(id, network.withOwner(coreOwner));
            }
        }
        topologyVersion++;
        fireNetworkChanges(before);
    }

    /** 在 reconcile 之前记录每个网络的成员快照。 */
    private Map<NetworkId, List<NodePos>> snapshotNetworkMembers() {
        Map<NetworkId, List<NodePos>> result = new LinkedHashMap<NetworkId, List<NodePos>>();
        List<NetworkId> ids = sortedNetworkIds();
        for (int i = 0; i < ids.size(); i++) {
            NetworkId id = ids.get(i);
            result.put(id, nodesOfNetwork(id));
        }
        return result;
    }

    /** 对比 reconcile 前后，按标识排序派发网络创建/更新/移除事件。 */
    private void fireNetworkChanges(Map<NetworkId, List<NodePos>> before) {
        Map<NetworkId, List<NodePos>> after = snapshotNetworkMembers();
        Set<NetworkId> ids = new TreeSet<NetworkId>();
        ids.addAll(before.keySet());
        ids.addAll(after.keySet());
        for (NetworkId id : ids) {
            List<NodePos> oldMembers = before.get(id);
            List<NodePos> newMembers = after.get(id);
            if (oldMembers == null) {
                fire(new NetworkChangedEvent(id, NetworkChangedEvent.Kind.CREATED,
                        newMembers, topologyVersion));
            } else if (newMembers == null) {
                fire(new NetworkChangedEvent(id, NetworkChangedEvent.Kind.REMOVED,
                        oldMembers, topologyVersion));
            } else if (!oldMembers.equals(newMembers)) {
                fire(new NetworkChangedEvent(id, NetworkChangedEvent.Kind.UPDATED,
                        newMembers, topologyVersion));
            }
        }
    }

    /** 只把"启用"的节点算进连通性；关闭的节点等于从图里摘掉。 */
    private List<List<NodePos>> activeComponents(List<NodePos> sorted) {
        Map<NodePos, NodePos> parent = new LinkedHashMap<NodePos, NodePos>();
        for (int i = 0; i < sorted.size(); i++) {
            NodePos pos = sorted.get(i);
            NodeState state = states.get(pos);
            if (state != null && state.settings().enabled()) {
                parent.put(pos, pos);
            }
        }
        List<NodePos> nodes = new ArrayList<NodePos>(parent.keySet());
        for (int i = 0; i < nodes.size(); i++) {
            NodePos pos = nodes.get(i);
            List<NodePos> neighbors = graph.neighbors(pos);
            for (int n = 0; n < neighbors.size(); n++) {
                NodePos other = neighbors.get(n);
                if (parent.containsKey(other)) {
                    union(parent, pos, other);
                }
            }
        }
        Map<NodePos, List<NodePos>> grouped = new LinkedHashMap<NodePos, List<NodePos>>();
        for (int i = 0; i < nodes.size(); i++) {
            NodePos pos = nodes.get(i);
            NodePos root = find(parent, pos);
            List<NodePos> list = grouped.get(root);
            if (list == null) {
                list = new ArrayList<NodePos>();
                grouped.put(root, list);
            }
            list.add(pos);
        }
        return new ArrayList<List<NodePos>>(grouped.values());
    }

    private static NodePos find(Map<NodePos, NodePos> parent, NodePos pos) {
        NodePos current = pos;
        while (!parent.get(current).equals(current)) {
            current = parent.get(current);
        }
        NodePos root = current;
        current = pos;
        while (!parent.get(current).equals(current)) {
            NodePos next = parent.get(current);
            parent.put(current, root);
            current = next;
        }
        return root;
    }

    private static void union(Map<NodePos, NodePos> parent, NodePos a, NodePos b) {
        NodePos rootA = find(parent, a);
        NodePos rootB = find(parent, b);
        if (!rootA.equals(rootB)) {
            parent.put(rootB, rootA);
        }
    }

    /** 选出分量里的网络本体；关闭的节点不参与，同分保持位置序（members 已排序）。 */
    private NodePos electCore(List<NodePos> members) {
        NodePos best = null;
        int bestScore = CorePriority.ELIGIBLE - 1;
        for (int i = 0; i < members.size(); i++) {
            NodePos pos = members.get(i);
            NodeState state = states.get(pos);
            if (state == null || !state.settings().enabled()) {
                continue;
            }
            int score = CorePriority.scoreOf(state.type());
            if (score < CorePriority.ELIGIBLE) {
                continue;
            }
            if (score > bestScore) {
                best = pos;
                bestScore = score;
            }
        }
        return best;
    }

    /** 移除一组节点的网络标记；网络没有成员后一并删除。 */
    private void dropNetwork(List<NodePos> members) {
        Set<NetworkId> touched = new LinkedHashSet<NetworkId>();
        for (int i = 0; i < members.size(); i++) {
            NetworkId id = assignment.remove(members.get(i));
            if (id != null) {
                touched.add(id);
            }
        }
        for (NetworkId id : touched) {
            if (!assignment.containsValue(id)) {
                networks.remove(id);
            }
        }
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

    /** 该连通分量当前是否已经是一个"网络"（有 assignment）。 */
    private boolean componentHasNetwork(int component) {
        List<NodePos> sorted = sortedStates();
        for (int i = 0; i < sorted.size(); i++) {
            NodePos pos = sorted.get(i);
            if (graph.componentId(pos) == component && assignment.get(pos) != null) {
                return true;
            }
        }
        return false;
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
