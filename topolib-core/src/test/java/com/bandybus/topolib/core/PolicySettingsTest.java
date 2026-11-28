package com.bandybus.topolib.core;

import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.api.TypeId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 服务端策略类参数的测试：每玩家节点上限、总开关、创造源开关、扫描偏移。
 *
 * <p>这四项原来都只有"字段存在"，没有"行为存在"。它们和节点自己的设置不同——
 * 是管理员口径，落在 {@link TopologySettings} 上，由加载器从配置填进来。</p>
 */
class PolicySettingsTest {

    private static final UUID ALICE = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID BOB = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    private TestSupport.TestWorld world;
    private NodeTypes types;

    @BeforeEach
    void setUp() {
        world = new TestSupport.TestWorld();
        types = TestSupport.types();
    }

    private Topology topologyWith(TopologySettings settings) {
        return new Topology(types, DeclarativeConnectPolicy.INSTANCE, world, settings);
    }

    private static NodePos at(int x) {
        return TestSupport.pos(x);
    }

    private TestSupport.TestStorage register(Topology topology, int x, TypeId type, UUID owner) {
        TestSupport.TestStorage storage =
                world.put(at(x), new TestSupport.TestStorage(TestSupport.MANA, 1000L));
        topology.register(at(x), types.require(type), owner);
        return storage;
    }

    @Test
    void playerNodeLimitIsEnforcedPerOwner() {
        Topology topology = topologyWith(TopologySettings.DEFAULT.withMaxNodesPerPlayer(2));

        assertEquals(RegisterResult.OK,
                topology.registerNode(at(0), types.require(TestSupport.SOURCE_ID), ALICE,
                        NodeSettings.DEFAULT));
        assertEquals(RegisterResult.OK,
                topology.registerNode(at(1), types.require(TestSupport.SOURCE_ID), ALICE,
                        NodeSettings.DEFAULT));
        assertEquals(RegisterResult.PLAYER_LIMIT,
                topology.registerNode(at(2), types.require(TestSupport.SOURCE_ID), ALICE,
                        NodeSettings.DEFAULT),
                "同一个人的第三个节点要被拒绝");

        assertEquals(RegisterResult.OK,
                topology.registerNode(at(2), types.require(TestSupport.SOURCE_ID), BOB,
                        NodeSettings.DEFAULT),
                "上限是按人算的，不是按世界算的");
        assertEquals(2, topology.nodesOfOwner(ALICE));
        assertEquals(1, topology.nodesOfOwner(BOB));
        assertEquals(0, topology.nodesOfOwner(null), "无主节点不记在任何人头上");
    }

    @Test
    void nodesWithoutOwnerAreNotLimited() {
        Topology topology = topologyWith(TopologySettings.DEFAULT.withMaxNodesPerPlayer(1));
        assertEquals(RegisterResult.OK,
                topology.registerNode(at(0), types.require(TestSupport.SOURCE_ID), null,
                        NodeSettings.DEFAULT));
        assertEquals(RegisterResult.OK,
                topology.registerNode(at(1), types.require(TestSupport.SOURCE_ID), null,
                        NodeSettings.DEFAULT),
                "无主节点（命令/测试造出来的）不受玩家上限约束");
    }

    @Test
    void masterSwitchStopsConnectScanAndSettleButKeepsTheNodes() {
        Topology topology = topologyWith(TopologySettings.DEFAULT.withEnabled(false));
        register(topology, 0, TestSupport.SOURCE_ID, null);
        register(topology, 1, TestSupport.SINK_ID, null);
        assertEquals(2, topology.nodeCount(), "总开关关闭时登记照常，否则存档会变成空列表");

        assertEquals(ConnectResult.DISABLED, topology.connect(at(0), at(1)));
        assertEquals(0, topology.scan());
        TransferReport report = topology.settle();
        assertEquals(0L, report.moved());
        assertEquals(0L, report.lost());
    }

    @Test
    void creativeStorageCanBeRefusedByPolicy() {
        Topology topology = topologyWith(TopologySettings.DEFAULT.withAllowCreativeStorage(false));
        TestSupport.TestStorage strong = register(topology, 0, TestSupport.SOURCE_ID, null);
        strong.creative = true;
        register(topology, 1, TestSupport.SINK_ID, null);

        assertEquals(ConnectResult.CREATIVE_DISABLED, topology.connect(at(0), at(1)));
        assertFalse(topology.isDirectlyLinked(at(0), at(1)));
    }

    @Test
    void refusingCreativeSourcesAlsoExcludesThemFromSettlement() {
        // 先用允许创造源的配置建好连接并存档
        Topology permissive = topologyWith(TopologySettings.DEFAULT);
        TestSupport.TestStorage strong = register(permissive, 0, TestSupport.SOURCE_ID, null);
        strong.creative = true;
        TestSupport.TestStorage sink = register(permissive, 1, TestSupport.SINK_ID, null);
        assertEquals(ConnectResult.OK, permissive.connect(at(0), at(1)));
        TestSupport.MemoryStore store = new TestSupport.MemoryStore();
        permissive.saveTo(store, "topology");

        // 再用"禁止创造源"的配置读同一份档
        Topology strict = topologyWith(TopologySettings.DEFAULT.withAllowCreativeStorage(false));
        assertTrue(strict.loadFrom(store, "topology"));
        TransferReport report = strict.settle();

        assertEquals(0L, report.moved(), "被策略排除的无限源不该参与结算");
        assertEquals(0L, sink.amountNow());
    }

    @Test
    void scanOffsetShiftsTheBoxItActuallyScans() {
        Topology topology = topologyWith(TopologySettings.DEFAULT);
        register(topology, 0, TestSupport.SCANNER_ID, null);
        topology.updateSettings(at(0),
                NodeSettings.DEFAULT.withRange(2, 0, 0).withOffset(4, 0, 0));
        register(topology, 5, TestSupport.TARGET_ID, null);
        register(topology, 1, TestSupport.TARGET_ID, null);

        assertEquals(1, topology.scan());
        assertTrue(topology.isDirectlyLinked(at(0), at(5)),
                "盒子中心移到 +4，5 格处的目标应当落在范围里");
        assertFalse(topology.isDirectlyLinked(at(0), at(1)),
                "1 格处离新的中心 3 格，超出 2 的范围");
    }

    @Test
    void playerLimitRejectionDoesNotRegisterTheNode() {
        Topology topology = topologyWith(TopologySettings.DEFAULT.withMaxNodesPerPlayer(1));
        register(topology, 0, TestSupport.SOURCE_ID, ALICE);
        topology.registerNode(at(1), types.require(TestSupport.SOURCE_ID), ALICE, NodeSettings.DEFAULT);

        assertEquals(1, topology.nodeCount());
        assertFalse(topology.isRegistered(at(1)));
    }

    @Test
    void defaultEdgeAttributesApplyToNewEdges() {
        Topology topology = topologyWith(TopologySettings.DEFAULT.withDefaultEdgeAttrs(
                new com.bandybus.topolib.graph.EdgeAttrs(30L, 0L, 0, 1000, 0, 0, false, true)));
        world.put(at(0), new TestSupport.TestStorage(TestSupport.MANA, 1000L, 100L));
        topology.register(at(0), types.require(TestSupport.SOURCE_ID), null);
        NodePos sink = at(1);
        topology.register(sink, types.require(TestSupport.SINK_ID), null,
                com.bandybus.topolib.api.NodeSettings.DEFAULT.withBufferCapacity(1000));

        assertEquals(ConnectResult.OK, topology.connect(at(0), at(1)));
        com.bandybus.topolib.graph.EdgeAttrs created = topology.edgeAttrsBetween(at(0), at(1));
        assertEquals(30L, created.capacity, "默认边属性要带给新边");
        assertEquals(1000, created.lossBasisPoints);
        assertFalse(created.auto, "手动连接的边不能被标成自动");

        TransferReport report = topology.settle();
        assertEquals(27L, topology.nodeBuffer(sink), "30 发出、10% 损耗 → 到账 27");
        assertEquals(3L, report.lost());
        assertEquals(0L, report.moved(), "只是进了收集端自己的缓冲，还没有交付给容器");
    }

    @Test
    void renamingDoesNotChangeIdentityOrBuffer() {
        Topology topology = topologyWith(TopologySettings.DEFAULT);
        register(topology, 0, TestSupport.SOURCE_ID, null);
        register(topology, 1, TestSupport.SINK_ID, null);
        topology.connect(at(0), at(1));
        topology.deposit(at(0), 42L, 0L);

        Network before = topology.networkAt(at(0));
        assertTrue(topology.renameNetwork(before.id(), "主网"));

        Network after = topology.networkAt(at(0));
        assertEquals(before.id(), after.id(), "身份是 NetworkId，改名不该换身份");
        assertEquals("主网", after.displayName());
        assertEquals(42L, after.buffer(), "缓冲挂在网络本身上，改名不该动它");
        assertTrue(topology.isDirectlyLinked(at(0), at(1)));
        assertFalse(topology.renameNetwork(null, "x"));
    }
}
