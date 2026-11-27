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

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 拓扑引擎：把图结构、网络身份、连接判定与资源结算组装起来。
 *
 * <p><b>本版本（v0.1）只做直供</b>：同一网络内，具备 {@link NodeRole#OFFER} 的节点把资源
 * 送给具备 {@link NodeRole#ACCEPT} 或 {@link NodeRole#STORE} 的节点。
 * 无线缓冲（{@code WIRELESS_TX}/{@code WIRELESS_RX}）与 {@code RELAY} 的语义留到后续版本，
 * 当前这些角色只参与连接方向推导，不产生额外的传输行为。</p>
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

    private final NodeTypes types;
    private final ConnectPolicy policy;
    private final WorldAccess world;
    private final TopologySettings settings;

    private final SimpleGraph<NodePos> graph = new SimpleGraph<NodePos>();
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
                graph.addEdge(from, to, EdgeAttrs.DEFAULT);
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

    // ------------------------------------------------------------------ 结算

    /**
     * 结算一 tick：在每个网络内把源的资源按最大最小公平分给汇。
     *
     * <p>顺序是"先插入、再抽取精确的量"，因此任何时刻都不会凭空造出资源；
     * 如果容器违反了模拟契约导致装不进去，会把多抽出来的部分退回源，
     * 仍然退不掉才抛异常。</p>
     */
    public TransferReport settle() {
        long moved = 0L;
        int sourceTotal = 0;
        int sinkTotal = 0;
        Map<NetworkId, Long> perNetwork = new LinkedHashMap<NetworkId, Long>();
        List<NodePos> broken = new ArrayList<NodePos>();

        List<NetworkId> ids = sortedNetworkIds();
        for (int i = 0; i < ids.size(); i++) {
            NetworkId id = ids.get(i);
            List<NodePos> members = nodesOfNetwork(id);
            if (members.isEmpty()) {
                continue;
            }

            List<Endpoint> sources = new ArrayList<Endpoint>();
            List<Endpoint> sinks = new ArrayList<Endpoint>();
            ResourceKey resource = null;
            boolean mismatch = false;

            for (int m = 0; m < members.size(); m++) {
                NodePos pos = members.get(m);
                NodeState state = states.get(pos);
                if (state == null || !state.settings().enabled()) {
                    continue;
                }
                if (!world.isLoaded(pos)) {
                    // 区块未加载：跳过，绝不能当成"容器失效"注销掉
                    continue;
                }
                ResourceStorage storage = world.storageAt(pos);
                if (storage == null || !storage.valid()) {
                    broken.add(pos);
                    continue;
                }
                if (resource == null) {
                    resource = storage.key();
                } else if (!resource.equals(storage.key())) {
                    mismatch = true;
                    break;
                }
                long limit = transferLimit(state);
                if (state.type().hasRole(NodeRole.OFFER) && !storage.creative()) {
                    sources.add(new Endpoint(pos, storage, limit));
                }
                if (state.type().hasRole(NodeRole.ACCEPT) || state.type().hasRole(NodeRole.STORE)) {
                    sinks.add(new Endpoint(pos, storage, limit));
                }
            }

            if (mismatch || sources.isEmpty() || sinks.isEmpty()) {
                continue;
            }

            long networkMoved = transfer(sources, sinks);
            if (networkMoved > 0L) {
                perNetwork.put(id, Long.valueOf(networkMoved));
                moved += networkMoved;
            }
            sourceTotal += sources.size();
            sinkTotal += sinks.size();
        }

        for (int i = 0; i < broken.size(); i++) {
            removeNodeInternal(broken.get(i));
        }
        if (!broken.isEmpty()) {
            reconcile();
        }
        return new TransferReport(moved, sourceTotal, sinkTotal, perNetwork);
    }

    /** 单个网络内的一次搬运；返回实际搬入汇的总量。 */
    private long transfer(List<Endpoint> sources, List<Endpoint> sinks) {
        int slotCount = sinks.size();
        long[] demands = new long[slotCount];
        long[] limits = new long[slotCount];
        long totalDemand = 0L;

        for (int i = 0; i < slotCount; i++) {
            Endpoint sink = sinks.get(i);
            long space = Math.max(0L, sink.storage.space());
            long capped = sink.limit == UNLIMITED ? space : Math.min(space, sink.limit);
            long accepted = sink.storage.insert(capped, true);
            if (accepted < 0L || accepted > capped) {
                throw new IllegalStateException("容器 insert(simulate) 返回越界值："
                        + accepted + "（请求 " + capped + "）");
            }
            demands[i] = accepted;
            limits[i] = sink.limit;
            totalDemand += accepted;
        }
        if (totalDemand == 0L) {
            return 0L;
        }

        long totalSupply = 0L;
        for (int i = 0; i < sources.size(); i++) {
            Endpoint source = sources.get(i);
            long want = source.limit == UNLIMITED ? Long.MAX_VALUE : source.limit;
            long available = source.storage.extract(want, true);
            if (available < 0L) {
                throw new IllegalStateException("容器 extract(simulate) 返回负数：" + available);
            }
            totalSupply += available;
            if (totalSupply < 0L) {
                totalSupply = Long.MAX_VALUE;
            }
        }
        if (totalSupply == 0L) {
            return 0L;
        }

        long available = Math.min(totalSupply, totalDemand);
        long[] allocation = WaterFillingAllocator.allocate(demands, limits, available);

        long planned = 0L;
        for (int i = 0; i < slotCount; i++) {
            planned += allocation[i];
        }
        if (planned == 0L) {
            return 0L;
        }

        long[] taken = new long[sources.size()];
        long extracted = 0L;
        for (int i = 0; i < sources.size() && extracted < planned; i++) {
            Endpoint source = sources.get(i);
            long want = planned - extracted;
            if (source.limit != UNLIMITED) {
                want = Math.min(want, source.limit);
            }
            if (want <= 0L) {
                continue;
            }
            long got = source.storage.extract(want, false);
            if (got < 0L || got > want) {
                throw new IllegalStateException("容器 extract 返回越界值：" + got + "（请求 " + want + "）");
            }
            taken[i] = got;
            extracted += got;
        }
        if (extracted == 0L) {
            return 0L;
        }

        long remaining = extracted;
        long inserted = 0L;
        for (int i = 0; i < slotCount && remaining > 0L; i++) {
            long want = Math.min(allocation[i], remaining);
            if (want <= 0L) {
                continue;
            }
            Endpoint sink = sinks.get(i);
            long got = sink.storage.insert(want, false);
            if (got < 0L || got > want) {
                throw new IllegalStateException("容器 insert 返回越界值：" + got + "（请求 " + want + "）");
            }
            inserted += got;
            remaining -= got;
        }

        if (remaining > 0L) {
            // 汇没有接收全部已抽出的量：把差额退回源，保证不凭空产生资源
            for (int i = sources.size() - 1; i >= 0 && remaining > 0L; i--) {
                if (taken[i] <= 0L) {
                    continue;
                }
                Endpoint source = sources.get(i);
                long back = source.storage.insert(Math.min(remaining, taken[i]), false);
                if (back > 0L) {
                    remaining -= back;
                }
            }
            if (remaining > 0L) {
                throw new IllegalStateException("有 " + remaining + " 个资源既装不进汇也退不回源，"
                        + "容器违反了模拟契约");
            }
        }
        return inserted;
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

    private static final class Endpoint {

        final NodePos pos;
        final ResourceStorage storage;
        final long limit;

        Endpoint(NodePos pos, ResourceStorage storage, long limit) {
            this.pos = pos;
            this.storage = storage;
            this.limit = limit;
        }
    }
}
