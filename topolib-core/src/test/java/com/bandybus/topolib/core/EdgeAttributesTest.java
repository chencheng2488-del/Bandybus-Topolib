package com.bandybus.topolib.core;

import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.graph.EdgeAttrs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 边属性在结算里真正生效的测试。
 *
 * <p>字段写在 {@link EdgeAttrs} 里不算"支持"——支持的意思是：停用之后不动、
 * 限速之后每 tick 只走那么多、配了损耗之后对端少收且损耗被单列出来。
 * 这个文件就是把"支持"钉成可执行断言。</p>
 */
class EdgeAttributesTest {

    private TestSupport.TestWorld world;
    private NodeTypes types;
    private Topology topology;

    @BeforeEach
    void setUp() {
        world = new TestSupport.TestWorld();
        types = TestSupport.types();
        topology = new Topology(types, DeclarativeConnectPolicy.INSTANCE, world, TopologySettings.DEFAULT);
    }

    /** 只有内部缓冲的推节点：不挂容器，直接预填缓冲。 */
    private NodePos bufferNode(int x, long amount) {
        NodePos pos = TestSupport.pos(x);
        topology.register(pos, types.require(TestSupport.SOURCE_ID), null,
                NodeSettings.DEFAULT.withBufferCapacity(1000));
        topology.setNodeBuffer(pos, amount);
        return pos;
    }

    /** 纯容器端点（STORE），作为推的目标。 */
    private TestSupport.TestStorage sinkNode(int x) {
        NodePos pos = TestSupport.pos(x);
        TestSupport.TestStorage storage =
                world.put(pos, new TestSupport.TestStorage(TestSupport.MANA, 1000L, 0L));
        topology.register(pos, types.require(TestSupport.STORE_ID), null);
        return storage;
    }

    private TestSupport.TestStorage node(int x, com.bandybus.topolib.api.TypeId type, long amount) {
        NodePos pos = TestSupport.pos(x);
        TestSupport.TestStorage storage =
                world.put(pos, new TestSupport.TestStorage(TestSupport.MANA, 1000L, amount));
        topology.register(pos, types.require(type), null);
        return storage;
    }

    private static EdgeAttrs attrs(long capacity, long rateLimit, int loss, boolean enabled) {
        return new EdgeAttrs(capacity, rateLimit, 0, loss, 0, 0, false, enabled);
    }

    @Test
    void disabledEdgeMovesNothingAndIsDiagnosed() {
        TestSupport.TestStorage source = node(0, TestSupport.SOURCE_ID, 100L);
        TestSupport.TestStorage sink = node(1, TestSupport.SINK_ID, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));
        assertTrue(topology.setEdgeAttrs(TestSupport.pos(0), TestSupport.pos(1),
                attrs(0L, 0L, 0, false)));

        TransferReport report = topology.settle();

        assertEquals(0L, report.moved());
        assertEquals(100L, source.amountNow(), "停用的边不该让源掉资源");
        assertEquals(0L, sink.amountNow());
        boolean blocked = false;
        for (Diagnostic diagnostic : topology.diagnose()) {
            if (diagnostic.kind() == Diagnostic.Kind.BLOCKED_EDGE) {
                blocked = true;
            }
        }
        assertTrue(blocked, "被停用的边要能被诊断出来，否则「不传」没有解释");
    }

    @Test
    void perTickCapacityCapsEachSettlement() {
        NodePos source = bufferNode(0, 100L);
        TestSupport.TestStorage sink = sinkNode(1);
        topology.connect(source, TestSupport.pos(1));
        topology.setEdgeAttrs(source, TestSupport.pos(1), attrs(30L, 0L, 0, true));

        assertEquals(30L, topology.settle().moved());
        assertEquals(70L, topology.nodeBuffer(source));
        assertEquals(30L, sink.amountNow());

        assertEquals(30L, topology.settle().moved(), "限速是每 tick 的上限，不是总量上限");
        assertEquals(40L, topology.nodeBuffer(source));
        assertEquals(60L, sink.amountNow());
    }

    @Test
    void rateLimitIsConvertedFromPerSecondToPerTick() {
        NodePos source = bufferNode(0, 100L);
        TestSupport.TestStorage sink = sinkNode(1);
        topology.connect(source, TestSupport.pos(1));
        topology.setEdgeAttrs(source, TestSupport.pos(1), attrs(0L, 40L, 0, true));

        assertEquals(2L, topology.settle().moved(), "40/秒 = 每 tick 2");
        assertEquals(2L, sink.amountNow());
    }

    @Test
    void tinyRateLimitStillMovesOnePerTick() {
        NodePos source = bufferNode(0, 100L);
        sinkNode(1);
        topology.connect(source, TestSupport.pos(1));
        topology.setEdgeAttrs(source, TestSupport.pos(1), attrs(0L, 10L, 0, true));

        assertEquals(1L, topology.settle().moved(),
                "10/秒 折算成 0 会表现为「怎么都不传」，必须至少放行 1");
    }

    @Test
    void lossIsDeductedOnDeliveryAndReportedSeparately() {
        NodePos source = bufferNode(0, 100L);
        TestSupport.TestStorage sink = sinkNode(1);
        topology.connect(source, TestSupport.pos(1));
        topology.setEdgeAttrs(source, TestSupport.pos(1), attrs(0L, 0L, 1000, true));

        TransferReport report = topology.settle();

        assertEquals(90L, report.moved(), "10% 损耗之后对端只收到 90");
        assertEquals(10L, report.lost(), "损耗必须单列，否则守恒断言会误报");
        assertEquals(90L, sink.amountNow());
        assertEquals(0L, topology.nodeBuffer(source), "缓冲已被推空");
    }

    @Test
    void fullLossDeliversNothingButStillAccounts() {
        NodePos source = bufferNode(0, 100L);
        sinkNode(1);
        topology.connect(source, TestSupport.pos(1));
        topology.setEdgeAttrs(source, TestSupport.pos(1), attrs(0L, 0L, 10000, true));

        TransferReport report = topology.settle();

        assertEquals(0L, report.moved());
        assertEquals(100L, report.lost(), "100% 损耗：资源真的消失了，但要在报告里说清");
        assertEquals(0L, topology.nodeBuffer(source), "缓冲已经被清空");
    }

    @Test
    void edgeAttributesSurviveSaveAndReload() {
        NodePos source = bufferNode(0, 100L);
        TestSupport.TestStorage sink = sinkNode(1);
        topology.connect(source, TestSupport.pos(1));
        topology.setEdgeAttrs(source, TestSupport.pos(1), attrs(30L, 0L, 500, true));

        TestSupport.MemoryStore store = new TestSupport.MemoryStore();
        topology.saveTo(store, "topology");
        Topology reloaded =
                new Topology(types, DeclarativeConnectPolicy.INSTANCE, world, TopologySettings.DEFAULT);
        assertTrue(reloaded.loadFrom(store, "topology"));

        EdgeAttrs restored = reloaded.edgeAttrsBetween(source, TestSupport.pos(1));
        assertNotNull(restored);
        assertEquals(30L, restored.capacity);
        assertEquals(500, restored.lossBasisPoints);
        assertEquals(29L, reloaded.settle().moved(), "30 的容量 + 5% 损耗 → 实收 29");
        assertEquals(29L, sink.amountNow());
    }

    @Test
    void setEdgeAttrsRejectsMissingOrInvalidEdges() {
        node(0, TestSupport.SOURCE_ID, 100L);
        node(1, TestSupport.SINK_ID, 0L);

        assertFalse(topology.setEdgeAttrs(TestSupport.pos(0), TestSupport.pos(1), attrs(1L, 0L, 0, true)),
                "还没连边时改不了属性");
        assertNull(topology.edgeAttrsBetween(TestSupport.pos(0), TestSupport.pos(1)));
        assertFalse(topology.setEdgeAttrs(TestSupport.pos(0), TestSupport.pos(0), attrs(1L, 0L, 0, true)),
                "自连不是合法的边");
    }
}
