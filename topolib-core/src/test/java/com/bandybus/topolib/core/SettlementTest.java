package com.bandybus.topolib.core;

import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.api.TypeId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    @Test
    void transfersFromSourceToSink() {
        TestSupport.TestStorage source = node(0, TestSupport.SOURCE_ID, 1000L, 100L);
        TestSupport.TestStorage sink = node(1, TestSupport.SINK_ID, 1000L, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));

        TransferReport report = topology.settle();

        assertEquals(100L, report.moved());
        assertEquals(0L, source.amountNow());
        assertEquals(100L, sink.amountNow());
    }

    @Test
    void sharesFairlyAndRespectsCapacity() {
        TestSupport.TestStorage source = node(0, TestSupport.SOURCE_ID, 1000L, 100L);
        TestSupport.TestStorage small = node(1, TestSupport.SINK_ID, 10L, 0L);
        TestSupport.TestStorage large = node(2, TestSupport.SINK_ID, 1000L, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));
        topology.connect(TestSupport.pos(0), TestSupport.pos(2));

        TransferReport report = topology.settle();

        assertEquals(100L, report.moved());
        assertEquals(10L, small.amountNow(), "容量小的先拿满");
        assertEquals(90L, large.amountNow(), "剩下的全部给大容器");
        assertEquals(0L, source.amountNow());
    }

    @Test
    void rateLimitCapsSource() {
        TestSupport.TestStorage source = node(0, TestSupport.SOURCE_ID, 1000L, 100L);
        TestSupport.TestStorage sink = node(1, TestSupport.SINK_ID, 1000L, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));
        topology.updateSettings(TestSupport.pos(0), NodeSettings.DEFAULT.withRate(5));

        assertEquals(5L, topology.settle().moved());
        assertEquals(95L, source.amountNow());
    }

    @Test
    void rateLimitCapsSink() {
        node(0, TestSupport.SOURCE_ID, 1000L, 100L);
        TestSupport.TestStorage sink = node(1, TestSupport.SINK_ID, 1000L, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));
        topology.updateSettings(TestSupport.pos(1), NodeSettings.DEFAULT.withRate(3));

        assertEquals(3L, topology.settle().moved());
        assertEquals(3L, sink.amountNow());
    }

    @Test
    void disabledNodesAreSkipped() {
        TestSupport.TestStorage source = node(0, TestSupport.SOURCE_ID, 1000L, 100L);
        node(1, TestSupport.SINK_ID, 1000L, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));
        topology.updateSettings(TestSupport.pos(0), NodeSettings.DEFAULT.withEnabled(false));

        assertEquals(0L, topology.settle().moved());
        assertEquals(100L, source.amountNow());
    }

    @Test
    void invalidStorageUnregistersNode() {
        node(0, TestSupport.SOURCE_ID, 1000L, 100L);
        TestSupport.TestStorage sink = node(1, TestSupport.SINK_ID, 1000L, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));

        sink.valid = false;
        assertEquals(0L, topology.settle().moved());

        assertFalse(topology.isRegistered(TestSupport.pos(1)), "失效容器应被注销");
        assertEquals(1, topology.nodeCount());
    }

    @Test
    void missingStorageAlsoUnregisters() {
        node(0, TestSupport.SOURCE_ID, 1000L, 100L);
        node(1, TestSupport.SINK_ID, 1000L, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));
        world.remove(TestSupport.pos(1));

        assertEquals(0L, topology.settle().moved());
        assertFalse(topology.isRegistered(TestSupport.pos(1)));
    }

    @Test
    void resourceMismatchSkipsWholeNetwork() {
        TestSupport.TestStorage source = node(0, TestSupport.SOURCE_ID, 1000L, 100L);
        TestSupport.TestStorage sink = node(1, TestSupport.SINK_ID, 1000L, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));

        // 连接之后把汇换成另一种资源：网络内出现资源不一致
        world.put(TestSupport.pos(1), new TestSupport.TestStorage(TestSupport.SOURCE, 1000L, 0L));

        assertEquals(0L, topology.settle().moved());
        assertEquals(100L, source.amountNow());
        assertEquals(0L, sink.amountNow());
    }

    @Test
    void creativeSourceIsIgnored() {
        TestSupport.TestStorage source = node(0, TestSupport.SOURCE_ID, 1000L, 500L);
        source.creative = true;
        TestSupport.TestStorage sink = node(1, TestSupport.SINK_ID, 1000L, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));

        assertEquals(0L, topology.settle().moved());
        assertEquals(0L, sink.amountNow());
    }

    @Test
    void conservationHoldsAcrossManyNodes() {
        TestSupport.TestStorage s0 = node(0, TestSupport.SOURCE_ID, 200L, 60L);
        TestSupport.TestStorage s1 = node(1, TestSupport.SOURCE_ID, 200L, 40L);
        TestSupport.TestStorage t0 = node(2, TestSupport.SINK_ID, 15L, 0L);
        TestSupport.TestStorage t1 = node(3, TestSupport.SINK_ID, 500L, 0L);
        TestSupport.TestStorage t2 = node(4, TestSupport.STORE_ID, 500L, 100L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(2));
        topology.connect(TestSupport.pos(0), TestSupport.pos(3));
        topology.connect(TestSupport.pos(1), TestSupport.pos(3));
        topology.connect(TestSupport.pos(1), TestSupport.pos(4));

        long before = s0.amountNow() + s1.amountNow() + t0.amountNow() + t1.amountNow() + t2.amountNow();
        TransferReport report = topology.settle();
        long after = s0.amountNow() + s1.amountNow() + t0.amountNow() + t1.amountNow() + t2.amountNow();

        assertEquals(before, after, "结算必须守恒：总量不能变");
        assertTrue(report.moved() > 0L, "这次结算确实搬运了资源");
        assertEquals(15L, t0.amountNow(), "容量最小的端点应被填满");
        assertEquals(0L, s0.amountNow() + s1.amountNow(), "供给应当被抽干");
    }

    @Test
    void networkWithoutSinkDoesNothing() {
        TestSupport.TestStorage source = node(0, TestSupport.SOURCE_ID, 1000L, 100L);
        node(1, TestSupport.SOURCE_ID, 1000L, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));

        assertEquals(0L, topology.settle().moved());
        assertEquals(100L, source.amountNow());
    }

    @Test
    void reportBreaksDownByNetwork() {
        node(0, TestSupport.SOURCE_ID, 1000L, 50L);
        node(1, TestSupport.SINK_ID, 1000L, 0L);
        node(2, TestSupport.SOURCE_ID, 1000L, 30L);
        node(3, TestSupport.SINK_ID, 1000L, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));
        topology.connect(TestSupport.pos(2), TestSupport.pos(3));

        TransferReport report = topology.settle();

        assertEquals(80L, report.moved());
        assertEquals(2, report.perNetwork().size());
        for (Long moved : report.perNetwork().values()) {
            assertTrue(moved.longValue() > 0L);
        }
    }

    @Test
    void emptyTopologySettlesToNothing() {
        TransferReport report = topology.settle();
        assertEquals(0L, report.moved());
        assertEquals(0, report.sourceCount());
        assertEquals(0, report.sinkCount());
    }

    @Test
    void overflowDefaultRateMeansUnlimited() {
        TestSupport.TestStorage source = node(0, TestSupport.SOURCE_ID, Long.MAX_VALUE, 1_000_000L);
        TestSupport.TestStorage sink = node(1, TestSupport.SINK_ID, Long.MAX_VALUE, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));

        assertEquals(1_000_000L, topology.settle().moved());
        assertEquals(0L, source.amountNow());
        assertEquals(1_000_000L, sink.amountNow());
    }

    @Test
    void contractViolationIsRecoveredByReturningToSource() {
        TestSupport.TestStorage source = node(0, TestSupport.SOURCE_ID, 1000L, 100L);
        node(1, TestSupport.SINK_ID, 1000L, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));

        // 模拟"模拟时说能收、真插时收不进去"的容器
        world.put(TestSupport.pos(1), new ContractViolatingSink());

        TransferReport report = topology.settle();

        assertEquals(0L, report.moved(), "实际没搬成，报告必须如实为 0");
        assertEquals(100L, source.amountNow(), "多抽出来的量必须退回源，不能凭空消失");
    }

    @Test
    void unrecoverableContractViolationThrows() {
        // 源能抽不能收：一旦汇装不进去，资源就无处可退，必须显式报错而不是悄悄吞掉
        world.put(TestSupport.pos(0), new OneWaySource(100L));
        topology.register(TestSupport.pos(0), types.require(TestSupport.SOURCE_ID), null);
        node(1, TestSupport.SINK_ID, 1000L, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));
        world.put(TestSupport.pos(1), new ContractViolatingSink());

        assertThrows(IllegalStateException.class, () -> topology.settle());
    }

    /** 模拟契约违规：说能收 1000，真插一个都不收。 */
    private static final class ContractViolatingSink implements
            com.bandybus.topolib.api.ResourceStorage {

        @Override
        public com.bandybus.topolib.api.ResourceKey key() {
            return TestSupport.MANA;
        }

        @Override
        public long amount() {
            return 0L;
        }

        @Override
        public long capacity() {
            return 1000L;
        }

        @Override
        public long space() {
            return 1000L;
        }

        @Override
        public long insert(long requested, boolean simulate) {
            return simulate ? requested : 0L;
        }

        @Override
        public long extract(long requested, boolean simulate) {
            return 0L;
        }

        @Override
        public boolean valid() {
            return true;
        }

        @Override
        public boolean creative() {
            return false;
        }

        @Override
        public com.bandybus.topolib.api.LocalizedText label() {
            return com.bandybus.topolib.api.LocalizedText.literal("违规汇");
        }
    }

    /** 只出不进的源：用来验证"退不回去"时的失败路径。 */
    private static final class OneWaySource implements com.bandybus.topolib.api.ResourceStorage {

        private long amount;

        OneWaySource(long amount) {
            this.amount = amount;
        }

        @Override
        public com.bandybus.topolib.api.ResourceKey key() {
            return TestSupport.MANA;
        }

        @Override
        public long amount() {
            return amount;
        }

        @Override
        public long capacity() {
            return amount;
        }

        @Override
        public long space() {
            return 0L;
        }

        @Override
        public long insert(long requested, boolean simulate) {
            return 0L;
        }

        @Override
        public long extract(long requested, boolean simulate) {
            long taken = Math.min(requested, amount);
            if (!simulate) {
                amount -= taken;
            }
            return taken;
        }

        @Override
        public boolean valid() {
            return true;
        }

        @Override
        public boolean creative() {
            return false;
        }

        @Override
        public com.bandybus.topolib.api.LocalizedText label() {
            return com.bandybus.topolib.api.LocalizedText.literal("单向源");
        }
    }
}
