package com.bandybus.topolib.core;

import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.Filters;
import com.bandybus.topolib.api.LinkRule;
import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NetworkId;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.api.TypeId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TopologyTest {

    private TestSupport.TestWorld world;
    private NodeTypes types;
    private Topology topology;

    @BeforeEach
    void setUp() {
        world = new TestSupport.TestWorld();
        types = TestSupport.types();
        topology = new Topology(types, DeclarativeConnectPolicy.INSTANCE, world, TopologySettings.DEFAULT);
    }

    private void addNode(int x, TypeId type, long capacity, long initial) {
        NodePos pos = TestSupport.pos(x);
        world.put(pos, new TestSupport.TestStorage(TestSupport.MANA, capacity, initial));
        topology.register(pos, types.require(type), null);
    }

    @Test
    void registerAndUnregister() {
        NodePos pos = TestSupport.pos(0);
        assertTrue(topology.register(pos, types.require(TestSupport.SOURCE_ID), null));
        assertFalse(topology.register(pos, types.require(TestSupport.SOURCE_ID), null),
                "同一位置不能重复登记");
        assertTrue(topology.isRegistered(pos));
        assertEquals(1, topology.nodeCount());

        assertTrue(topology.unregister(pos));
        assertFalse(topology.unregister(pos));
        assertEquals(0, topology.nodeCount());
    }

    @Test
    void registerRejectsUnknownType() {
        NodeType foreign = NodeType.builder(TypeId.of("test", "not_registered"),
                LocalizedText.literal("外来"))
                .roles(NodeRole.STORE)
                .build();
        assertThrows(IllegalStateException.class,
                () -> topology.register(TestSupport.pos(0), foreign, null));
    }

    @Test
    void connectReportsSpecificReasons() {
        addNode(0, TestSupport.SOURCE_ID, 100L, 50L);
        addNode(1, TestSupport.SINK_ID, 100L, 0L);
        addNode(2, TestSupport.LONELY_ID, 100L, 0L);

        NodePos source = TestSupport.pos(0);
        NodePos sink = TestSupport.pos(1);
        NodePos lonely = TestSupport.pos(2);

        assertEquals(ConnectResult.SAME_NODE, topology.connect(source, source));
        assertEquals(ConnectResult.INVALID_NODE, topology.connect(source, TestSupport.pos(99)));
        assertEquals(ConnectResult.INVALID_PAIR, topology.connect(source, lonely));
        assertEquals(ConnectResult.OK, topology.connect(source, sink));
        assertEquals(ConnectResult.ALREADY, topology.connect(source, sink));
    }

    @Test
    void connectIsDirectionAgnostic() {
        addNode(0, TestSupport.SOURCE_ID, 100L, 50L);
        addNode(1, TestSupport.SINK_ID, 100L, 0L);
        assertEquals(ConnectResult.OK, topology.connect(TestSupport.pos(1), TestSupport.pos(0)),
                "方向由类型决定，与点击顺序无关");
        assertTrue(topology.isDirectlyLinked(TestSupport.pos(0), TestSupport.pos(1)));
    }

    @Test
    void crossDimensionConnectionIsRejected() {
        NodePos here = TestSupport.pos(0);
        NodePos nether = new NodePos(
                com.bandybus.topolib.api.TypeId.of("minecraft", "the_nether"), 0, 0, 0);
        world.put(here, new TestSupport.TestStorage(TestSupport.MANA, 100L));
        world.put(nether, new TestSupport.TestStorage(TestSupport.MANA, 100L));
        topology.register(here, types.require(TestSupport.SOURCE_ID), null);
        topology.register(nether, types.require(TestSupport.SINK_ID), null);

        assertEquals(ConnectResult.DIMENSION_MISMATCH, topology.connect(here, nether),
                "v0.1 不支持跨维度连接");
    }

    @Test
    void filteringRejectsConnection() {
        NodeTypes filteredTypes = new NodeTypes();
        filteredTypes.register(NodeType.builder(TestSupport.SOURCE_ID, LocalizedText.literal("源"))
                .roles(NodeRole.OFFER)
                .linkRule(LinkRule.outbound(TestSupport.SINK_ID))
                .defaultFilter(Filters.builder().denyDimension(TestSupport.OVERWORLD).build())
                .build());
        filteredTypes.register(NodeType.builder(TestSupport.SINK_ID, LocalizedText.literal("汇"))
                .roles(NodeRole.ACCEPT)
                .linkRule(LinkRule.inbound(TestSupport.SOURCE_ID))
                .build());

        Topology filtered = new Topology(filteredTypes, DeclarativeConnectPolicy.INSTANCE, world,
                TopologySettings.DEFAULT);
        NodePos source = TestSupport.pos(0);
        NodePos sink = TestSupport.pos(1);
        world.put(source, new TestSupport.TestStorage(TestSupport.MANA, 100L));
        world.put(sink, new TestSupport.TestStorage(TestSupport.MANA, 100L));
        filtered.register(source, filteredTypes.require(TestSupport.SOURCE_ID), null);
        filtered.register(sink, filteredTypes.require(TestSupport.SINK_ID), null);

        assertEquals(ConnectResult.FILTERED, filtered.connect(source, sink));
    }

    @Test
    void resourceMismatchIsRejected() {
        NodePos source = TestSupport.pos(0);
        NodePos sink = TestSupport.pos(1);
        world.put(source, new TestSupport.TestStorage(TestSupport.MANA, 100L, 10L));
        world.put(sink, new TestSupport.TestStorage(TestSupport.SOURCE, 100L));
        topology.register(source, types.require(TestSupport.SOURCE_ID), null);
        topology.register(sink, types.require(TestSupport.SINK_ID), null);

        assertEquals(ConnectResult.RESOURCE_MISMATCH, topology.connect(source, sink));
    }

    @Test
    void nodeLimitIsEnforced() {
        Topology limited = new Topology(types, DeclarativeConnectPolicy.INSTANCE, world,
                TopologySettings.DEFAULT.withMaxNodesPerNetwork(1));
        for (int i = 0; i < 2; i++) {
            NodePos pos = TestSupport.pos(i);
            world.put(pos, new TestSupport.TestStorage(TestSupport.MANA, 100L));
            limited.register(pos,
                    types.require(i == 0 ? TestSupport.SOURCE_ID : TestSupport.SINK_ID), null);
        }
        assertEquals(ConnectResult.LIMIT_REACHED,
                limited.connect(TestSupport.pos(0), TestSupport.pos(1)));
    }

    @Test
    void disconnectRemovesLink() {
        addNode(0, TestSupport.SOURCE_ID, 100L, 50L);
        addNode(1, TestSupport.SINK_ID, 100L, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));
        assertTrue(topology.isDirectlyLinked(TestSupport.pos(0), TestSupport.pos(1)));

        assertTrue(topology.disconnect(TestSupport.pos(0), TestSupport.pos(1)));
        assertFalse(topology.isDirectlyLinked(TestSupport.pos(0), TestSupport.pos(1)));
        assertFalse(topology.disconnect(TestSupport.pos(0), TestSupport.pos(1)));
    }

    @Test
    void isolatedNodesHaveNoNetwork() {
        addNode(0, TestSupport.SOURCE_ID, 100L, 0L);
        addNode(1, TestSupport.SINK_ID, 100L, 0L);

        assertEquals(0, topology.networks().size(), "孤立节点不成立网络");
        assertNull(topology.networkAt(TestSupport.pos(0)));
        assertNull(topology.networkAt(TestSupport.pos(1)));
    }

    @Test
    void connectingMergesNetworks() {
        addNode(0, TestSupport.SOURCE_ID, 100L, 0L);
        addNode(1, TestSupport.SINK_ID, 100L, 0L);
        addNode(2, TestSupport.SINK_ID, 100L, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));
        topology.connect(TestSupport.pos(0), TestSupport.pos(2));

        assertEquals(1, topology.networks().size());
        NetworkId id = topology.networkAt(TestSupport.pos(0)).id();
        assertEquals(id, topology.networkAt(TestSupport.pos(1)).id());
        assertEquals(id, topology.networkAt(TestSupport.pos(2)).id());
    }

    @Test
    void disconnectingKeepsIdOnLargerSide() {
        addNode(0, TestSupport.SOURCE_ID, 100L, 0L);
        addNode(1, TestSupport.SINK_ID, 100L, 0L);
        addNode(2, TestSupport.SINK_ID, 100L, 0L);
        // 源作为枢纽：汇与汇之间按类型声明不允许直连
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));
        topology.connect(TestSupport.pos(0), TestSupport.pos(2));
        NetworkId original = topology.networkAt(TestSupport.pos(0)).id();

        topology.disconnect(TestSupport.pos(0), TestSupport.pos(1));

        assertEquals(1, topology.networks().size(), "断开出来的孤立节点不成立网络");
        NetworkId larger = topology.networkAt(TestSupport.pos(0)).id();
        assertEquals(larger, topology.networkAt(TestSupport.pos(2)).id());
        assertEquals(original, larger, "节点更多的一侧应当保留原标识");
        assertNull(topology.networkAt(TestSupport.pos(1)));
    }

    @Test
    void networkPartitionIsIndependentOfRegistrationOrder() {
        assertEquals(partitionSignature(true), partitionSignature(false),
                "同样的结构不论登记顺序如何，分量划分都必须一致（标识本身允许不同）");
    }

    /**
     * 按给定顺序登记同一张图，返回分量划分的规范签名。
     *
     * <p>这里刻意比较<b>划分</b>而不是标识数值：网络标识是本地分配的不透明值，
     * 会随登记历史不同而不同；真正需要与顺序无关的是"谁和谁在同一个网络里"。</p>
     */
    private String partitionSignature(boolean ascending) {
        TestSupport.TestWorld localWorld = new TestSupport.TestWorld();
        Topology local = new Topology(types, DeclarativeConnectPolicy.INSTANCE, localWorld,
                TopologySettings.DEFAULT);

        int[] order = ascending ? new int[]{0, 1, 2} : new int[]{2, 1, 0};
        for (int i = 0; i < order.length; i++) {
            int index = order[i];
            NodePos pos = TestSupport.pos(index);
            localWorld.put(pos, new TestSupport.TestStorage(TestSupport.MANA, 100L));
            TypeId type = index == 0 ? TestSupport.SOURCE_ID : TestSupport.SINK_ID;
            local.register(pos, types.require(type), null);
        }
        local.connect(TestSupport.pos(0), TestSupport.pos(1));
        local.connect(TestSupport.pos(0), TestSupport.pos(2));

        java.util.Map<NetworkId, java.util.TreeSet<Integer>> byNetwork =
                new java.util.LinkedHashMap<NetworkId, java.util.TreeSet<Integer>>();
        for (int i = 0; i < 3; i++) {
            NetworkId id = local.networkAt(TestSupport.pos(i)).id();
            java.util.TreeSet<Integer> members = byNetwork.get(id);
            if (members == null) {
                members = new java.util.TreeSet<Integer>();
                byNetwork.put(id, members);
            }
            members.add(Integer.valueOf(i));
        }
        java.util.TreeSet<String> canonical = new java.util.TreeSet<String>();
        for (java.util.TreeSet<Integer> members : byNetwork.values()) {
            canonical.add(members.toString());
        }
        return canonical.toString();
    }

    @Test
    void versionAdvancesOnChanges() {
        long start = topology.version();
        addNode(0, TestSupport.SOURCE_ID, 100L, 0L);
        assertTrue(topology.version() > start);
        long afterRegister = topology.version();

        addNode(1, TestSupport.SINK_ID, 100L, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));
        assertTrue(topology.version() > afterRegister);
    }

    @Test
    void settingsCanBeUpdated() {
        addNode(0, TestSupport.SOURCE_ID, 100L, 0L);
        NodePos pos = TestSupport.pos(0);
        assertNotNull(topology.settingsAt(pos));
        assertTrue(topology.updateSettings(pos, NodeSettings.DEFAULT.withRate(7)));
        assertEquals(7, topology.settingsAt(pos).rate());
        assertFalse(topology.updateSettings(TestSupport.pos(99), NodeSettings.DEFAULT));
    }

    @Test
    void queriesOnUnknownPositionsAreSafe() {
        NodePos unknown = TestSupport.pos(42);
        assertFalse(topology.isRegistered(unknown));
        assertNull(topology.typeAt(unknown));
        assertNull(topology.settingsAt(unknown));
        assertNull(topology.ownerAt(unknown));
        assertNull(topology.networkAt(unknown));
        assertFalse(topology.isDirectlyLinked(unknown, unknown));
    }

    @Test
    void ownerIsInheritedByNewNetwork() {
        UUID owner = UUID.randomUUID();
        NodePos pos = TestSupport.pos(0);
        world.put(pos, new TestSupport.TestStorage(TestSupport.MANA, 100L));
        topology.register(pos, types.require(TestSupport.SOURCE_ID), owner);
        assertNull(topology.networkAt(pos), "孤立节点没有网络");
        addNode(1, TestSupport.SINK_ID, 100L, 0L);
        topology.connect(pos, TestSupport.pos(1));
        assertEquals(owner, topology.ownerAt(pos));
        assertEquals(owner, topology.networkAt(pos).owner(),
                "网络 owner 取自本体节点");
    }

    @Test
    void nullArgumentsAreRejected() {
        assertThrows(NullPointerException.class, () -> topology.connect(null, TestSupport.pos(0)));
        assertThrows(NullPointerException.class, () -> topology.connect(TestSupport.pos(0), null));
        assertThrows(NullPointerException.class, () -> topology.disconnect(null, TestSupport.pos(0)));
        assertThrows(NullPointerException.class,
                () -> topology.register(null, types.require(TestSupport.SOURCE_ID), null));
    }
    @Test
    void disconnectingUnknownNodesIsSafe() {
        // 实测踩到过：附属拿未注册的位置来断开，图里没有该节点时抛
        // NoSuchElementException，把服务端 tick 打崩。这里锁死行为：返回 false。
        assertFalse(topology.disconnect(TestSupport.pos(0), TestSupport.pos(1)));

        addNode(0, TestSupport.SOURCE_ID, 100L, 0L);
        assertFalse(topology.disconnect(TestSupport.pos(0), TestSupport.pos(1)),
                "另一端没注册时也不能抛");
    }
}