package com.bandybus.topolib.core;

import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.api.TypeId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 结算管线的测试。
 *
 * <p>v0.2 起是两阶段模型：{@code ACCEPT} 节点把入边邻居的资源收进网络缓冲，
 * {@code OFFER} 节点把缓冲发给出边邻居。所以断言里要同时看<b>容器</b>与<b>网络缓冲</b>——
 * 只看容器会以为"没搬完就是丢资源"。</p>
 */
class SettlementTest {

    private TestSupport.TestWorld world;
    private NodeTypes types;
    private Topology topology;

    @BeforeEach
    void setUp() {
        world = new TestSupport.TestWorld();
        types = TestSupport.types();
        topology = new Topology(types, DeclarativeConnectPolicy.INSTANCE, world, TopologySettings.DEFAULT);
    }

    private TestSupport.TestStorage node(int x, TypeId type, long capacity, long initial) {
        NodePos pos = TestSupport.pos(x);
        TestSupport.TestStorage storage =
                world.put(pos, new TestSupport.TestStorage(TestSupport.MANA, capacity, initial));
        topology.register(pos, types.require(type), null);
        return storage;
    }

    private NodePos proxy(int x, TypeId type, NodeSettings settings) {
        NodePos pos = TestSupport.pos(x);
        topology.register(pos, types.require(type), null, settings);
        return pos;
    }

    private long bufferOf(int x) {
        Network network = topology.networkAt(TestSupport.pos(x));
        return network == null ? 0L : network.buffer();
    }

    @Test
    void collectorPullsIntoItsOwnBuffer() {
        TestSupport.TestStorage source = node(0, TestSupport.SOURCE_ID, 1000L, 100L);
        NodePos sink = proxy(1, TestSupport.SINK_ID, NodeSettings.DEFAULT);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));

        TransferReport report = topology.settle();

        assertEquals(0L, report.moved(), "只拉进自己的缓冲，还没有交付给任何容器");
        assertEquals(0L, source.amountNow());
        assertEquals(100L, topology.nodeBuffer(sink), "资源现在在收集端自己的缓冲里");
    }

    @Test
    void collectorBufferStopsAtItsCapacity() {
        TestSupport.TestStorage source = node(0, TestSupport.SOURCE_ID, 1000L, 100L);
        NodePos sink = proxy(1, TestSupport.SINK_ID, NodeSettings.DEFAULT.withBufferCapacity(10));
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));

        topology.settle();

        assertEquals(90L, source.amountNow(), "装不下的部分留在源容器里");
        assertEquals(10L, topology.nodeBuffer(sink), "节点缓冲被填满");
    }

    @Test
    void pusherDrainsItsOwnBufferOverSeveralTicks() {
        NodePos source = proxy(0, TestSupport.SOURCE_ID,
                NodeSettings.DEFAULT.withBufferCapacity(1000).withRate(30));
        topology.setNodeBuffer(source, 100L);
        TestSupport.TestStorage sink = node(1, TestSupport.STORE_ID, 1000L, 0L);
        topology.connect(source, TestSupport.pos(1));

        assertEquals(30L, topology.settle().moved());
        assertEquals(70L, topology.nodeBuffer(source));
        assertEquals(30L, sink.amountNow());

        assertEquals(30L, topology.settle().moved());
        assertEquals(40L, topology.nodeBuffer(source));
        assertEquals(60L, sink.amountNow());
    }

    @Test
    void collectorRateLimitsHowMuchEntersItsBuffer() {
        TestSupport.TestStorage source = node(0, TestSupport.SOURCE_ID, 1000L, 100L);
        NodePos sink = proxy(1, TestSupport.SINK_ID, NodeSettings.DEFAULT.withRate(7));
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));

        topology.settle();

        assertEquals(93L, source.amountNow());
        assertEquals(7L, topology.nodeBuffer(sink));
        assertEquals(0L, bufferOf(0), "收集阶段不使用网络缓冲");
    }

    @Test
    void strongSourceSuppliesWithoutBeingDepleted() {
        TestSupport.TestStorage strong = node(0, TestSupport.SOURCE_ID, 1000L, 0L);
        strong.creative = true;
        NodePos sink = proxy(1, TestSupport.SINK_ID,
                NodeSettings.DEFAULT.withBufferCapacity(250));
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));

        topology.settle();

        assertEquals(250L, topology.nodeBuffer(sink), "收集端缓冲里拿到 250");
        assertEquals(0L, strong.amountNow(), "无限源的内容不减少");
    }

    @Test
    void secondStrongSourceIsRejectedOnConnect() {
        topology = new Topology(types, DeclarativeConnectPolicy.INSTANCE, world,
                TopologySettings.DEFAULT.withUniqueStrongSource(true));
        TestSupport.TestStorage first = node(0, TestSupport.SOURCE_ID, 1000L, 0L);
        first.creative = true;
        TestSupport.TestStorage second = node(1, TestSupport.SOURCE_ID, 1000L, 0L);
        second.creative = true;

        assertEquals(ConnectResult.STRONG_SOURCE_LIMIT,
                topology.connect(TestSupport.pos(0), TestSupport.pos(1)),
                "同一网络只允许一个无限源");
        assertEquals(0, topology.networks().size(), "被拒绝后两者都是孤立节点，不成立网络");
    }

    @Test
    void weakSourcesAreNotLimited() {
        for (int i = 0; i < 4; i++) {
            node(i, TestSupport.SOURCE_ID, 1000L, 10L);
        }
        for (int i = 4; i < 6; i++) {
            node(i, TestSupport.SINK_ID, 1000L, 0L);
        }
        for (int i = 0; i < 4; i++) {
            assertEquals(ConnectResult.OK, topology.connect(TestSupport.pos(i), TestSupport.pos(4)));
            assertEquals(ConnectResult.OK, topology.connect(TestSupport.pos(i), TestSupport.pos(5)));
        }
        assertEquals(1, topology.networks().size(), "普通容器（弱源）数量不受限制");
    }

    @Test
    void strongFlagChangingAtRuntimeIsDiagnosedAndOnlyOneParticipates() {
        topology = new Topology(types, DeclarativeConnectPolicy.INSTANCE, world,
                TopologySettings.DEFAULT.withUniqueStrongSource(true));
        TestSupport.TestStorage first = node(0, TestSupport.SOURCE_ID, 1000L, 0L);
        TestSupport.TestStorage second = node(1, TestSupport.SOURCE_ID, 1000L, 0L);
        NodePos sink = proxy(2, TestSupport.SINK_ID,
                NodeSettings.DEFAULT.withBufferCapacity(500));
        topology.connect(TestSupport.pos(0), sink);
        topology.connect(TestSupport.pos(1), sink);

        first.creative = true;
        second.creative = true;

        List<Diagnostic> diagnostics = topology.diagnose();
        boolean reported = false;
        for (int i = 0; i < diagnostics.size(); i++) {
            if (diagnostics.get(i).kind() == Diagnostic.Kind.STRONG_SOURCE_MULTIPLE) {
                reported = true;
                assertEquals(TestSupport.pos(1), diagnostics.get(i).pos(),
                        "应当指向未被选中的那个");
            }
        }
        assertTrue(reported, "多个无限源必须被诊断出来");

        topology.settle();

        assertEquals(500L, topology.nodeBuffer(sink), "只有位置最小的无限源参与结算");
        assertTrue(first.extractCalls > 0, "位置最小的那个应当被抽过");
        assertEquals(0, second.extractCalls, "未被选中的无限源不得被抽取");
    }

    @Test
    void disabledCollectorMovesNothing() {
        TestSupport.TestStorage source = node(0, TestSupport.SOURCE_ID, 1000L, 100L);
        node(1, TestSupport.SINK_ID, 1000L, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));
        topology.updateSettings(TestSupport.pos(1), NodeSettings.DEFAULT.withEnabled(false));

        assertEquals(0L, topology.settle().moved());
        assertEquals(100L, source.amountNow());
        assertEquals(0L, bufferOf(0));
    }

    @Test
    void networkWithoutCollectorMovesNothing() {
        TestSupport.TestStorage first = node(0, TestSupport.SOURCE_ID, 1000L, 100L);
        node(1, TestSupport.SOURCE_ID, 1000L, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));

        assertEquals(0L, topology.settle().moved(), "没有 ACCEPT 就没人往缓冲里收");
        assertEquals(100L, first.amountNow());
    }

    @Test
    void conservationHoldsAcrossContainersAndNodeBuffers() {
        TestSupport.TestStorage s0 = node(0, TestSupport.SOURCE_ID, 200L, 60L);
        TestSupport.TestStorage s1 = node(1, TestSupport.SOURCE_ID, 200L, 40L);
        NodePos t0 = proxy(2, TestSupport.SINK_ID, NodeSettings.DEFAULT.withBufferCapacity(15));
        NodePos t1 = proxy(3, TestSupport.SINK_ID, NodeSettings.DEFAULT.withBufferCapacity(500));
        topology.connect(TestSupport.pos(0), t0);
        topology.connect(TestSupport.pos(0), t1);
        topology.connect(TestSupport.pos(1), t0);
        topology.connect(TestSupport.pos(1), t1);

        long before = s0.amountNow() + s1.amountNow()
                + topology.nodeBuffer(t0) + topology.nodeBuffer(t1) + bufferOf(0);
        topology.settle();
        long after = s0.amountNow() + s1.amountNow()
                + topology.nodeBuffer(t0) + topology.nodeBuffer(t1) + bufferOf(0);

        assertEquals(before, after, "容器 + 节点缓冲 + 网络缓冲的总量必须守恒");
        assertEquals(15L, topology.nodeBuffer(t0), "容量最小的收集端缓冲应被填满");
    }

    @Test
    void invalidStorageIsUnregistered() {
        NodePos source = proxy(0, TestSupport.SOURCE_ID,
                NodeSettings.DEFAULT.withBufferCapacity(1000));
        topology.setNodeBuffer(source, 100L);
        TestSupport.TestStorage sink = node(1, TestSupport.STORE_ID, 1000L, 0L);
        topology.connect(source, TestSupport.pos(1));

        sink.valid = false;
        topology.settle();

        assertFalse(topology.isRegistered(TestSupport.pos(1)), "失效容器应被注销");
        assertEquals(100L, topology.nodeBuffer(source), "推不过去时资源留在自己的缓冲里");
    }

    @Test
    void unloadedNodesAreSkippedNotUnregistered() {
        TestSupport.TestStorage source = node(0, TestSupport.SOURCE_ID, 1000L, 100L);
        node(1, TestSupport.SINK_ID, 1000L, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));

        world.unloaded.add(TestSupport.pos(1));
        topology.settle();

        assertTrue(topology.isRegistered(TestSupport.pos(1)), "未加载不能注销");
        assertEquals(100L, source.amountNow());
    }

    @Test
    void depositAndWithdrawMoveTheNetworkBuffer() {
        node(0, TestSupport.SOURCE_ID, 1000L, 0L);
        node(1, TestSupport.SINK_ID, 1000L, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));
        NodePos pos = TestSupport.pos(0);

        assertEquals(50L, topology.deposit(pos, 50L, 0L));
        assertEquals(50L, bufferOf(0));
        assertEquals(40L, topology.deposit(pos, 40L, 100L), "受调用方容量上限约束");
        assertEquals(90L, bufferOf(0));
        assertEquals(0L, topology.deposit(pos, 10L, 90L), "到上限后不再接收");

        assertEquals(30L, topology.withdraw(pos, 30L));
        assertEquals(60L, bufferOf(0));
        assertEquals(60L, topology.withdraw(pos, 1000L), "取得比缓冲多时只取到空");
        assertEquals(0L, bufferOf(0));
        assertEquals(0L, topology.withdraw(pos, 10L));
    }

    @Test
    void depositAndWithdrawRejectNonsense() {
        node(0, TestSupport.SOURCE_ID, 1000L, 0L);
        NodePos pos = TestSupport.pos(0);
        assertEquals(0L, topology.deposit(pos, 0L, 0L));
        assertEquals(0L, topology.deposit(pos, -5L, 0L));
        assertEquals(0L, topology.withdraw(pos, -5L));
        assertEquals(0L, topology.deposit(TestSupport.pos(9), 10L, 0L), "未登记的位置没有网络");
        assertEquals(0L, topology.withdraw(TestSupport.pos(9), 10L));
    }

    @Test
    void emptyTopologySettlesToNothing() {
        TransferReport report = topology.settle();
        assertEquals(0L, report.moved());
        assertEquals(0, report.sourceCount());
        assertEquals(0, report.sinkCount());
    }
}
