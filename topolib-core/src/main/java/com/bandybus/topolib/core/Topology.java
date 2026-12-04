package com.bandybus.topolib.core;

import com.bandybus.topolib.api.ConnectDirection;
import com.bandybus.topolib.api.ConnectPolicy;
import com.bandybus.topolib.api.CorePriority;
import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.NodeFilter;
import com.bandybus.topolib.api.NodeFilterSpec;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.api.NetworkId;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStorage;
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
import com.bandybus.topolib.graph.spatial.SpatialHashIndex;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import com.bandybus.topolib.api.StackStorage;
import java.util.HashMap;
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

    /** 一次扫描里单个扫描器最多建立多少条自动连接，防止大范围扫描卡死。 */
    static final int MAX_AUTO_LINKS_PER_SCAN = 64;

    private final NodeTypes types;
    private final ConnectPolicy policy;
    private final WorldAccess world;
    private final TopologySettings settings;
    private final TopologyPersistence persistence;
    private final TopologySettlement settlement;
    private final Map<NodePos, StackStorage> stackStorages = new HashMap<NodePos, StackStorage>();
    private final Map<NodePos, com.bandybus.topolib.api.StackDirection> stackDirections =
            new HashMap<NodePos, com.bandybus.topolib.api.StackDirection>();
    private final TopologyScanner scanner;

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
    private List<NodePos> sortedStatesCache;
    private long sortedStatesVersion = -1L;
    private List<NetworkId> sortedNetworkIdsCache;
    private long sortedNetworkIdsVersion = -1L;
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
        this.persistence = new TopologyPersistence(this);
        this.settlement = new TopologySettlement(this);
        this.scanner = new TopologyScanner(this);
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
    /** 给已登记节点绑定多资源容器；不会自动登记节点。 */
    public boolean setStackStorage(NodePos pos, StackStorage storage) {
        if (pos == null || storage == null || !isRegistered(pos)) {
            return false;
        }
        stackStorages.put(pos, storage);
        return true;
    }

    public boolean setStackDirection(NodePos pos, com.bandybus.topolib.api.StackDirection direction) {
        if (pos == null || direction == null || !isRegistered(pos)) {
            return false;
        }
        stackDirections.put(pos, direction);
        return true;
    }

    public com.bandybus.topolib.api.StackDirection stackDirectionAt(NodePos pos) {
        return stackDirections.get(pos);
    }

    /** 包内持久化用。 */
    Map<NodePos, com.bandybus.topolib.api.StackDirection> stackDirectionsForPersistence() {
        return stackDirections;
    }



    public StackStorage stackStorageAt(NodePos pos) {
        return stackStorages.get(pos);
    }

    /** 快照，避免结算时被并发修改。 */
    public Map<NodePos, StackStorage> stackStoragesSnapshot() {
        return new HashMap<NodePos, StackStorage>(stackStorages);
    }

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
        return scanner.scan();
    }

    // ------------------------------------------------------------------ 扫描支撑

    /*
     * 下面这些包内访问器只给同包的 {@link TopologyScanner} 使用。
     * 引擎字段仍是 private；自动扫描需要读写这些状态，所以只在这里开一条窄口子，
     * 公开 API 不因此扩大。
     */

    List<NodePos> sortedStatesForScanner() {
        return sortedStates();
    }

    NodeState stateForScanner(NodePos pos) {
        return states.get(pos);
    }

    boolean isRegisteredForScanner(NodePos pos) {
        return states.containsKey(pos);
    }

    WorldAccess worldForScanner() {
        return world;
    }

    TopologySettings settingsForScanner() {
        return settings;
    }

    SimpleGraph<NodePos> graphForScanner() {
        return graph;
    }

    SpatialHashIndex<NodePos> indexForScanner() {
        return index;
    }

    boolean isCreativeNodeForScanner(NodeState state) {
        return isCreativeNode(state);
    }

    void reconcileForScanner() {
        reconcile();
    }

    /** 扫描器的自动连接入口；内部与 {@link #connectAuto} 完全相同。 */
    ConnectResult connectAutoForScanner(NodePos a, NodePos b) {
        return connectAuto(a, b);
    }

    /** 扫描回收自动边后补发删除事件：先协调，再逐条派发，顺序与原实现一致。 */
    void fireAutoLinkRemoved(NodePos from, NodePos to) {
        fire(new LinkChangedEvent(from, to, false, true, topologyVersion));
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
        return settlement.settle();
    }

    void fireSettlement(TransferReport report) {
        fire(new SettlementEvent(report.moved(), report.lost(), report.created(),
                report.sourceCount(), report.sinkCount(), report.perNetwork(), topologyVersion));
    }

    // ------------------------------------------------------------------ 结算支撑

    /*
     * 下面这些包内访问器只给同包的 {@link TopologySettlement} 使用。
     * 引擎字段仍是 private；结算需要读写这些状态，所以只在这里开一条窄口子，
     * 公开 API 不因此扩大。
     */

    NodeState stateForSettlement(NodePos pos) {
        return states.get(pos);
    }

    boolean isAssignedForSettlement(NodePos pos) {
        return assignment.containsKey(pos);
    }

    NetworkId assignedNetworkForSettlement(NodePos pos) {
        return assignment.get(pos);
    }

    Map<NetworkId, Network> networksForSettlement() {
        return networks;
    }

    SimpleGraph<NodePos> graphForSettlement() {
        return graph;
    }

    WorldAccess worldForSettlement() {
        return world;
    }

    TopologySettings settingsForSettlement() {
        return settings;
    }

    List<NodePos> sortedStatesForSettlement() {
        return sortedStates();
    }

    List<NetworkId> sortedNetworkIdsForSettlement() {
        return sortedNetworkIds();
    }

    List<List<NodePos>> activeComponentsForSettlement(List<NodePos> sorted) {
        return activeComponents(sorted);
    }

    void removeNodeForSettlement(NodePos pos) {
        removeNodeInternal(pos);
    }

    void reconcileForSettlement() {
        reconcile();
    }

    // ---- 结算与连接/诊断共用的判定 ----

    /** 一个网络里唯一允许参与的无限源由 {@link TopologySettlement} 选出。 */
    boolean isStrongSource(NodePos pos) {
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

    /** 该节点是否声明了创造规则（{@link NodeRole#CREATIVE}）。 */
    boolean isCreativeNode(NodePos pos) {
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

    /**
     * 把当前状态写入存储。
     *
     * <p><b>未知字段保留</b>：以上次读入的数据为底本重写，引擎不认识的顶层键、
     * 条目内字段、以及类型未注册而没能加载的节点/连接/网络都会被原样写回。
     * 这条是设计不变量 I6 的要求——一次版本升级不该把玩家的数据洗掉。</p>
     *
     * <p>编码细节在 {@link TopologyPersistence}；这里只保留公开入口。</p>
     */
    public void saveTo(DataStore store, String name) {
        persistence.saveTo(store, name);
    }

    /**
     * 从存储读取。
     *
     * @return 存储里没有数据时返回 {@code false}
     * @throws IllegalStateException 存档版本高于代码版本（拒绝硬读），
     *                               或存档里引用了未注册的节点类型
     */
    public boolean loadFrom(DataStore store, String name) {
        return persistence.loadFrom(store, name);
    }

    // ------------------------------------------------------------------ 持久化支撑

    /*
     * 下面这些包内访问器只给同包的 {@link TopologyPersistence} 使用。
     * 引擎字段保持 private，公开 API 不因此扩大；持久化需要原样读写这些状态，
     * 所以只在这里开一条窄口子。
     */

    Map<NodePos, NodeState> statesForPersistence() {
        return states;
    }

    Map<NodePos, Long> buffersForPersistence() {
        return nodeBuffers;
    }

    Map<NodePos, Set<NodePos>> exclusionsForPersistence() {
        return excluded;
    }

    Map<NetworkId, Network> networksForPersistence() {
        return networks;
    }

    Map<NodePos, NetworkId> assignmentForPersistence() {
        return assignment;
    }

    SimpleGraph<NodePos> graphForPersistence() {
        return graph;
    }

    SpatialHashIndex<NodePos> indexForPersistence() {
        return index;
    }

    NodeTypes typesForPersistence() {
        return types;
    }

    long defaultNetworkCapacity() {
        return settings.networkCapacity();
    }

    long nextNetworkIdForPersistence() {
        return nextNetworkId;
    }

    void nextNetworkIdForPersistence(long value) {
        nextNetworkId = value;
    }

    Set<NodePos> exclusionSetForPersistence(NodePos scanner) {
        return excludedSetFor(scanner);
    }

    List<NodePos> sortedStatesForPersistence() {
        return sortedStates();
    }

    List<NetworkId> sortedNetworkIdsForPersistence() {
        return sortedNetworkIds();
    }

    void reconcileForPersistence() {
        reconcile();
    }

    /**
     * 读档前清空引擎状态（含排序缓存失效）。
     *
     * <p>持久化类自己负责 {@code rawRoot} / 孤儿节点；这里只处理引擎侧字段。
     * 排序缓存必须一起失效：读档不会推进 {@code topologyVersion}，否则
     * {@link #sortedStates()} / {@link #sortedNetworkIds()} 会返回上一份存档的旧列表。</p>
     */
    void resetEngineState() {
        states.clear();
        nodeBuffers.clear();
        graph.clear();
        index.clear();
        networks.clear();
        assignment.clear();
        excluded.clear();
        nextNetworkId = 0L;
        sortedStatesCache = null;
        sortedStatesVersion = -1L;
        sortedNetworkIdsCache = null;
        sortedNetworkIdsVersion = -1L;
    }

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
        if (sortedStatesCache == null || sortedStatesVersion != topologyVersion) {
            List<NodePos> sorted = new ArrayList<NodePos>(states.keySet());
            Collections.sort(sorted);
            sortedStatesCache = sorted;
            sortedStatesVersion = topologyVersion;
        }
        return new ArrayList<NodePos>(sortedStatesCache);
    }

    private List<NetworkId> sortedNetworkIds() {
        if (sortedNetworkIdsCache == null || sortedNetworkIdsVersion != topologyVersion) {
            List<NetworkId> ids = new ArrayList<NetworkId>(networks.keySet());
            Collections.sort(ids);
            sortedNetworkIdsCache = ids;
            sortedNetworkIdsVersion = topologyVersion;
        }
        return new ArrayList<NetworkId>(sortedNetworkIdsCache);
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
