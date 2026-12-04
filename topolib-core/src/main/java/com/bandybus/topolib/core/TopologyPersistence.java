package com.bandybus.topolib.core;

import com.bandybus.topolib.api.DataView;
import com.bandybus.topolib.api.MemoryDataView;
import com.bandybus.topolib.api.NetworkId;
import com.bandybus.topolib.api.NodeFilterSpec;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.graph.Edge;
import com.bandybus.topolib.graph.EdgeAttrs;
import com.bandybus.topolib.graph.SimpleGraph;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * {@link Topology} 的持久化实现：把引擎状态编码进 {@link DataView}，或从其中解码。
 *
 * <p><b>未知字段保留</b>（设计不变量 I6）：写出时以上次读入的数据为底本重写，
 * 引擎不认识的顶层键、条目内字段、以及类型未注册而没能加载的节点/连接都会原样写回。
 * 这条保证一次版本升级不会把玩家的数据洗掉。</p>
 *
 * <p><b>孤儿条目</b>：读档时因“节点类型没注册”而加载失败的节点键记录在
 * {@link #orphanNodes}，写回时只保留这些条目。玩家拆掉的节点在数据上与孤儿条目
 * 无法区分，所以不能“保留所有没写出来的条目”，否则会表现为拆了又复活。</p>
 *
 * <p>包内私有：持久化不是公开 API，外部只能通过 {@link Topology#saveTo} /
 * {@link Topology#loadFrom} 使用。本类不依赖 Minecraft 或任何加载器，只依赖
 * core / api / graph 三层。</p>
 */
final class TopologyPersistence {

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
    private static final String KEY_STACK_DIRECTION = "stackDirection";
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

    private final Topology topology;

    /** 上一次读入或写出的根数据，用于保留引擎不认识的字段。 */
    private DataView rawRoot;

    /** 读档时因“节点类型没注册”而没能加载的节点键；写回时原样保留。 */
    private final Set<String> orphanNodes = new LinkedHashSet<String>();

    TopologyPersistence(Topology topology) {
        if (topology == null) {
            throw new NullPointerException("topology 不能为 null");
        }
        this.topology = topology;
    }

    /**
     * 把当前状态写入存储。
     *
     * @see Topology#saveTo(DataStore, String)
     */
    void saveTo(DataStore store, String name) {
        if (store == null) {
            throw new NullPointerException("store 不能为 null");
        }
        if (name == null) {
            throw new NullPointerException("name 不能为 null");
        }
        Map<NodePos, NodeState> states = topology.statesForPersistence();
        Map<NodePos, NetworkId> assignment = topology.assignmentForPersistence();
        Map<NetworkId, Network> networks = topology.networksForPersistence();
        Map<NodePos, Set<NodePos>> excluded = topology.exclusionsForPersistence();
        SimpleGraph<NodePos> graph = topology.graphForPersistence();

        DataView previousRoot = rawRoot;
        DataView root = previousRoot == null ? new MemoryDataView() : previousRoot.copy();
        root.remove(KEY_NODES);
        root.remove(KEY_LINKS);
        root.remove(KEY_NETWORKS);
        root.remove(KEY_EXCLUSIONS);
        root.putInt(KEY_DATA_VERSION, Topology.DATA_VERSION);
        root.putLong(KEY_NEXT_NETWORK, topology.nextNetworkIdForPersistence());

        List<NodePos> sorted = topology.sortedStatesForPersistence();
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
            entry.putLong(KEY_NODE_BUFFER, topology.nodeBuffer(pos));
            com.bandybus.topolib.api.StackDirection stackDirection =
                    topology.stackDirectionAt(pos);
            if (stackDirection != null) {
                entry.putString(KEY_STACK_DIRECTION, stackDirection.name());
            }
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

        List<NetworkId> ids = topology.sortedNetworkIdsForPersistence();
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
     * @see Topology#loadFrom(DataStore, String)
     */
    boolean loadFrom(DataStore store, String name) {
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
        if (version > Topology.DATA_VERSION) {
            throw new IllegalStateException("存档格式版本 " + version
                    + " 高于本代码支持的 " + Topology.DATA_VERSION + "，拒绝读取以免损坏数据");
        }
        // 版本 0 与 1 布局相同（0 是本字段出现之前写下的初版），无需搬运。

        resetState();
        rawRoot = root.copy();
        long nextNetworkId = Math.max(0L, root.getLong(KEY_NEXT_NETWORK, 0L));

        Map<NodePos, NodeState> states = topology.statesForPersistence();
        Map<NodePos, Long> nodeBuffers = topology.buffersForPersistence();
        Map<NodePos, NetworkId> assignment = topology.assignmentForPersistence();
        SimpleGraph<NodePos> graph = topology.graphForPersistence();
        NodeTypes types = topology.typesForPersistence();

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
            String directionName = entry.getString(KEY_STACK_DIRECTION, null);
            if (directionName != null) {
                try {
                    topology.stackDirectionsForPersistence().put(pos,
                            com.bandybus.topolib.api.StackDirection.valueOf(directionName));
                } catch (IllegalArgumentException ignored) {
                    // 旧存档/损坏值：保持未设置，不阻塞整个节点加载。
                }
            }
            graph.addNode(pos);
            topology.indexForPersistence().update(pos, pos.x(), pos.y(), pos.z());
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
                    entry.getLong(KEY_CAPACITY, topology.defaultNetworkCapacity()),
                    entry.getInt(KEY_PRIORITY, 0));
            topology.networksForPersistence().put(network.id(), network);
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
            topology.exclusionSetForPersistence(scanner).add(readPos(targetView));
        }

        topology.nextNetworkIdForPersistence(nextNetworkId);
        topology.reconcileForPersistence();
        return true;
    }

    private void resetState() {
        topology.resetEngineState();
        rawRoot = null;
        orphanNodes.clear();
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
}
