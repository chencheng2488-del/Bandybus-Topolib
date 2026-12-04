package com.bandybus.topolib.core;

import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.DataView;
import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.MemoryDataView;
import com.bandybus.topolib.api.NetworkId;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.api.TypeId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PersistenceTest {

    private static final String NAME = "test_topology";

    private TestSupport.TestWorld world;
    private NodeTypes types;
    private TestSupport.MemoryStore store;
    private Topology topology;

    @BeforeEach
    void setUp() {
        world = new TestSupport.TestWorld();
        types = TestSupport.types();
        store = new TestSupport.MemoryStore();
        topology = newTopology();
    }

    private Topology newTopology() {
        return new Topology(types, DeclarativeConnectPolicy.INSTANCE, world, TopologySettings.DEFAULT);
    }

    private void add(int x, TypeId type, long capacity, long initial) {
        NodePos pos = TestSupport.pos(x);
        world.put(pos, new TestSupport.TestStorage(TestSupport.MANA, capacity, initial));
        topology.register(pos, types.require(type), null);
    }

    @Test
    void stackDirectionSurvivesReload() {
        add(0, TestSupport.SOURCE_ID, 1000L, 0L);
        assertTrue(topology.setStackDirection(TestSupport.pos(0),
                com.bandybus.topolib.api.StackDirection.SINK));
        topology.saveTo(store, NAME);
        Topology restored = newTopology();
        assertTrue(restored.loadFrom(store, NAME));
        assertEquals(com.bandybus.topolib.api.StackDirection.SINK,
                restored.stackDirectionAt(TestSupport.pos(0)));
    }

    @Test
    void missingDataReturnsFalse() {
        assertFalse(topology.loadFrom(store, NAME));
    }

    @Test
    void emptyTopologyRoundTrips() {
        topology.saveTo(store, NAME);
        assertTrue(store.dirty, "写入后必须标记脏，否则永远不会落盘");

        Topology restored = newTopology();
        assertTrue(restored.loadFrom(store, NAME));
        assertEquals(0, restored.nodeCount());
        assertTrue(restored.networks().isEmpty());
    }

    @Test
    void nodesLinksNetworksAndSettingsSurvive() {
        UUID owner = UUID.randomUUID();
        world.put(TestSupport.pos(0), new TestSupport.TestStorage(TestSupport.MANA, 1000L, 250L));
        topology.register(TestSupport.pos(0), types.require(TestSupport.SOURCE_ID), owner);
        add(1, TestSupport.SINK_ID, 1000L, 0L);
        add(2, TestSupport.SINK_ID, 1000L, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));
        topology.connect(TestSupport.pos(0), TestSupport.pos(2));
        NetworkId originalNetwork = topology.networkAt(TestSupport.pos(0)).id();

        // 关闭节点后它被摘出连通性：存档仍要保留节点/连线/设置，但网络标记应当消失
        topology.updateSettings(TestSupport.pos(0), nodeSettingsWithRateAndRange());
        topology.saveTo(store, NAME);

        Topology restored = newTopology();
        assertTrue(restored.loadFrom(store, NAME));

        assertEquals(3, restored.nodeCount());
        assertTrue(restored.isDirectlyLinked(TestSupport.pos(0), TestSupport.pos(1)));
        assertTrue(restored.isDirectlyLinked(TestSupport.pos(0), TestSupport.pos(2)));
        assertNull(restored.networkAt(TestSupport.pos(0)),
                "关闭的节点没有网络（但它和连线的数据仍然保留）");
        assertEquals(owner, restored.ownerAt(TestSupport.pos(0)), "归属必须保留");
        assertNull(restored.ownerAt(TestSupport.pos(1)));
        assertEquals(11, restored.settingsAt(TestSupport.pos(0)).rate());
        assertEquals(3, restored.settingsAt(TestSupport.pos(0)).rangeX());
        assertFalse(restored.settingsAt(TestSupport.pos(0)).enabled());
        assertTrue(restored.networks().isEmpty());
        assertNotNull(originalNetwork);
    }

    private NodeSettings nodeSettingsWithRateAndRange() {
        return NodeSettings.DEFAULT.withRate(11).withRange(3, 4, 5).withEnabled(false);
    }

    @Test
    void edgeAttributesSurvive() {
        add(0, TestSupport.SOURCE_ID, 100L, 0L);
        add(1, TestSupport.SINK_ID, 100L, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));
        topology.saveTo(store, NAME);

        Topology restored = newTopology();
        restored.loadFrom(store, NAME);
        List<com.bandybus.topolib.graph.Edge<NodePos>> edges =
                restored.linksFrom(TestSupport.pos(0));
        assertEquals(1, edges.size());
        assertEquals(com.bandybus.topolib.graph.EdgeAttrs.DEFAULT, edges.get(0).attrs);
    }

    @Test
    void dataVersionIsWritten() {
        topology.saveTo(store, NAME);
        DataView root = store.load(NAME);
        assertNotNull(root);
        assertEquals(Topology.DATA_VERSION, root.getInt("dataVersion", -1));
        assertTrue(root.contains("nextNetworkId"));
    }

    @Test
    void newerDataVersionIsRefused() {
        topology.saveTo(store, NAME);
        DataView root = store.load(NAME);
        root.putInt("dataVersion", Topology.DATA_VERSION + 1);
        store.data.put(NAME, root);

        assertThrows(IllegalStateException.class, () -> newTopology().loadFrom(store, NAME),
                "存档版本高于代码时必须拒载，不能硬读");
    }

    @Test
    void unknownTopLevelFieldIsPreserved() {
        add(0, TestSupport.SOURCE_ID, 100L, 0L);
        topology.saveTo(store, NAME);

        DataView root = store.load(NAME);
        root.putString("customMarker", "keep me");
        store.data.put(NAME, root);

        Topology restored = newTopology();
        restored.loadFrom(store, NAME);
        restored.saveTo(store, NAME);

        DataView after = store.load(NAME);
        assertEquals("keep me", after.getString("customMarker", ""),
                "引擎不认识的顶层字段必须原样写回");
    }

    @Test
    void unknownFieldInsideNodeEntryIsPreserved() {
        add(0, TestSupport.SOURCE_ID, 100L, 0L);
        topology.saveTo(store, NAME);

        DataView root = store.load(NAME);
        DataView nodeEntry = root.children("nodes").get(0);
        nodeEntry.putString("futureField", "future value");
        store.data.put(NAME, root);

        Topology restored = newTopology();
        restored.loadFrom(store, NAME);
        restored.saveTo(store, NAME);

        DataView after = store.load(NAME);
        DataView restoredEntry = after.children("nodes").get(0);
        assertEquals("future value", restoredEntry.getString("futureField", ""));
    }

    @Test
    void unregisteredNodeTypeIsSkippedButNotDeleted() {
        add(0, TestSupport.SOURCE_ID, 100L, 0L);
        topology.saveTo(store, NAME);

        // 手工塞进一个"当前注册表里没有"的节点
        DataView root = store.load(NAME);
        DataView ghost = root.appendChild("nodes");
        ghost.putString("type", "test:ghost");
        ghost.putString("dim", TestSupport.OVERWORLD.toString());
        ghost.putInt("x", 999);
        ghost.putInt("y", 0);
        ghost.putInt("z", 0);
        ghost.putLong("network", -1L);
        store.data.put(NAME, root);

        Topology restored = newTopology();
        assertTrue(restored.loadFrom(store, NAME));
        assertEquals(1, restored.nodeCount(), "未知类型不应进入图");

        restored.saveTo(store, NAME);
        DataView after = store.load(NAME);
        assertEquals(2, after.childCount("nodes"), "未知类型的条目必须被原样保留");
    }

    @Test
    void loadingReplacesPreviousState() {
        add(0, TestSupport.SOURCE_ID, 100L, 0L);
        topology.saveTo(store, NAME);

        Topology other = newTopology();
        NodePos extra = TestSupport.pos(7);
        world.put(extra, new TestSupport.TestStorage(TestSupport.MANA, 100L));
        other.register(extra, types.require(TestSupport.SINK_ID), null);
        assertEquals(1, other.nodeCount());

        other.loadFrom(store, NAME);
        assertEquals(1, other.nodeCount());
        assertTrue(other.isRegistered(TestSupport.pos(0)));
        assertFalse(other.isRegistered(extra), "读档应当完全替代旧状态");
    }

    @Test
    void bufferAndNameSurviveViaNetworkEntry() {
        add(0, TestSupport.SOURCE_ID, 100L, 0L);
        add(1, TestSupport.SINK_ID, 100L, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));
        topology.saveTo(store, NAME);

        DataView root = store.load(NAME);
        DataView networkEntry = root.children("networks").get(0);
        networkEntry.putString("name", "我的网络");
        networkEntry.putLong("buffer", 42L);
        networkEntry.putLong("capacity", 100L);
        store.data.put(NAME, root);

        Topology restored = newTopology();
        restored.loadFrom(store, NAME);
        Network network = restored.networks().iterator().next();
        assertEquals("我的网络", network.displayName());
        assertEquals(42L, network.buffer());
        assertEquals(100L, network.capacity());
    }

    @Test
    void rejectedConnectionIsNotPersisted() {
        add(0, TestSupport.SOURCE_ID, 100L, 0L);
        add(1, TestSupport.LONELY_ID, 100L, 0L);
        assertEquals(ConnectResult.INVALID_PAIR,
                topology.connect(TestSupport.pos(0), TestSupport.pos(1)));
        topology.saveTo(store, NAME);

        Topology restored = newTopology();
        restored.loadFrom(store, NAME);
        assertFalse(restored.isDirectlyLinked(TestSupport.pos(0), TestSupport.pos(1)));
    }

    @Test
    void unregisteringANodeRemovesItFromTheSave() {
        add(0, TestSupport.SOURCE_ID, 100L, 0L);
        add(1, TestSupport.SINK_ID, 100L, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));
        topology.saveTo(store, NAME);

        // 玩家拆掉方块：注销之后必须从存档消失。早先"未知条目全保留"的实现
        // 会把它原样写回，表现为拆了又复活。
        topology.unregister(TestSupport.pos(1));
        topology.saveTo(store, NAME);

        Topology restored = newTopology();
        assertTrue(restored.loadFrom(store, NAME));
        assertEquals(1, restored.nodeCount(), "被拆掉的节点不该复活");
        assertFalse(restored.isRegistered(TestSupport.pos(1)));
        assertTrue(restored.isRegistered(TestSupport.pos(0)));
    }

    @Test
    void disconnectingRemovesTheLinkFromTheSave() {
        add(0, TestSupport.SOURCE_ID, 100L, 0L);
        add(1, TestSupport.SINK_ID, 100L, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));
        topology.saveTo(store, NAME);

        assertTrue(topology.disconnect(TestSupport.pos(0), TestSupport.pos(1)));
        topology.saveTo(store, NAME);

        Topology restored = newTopology();
        assertTrue(restored.loadFrom(store, NAME));
        assertFalse(restored.isDirectlyLinked(TestSupport.pos(0), TestSupport.pos(1)),
                "断开过的连接不该被写回存档");
        assertEquals(0, restored.linksFrom(TestSupport.pos(0)).size());
    }
}
