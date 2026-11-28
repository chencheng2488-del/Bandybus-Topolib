package com.bandybus.topolib.core;

import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.LinkRule;
import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRules;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.TypeId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Ars 风格的整链验收（纯核心层）。
 *
 * <p>罐子 --边--> 信标[缓冲] --TX--> 网络通道 --RX--> 锚点[缓冲] --边--> 罐子；
 * 泉作为创造源连到信标。这个场景就是实机要验的那条链，先在引擎层钉死：
 * 关掉信标就断流、没有锚点就没人交付、创造源不会绕过收集端。</p>
 */
class ArsFlowTest {

    private static final TypeId JAR = TypeId.of("ars_flow", "jar");
    private static final TypeId BEACON = TypeId.of("ars_flow", "beacon");
    private static final TypeId ANCHOR = TypeId.of("ars_flow", "anchor");
    private static final TypeId WELL = TypeId.of("ars_flow", "well");
    private static final ResourceKey MANA = ResourceKey.of("ars_flow", "mana");

    private TestSupport.TestWorld world;
    private NodeTypes types;
    private Topology topology;

    @BeforeEach
    void setUp() {
        world = new TestSupport.TestWorld();
        types = new NodeTypes();
        types.register(NodeType.builder(JAR, LocalizedText.literal("罐子"))
                .rule(NodeRules.STORAGE)
                .resource(MANA)
                .linkRule(LinkRule.outbound(BEACON))
                .linkRule(LinkRule.inbound(ANCHOR))
                .build());
        types.register(NodeType.builder(BEACON, LocalizedText.literal("信标"))
                .rule(NodeRules.SINK_PULL, NodeRules.WIRELESS_TX)
                .resource(MANA)
                .linkRule(LinkRule.inbound(JAR))
                .linkRule(LinkRule.outbound(ANCHOR))
                .linkRule(LinkRule.inbound(WELL))
                .linkRule(LinkRule.both(BEACON))
                .build());
        types.register(NodeType.builder(ANCHOR, LocalizedText.literal("锚点"))
                .rule(NodeRules.WIRELESS_RX, NodeRules.SOURCE_PUSH)
                .notCore()
                .resource(MANA)
                .linkRule(LinkRule.inbound(BEACON))
                .linkRule(LinkRule.outbound(JAR))
                .build());
        types.register(NodeType.builder(WELL, LocalizedText.literal("泉"))
                .rule(NodeRules.CREATIVE)
                .resource(MANA)
                .linkRule(LinkRule.outbound(BEACON))
                .build());
        topology = new Topology(types, DeclarativeConnectPolicy.INSTANCE, world,
                TopologySettings.DEFAULT);
    }

    private TestSupport.TestStorage jar(int x, long amount) {
        NodePos pos = TestSupport.pos(x);
        TestSupport.TestStorage storage =
                world.put(pos, new TestSupport.TestStorage(MANA, 1000L, amount));
        topology.register(pos, types.require(JAR), null);
        return storage;
    }

    private NodePos endpoint(int x, TypeId type, NodeSettings settings) {
        NodePos pos = TestSupport.pos(x);
        topology.register(pos, types.require(type), null, settings);
        return pos;
    }

    private void wireFullChain(TestSupport.TestStorage sourceJar, NodePos beacon,
                               NodePos anchor, TestSupport.TestStorage sinkJar,
                               NodePos well) {
        assertEquals(ConnectResult.OK, topology.connect(TestSupport.pos(0), beacon));
        assertEquals(ConnectResult.OK, topology.connect(beacon, anchor));
        assertEquals(ConnectResult.OK, topology.connect(anchor, TestSupport.pos(2)));
        assertEquals(ConnectResult.OK, topology.connect(well, beacon));
    }

    @Test
    void wellAndJarFlowThroughBeaconAndAnchorIntoTheSinkJar() {
        TestSupport.TestStorage source = jar(0, 100L);
        NodePos beacon = endpoint(1, BEACON,
                NodeSettings.DEFAULT.withRate(1_000).withBufferCapacity(10_000));
        NodePos anchor = endpoint(3, ANCHOR,
                NodeSettings.DEFAULT.withRate(1_000).withBufferCapacity(10_000));
        TestSupport.TestStorage sink = jar(2, 0L);
        NodePos well = endpoint(4, WELL, NodeSettings.DEFAULT.withRate(100));
        wireFullChain(source, beacon, anchor, sink, well);

        TransferReport report = topology.settle();

        assertEquals(0L, source.amountNow(), "源罐被抽空");
        assertEquals(100L, report.created(), "泉按自己的速率产出一份");
        assertEquals(200L, sink.amountNow(), "罐子 100 + 泉 100 全部交付");
        assertEquals(200L, report.moved());
        assertEquals(0L, topology.nodeBuffer(beacon), "信标缓冲已通过 TX 清空");
        assertEquals(0L, topology.nodeBuffer(anchor), "锚点缓冲已推给罐子");
        assertEquals(0L, topology.networkAt(beacon).buffer(), "网络通道被 RX 取空");
    }

    @Test
    void closingTheBeaconStopsTheWholeChain() {
        TestSupport.TestStorage source = jar(0, 100L);
        NodePos beacon = endpoint(1, BEACON,
                NodeSettings.DEFAULT.withRate(1_000).withBufferCapacity(10_000));
        NodePos anchor = endpoint(3, ANCHOR,
                NodeSettings.DEFAULT.withRate(1_000).withBufferCapacity(10_000));
        TestSupport.TestStorage sink = jar(2, 0L);
        NodePos well = endpoint(4, WELL, NodeSettings.DEFAULT.withRate(100));
        wireFullChain(source, beacon, anchor, sink, well);

        topology.updateSettings(beacon, topology.settingsAt(beacon).withEnabled(false));
        TransferReport report = topology.settle();

        assertEquals(0L, report.moved());
        assertEquals(0L, report.created(), "收集端关掉后泉不产出");
        assertEquals(100L, source.amountNow(), "源罐不动");
        assertEquals(0L, sink.amountNow(), "汇罐不动");
        assertNull(topology.networkAt(beacon), "关闭的节点被摘出连通性，不再有网络");
    }

    @Test
    void withoutAnchorNothingIsDelivered() {
        TestSupport.TestStorage source = jar(0, 100L);
        NodePos beacon = endpoint(1, BEACON,
                NodeSettings.DEFAULT.withRate(1_000).withBufferCapacity(10_000));
        TestSupport.TestStorage sink = jar(2, 0L);
        NodePos well = endpoint(4, WELL, NodeSettings.DEFAULT.withRate(100));
        assertEquals(ConnectResult.OK, topology.connect(TestSupport.pos(0), beacon));
        assertEquals(ConnectResult.OK, topology.connect(well, beacon));

        TransferReport report = topology.settle();

        assertEquals(0L, report.moved(), "没有分发端就没有交付");
        assertEquals(0L, sink.amountNow());
        assertEquals(0L, source.amountNow(), "信标仍然可以把源收进自己的缓冲");
        assertEquals(200L, topology.networkAt(beacon).buffer(), "资源停在网络通道里");
    }

    @Test
    void disablingTheAnchorStopsDeliveryButKeepsTheChannel() {
        TestSupport.TestStorage source = jar(0, 100L);
        NodePos beacon = endpoint(1, BEACON,
                NodeSettings.DEFAULT.withRate(1_000).withBufferCapacity(10_000));
        NodePos anchor = endpoint(3, ANCHOR,
                NodeSettings.DEFAULT.withRate(1_000).withBufferCapacity(10_000));
        TestSupport.TestStorage sink = jar(2, 0L);
        NodePos well = endpoint(4, WELL, NodeSettings.DEFAULT.withRate(100));
        wireFullChain(source, beacon, anchor, sink, well);

        topology.updateSettings(anchor, topology.settingsAt(anchor).withEnabled(false));
        TransferReport report = topology.settle();

        assertEquals(0L, report.moved(), "分发端关掉后没有人交付");
        assertEquals(0L, sink.amountNow());
        assertEquals(200L, topology.networkAt(beacon).buffer(), "资源停在网络通道里");
        assertEquals(0L, topology.nodeBuffer(anchor), "关掉的锚点不取缓冲");
    }

    @Test
    void beaconBufferCapacityLimitsOneTick() {
        TestSupport.TestStorage source = jar(0, 100L);
        NodePos beacon = endpoint(1, BEACON,
                NodeSettings.DEFAULT.withRate(1_000).withBufferCapacity(50));
        NodePos anchor = endpoint(3, ANCHOR,
                NodeSettings.DEFAULT.withRate(1_000).withBufferCapacity(10_000));
        TestSupport.TestStorage sink = jar(2, 0L);
        NodePos well = endpoint(4, WELL, NodeSettings.DEFAULT.withRate(100));
        wireFullChain(source, beacon, anchor, sink, well);

        TransferReport report = topology.settle();

        assertEquals(50L, report.moved(), "信标缓冲只有 50：一 tick 最多过 50");
        assertEquals(50L, source.amountNow(), "源罐还剩 50 没被抽");
        assertEquals(50L, sink.amountNow());
        assertEquals(0L, report.created(), "缓冲先被罐子占满，泉这一 tick 没有空间产出");
    }
    @Test
    void chainRunsTenTicksWithoutDuplication() {
        TestSupport.TestStorage source = jar(0, 100L);
        NodePos beacon = endpoint(1, BEACON,
                NodeSettings.DEFAULT.withRate(1_000).withBufferCapacity(10_000));
        NodePos anchor = endpoint(3, ANCHOR,
                NodeSettings.DEFAULT.withRate(1_000).withBufferCapacity(10_000));
        TestSupport.TestStorage sink = jar(2, 0L);
        NodePos well = endpoint(4, WELL, NodeSettings.DEFAULT.withRate(10));
        wireFullChain(source, beacon, anchor, sink, well);

        long moved = 0L;
        long created = 0L;
        for (int tick = 0; tick < 10; tick++) {
            TransferReport report = topology.settle();
            moved += report.moved();
            created += report.created();
        }

        assertEquals(0L, source.amountNow());
        assertEquals(200L, sink.amountNow(), "罐子 100 + 泉 10/tick × 10");
        assertEquals(100L, created, "泉只产出了 100，没有因为多 tick 翻倍");
        assertEquals(200L, moved, "累计交付 200，没有重复搬运");
        assertEquals(0L, topology.nodeBuffer(beacon));
        assertEquals(0L, topology.nodeBuffer(anchor));
        assertEquals(0L, topology.networkAt(beacon).buffer());
    }

    @Test
    void closingTheSecondBeaconBreaksTheChain() {
        NodePos well = endpoint(4, WELL, NodeSettings.DEFAULT.withRate(100));
        NodePos first = endpoint(1, BEACON,
                NodeSettings.DEFAULT.withRate(1_000).withBufferCapacity(10_000));
        NodePos second = endpoint(5, BEACON,
                NodeSettings.DEFAULT.withRate(1_000).withBufferCapacity(10_000));
        NodePos anchor = endpoint(3, ANCHOR,
                NodeSettings.DEFAULT.withRate(1_000).withBufferCapacity(10_000));
        TestSupport.TestStorage sink = jar(2, 0L);
        assertEquals(ConnectResult.OK, topology.connect(well, first));
        assertEquals(ConnectResult.OK, topology.connect(first, second));
        assertEquals(ConnectResult.OK, topology.connect(second, anchor));
        assertEquals(ConnectResult.OK, topology.connect(anchor, TestSupport.pos(2)));

        topology.settle();
        assertEquals(100L, sink.amountNow(), "两端都开时链路通");

        topology.updateSettings(second, topology.settingsAt(second).withEnabled(false));
        long before = sink.amountNow();
        topology.settle();
        assertEquals(before, sink.amountNow(), "关闭中间的信标后不应继续注入");
        assertNull(topology.networkAt(second), "关闭的节点没有网络");
    }

    @Test
    void closingTheFirstBeaconBreaksTheChain() {
        NodePos well = endpoint(4, WELL, NodeSettings.DEFAULT.withRate(100));
        NodePos first = endpoint(1, BEACON,
                NodeSettings.DEFAULT.withRate(1_000).withBufferCapacity(10_000));
        NodePos second = endpoint(5, BEACON,
                NodeSettings.DEFAULT.withRate(1_000).withBufferCapacity(10_000));
        NodePos anchor = endpoint(3, ANCHOR,
                NodeSettings.DEFAULT.withRate(1_000).withBufferCapacity(10_000));
        TestSupport.TestStorage sink = jar(2, 0L);
        assertEquals(ConnectResult.OK, topology.connect(well, first));
        assertEquals(ConnectResult.OK, topology.connect(first, second));
        assertEquals(ConnectResult.OK, topology.connect(second, anchor));
        assertEquals(ConnectResult.OK, topology.connect(anchor, TestSupport.pos(2)));

        topology.updateSettings(first, topology.settingsAt(first).withEnabled(false));
        topology.settle();
        assertEquals(0L, sink.amountNow(), "关闭第一个信标后不应注入");
        assertNull(topology.networkAt(first));
    }

    @Test
    void anchorDrainsItsBufferWhileNetworkExistsButHasNoInput() {
        TestSupport.TestStorage source = jar(0, 0L);
        NodePos beacon = endpoint(1, BEACON,
                NodeSettings.DEFAULT.withRate(1_000).withBufferCapacity(10_000));
        NodePos anchor = endpoint(3, ANCHOR,
                NodeSettings.DEFAULT.withRate(1_000).withBufferCapacity(10_000));
        TestSupport.TestStorage sink = jar(2, 0L);
        assertEquals(ConnectResult.OK, topology.connect(TestSupport.pos(0), beacon));
        assertEquals(ConnectResult.OK, topology.connect(beacon, anchor));
        assertEquals(ConnectResult.OK, topology.connect(anchor, TestSupport.pos(2)));

        topology.setNodeBuffer(anchor, 50L);
        TransferReport report = topology.settle();

        assertEquals(50L, sink.amountNow(), "没有输入时，锚点自己的缓冲仍应推给容器");
        assertEquals(0L, topology.nodeBuffer(anchor));
        assertEquals(50L, report.moved());
        assertEquals(0L, source.amountNow());
    }

    @Test
    void anchorDrainsItsBufferAfterInputIsCut() {
        TestSupport.TestStorage source = jar(0, 100L);
        NodePos beacon = endpoint(1, BEACON,
                NodeSettings.DEFAULT.withRate(1_000).withBufferCapacity(10_000));
        NodePos anchor = endpoint(3, ANCHOR,
                NodeSettings.DEFAULT.withRate(1_000).withBufferCapacity(10_000));
        TestSupport.TestStorage sink = jar(2, 0L);
        assertEquals(ConnectResult.OK, topology.connect(TestSupport.pos(0), beacon));
        assertEquals(ConnectResult.OK, topology.connect(beacon, anchor));
        assertEquals(ConnectResult.OK, topology.connect(anchor, TestSupport.pos(2)));

        topology.setNodeBuffer(anchor, 50L);
        topology.updateSettings(beacon, topology.settingsAt(beacon).withEnabled(false));
        TransferReport report = topology.settle();

        assertEquals(50L, sink.amountNow(), "输入断开后，锚点残余缓冲仍应排水");
        assertEquals(0L, topology.nodeBuffer(anchor));
        assertEquals(50L, report.moved());
        assertEquals(100L, source.amountNow(), "源罐没有被继续抽取");
        assertNull(topology.networkAt(anchor), "锚点+罐子没有本体，不成立网络");
    }
}
