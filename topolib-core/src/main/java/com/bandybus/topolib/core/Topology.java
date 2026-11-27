package com.bandybus.topolib.core;

import com.bandybus.topolib.api.ConnectDirection;
import com.bandybus.topolib.api.ConnectPolicy;
import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.NodeFilter;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.api.NetworkId;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStorage;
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
