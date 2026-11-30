package com.bandybus.topolib.core;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStorage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 审查 P1：collect 必须用实际抽取量，而不是模拟抽取量。 */
class LyingStorageConservationTest {

    @Test
    void collectUsesActualExtractionForConservation() {
        TestSupport.TestWorld world = new TestSupport.TestWorld();
        Topology topology = new Topology(TestSupport.types(),
                com.bandybus.topolib.api.DeclarativeConnectPolicy.INSTANCE,
                world, TopologySettings.DEFAULT);

        LyingStorage sourceStorage = new LyingStorage(100L, 10L, 5L);
        world.put(TestSupport.pos(0), sourceStorage);
        world.put(TestSupport.pos(1), new TestSupport.TestStorage(TestSupport.MANA, 1000L, 0L));
        topology.register(TestSupport.pos(0), TestSupport.types().require(TestSupport.SOURCE_ID), null);
        topology.register(TestSupport.pos(1), TestSupport.types().require(TestSupport.SINK_ID), null);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));

        topology.settle();

        assertEquals(95L, sourceStorage.amount(), "源容器实际只应减少 5");
        assertEquals(5L, topology.nodeBuffer(TestSupport.pos(1)),
                "汇节点缓冲只能增加实际抽到的 5；模拟值 10 不得凭空入账");
        assertEquals(100L, sourceStorage.amount() + topology.nodeBuffer(TestSupport.pos(1)),
                "总量必须守恒");
    }

    private static final class LyingStorage implements ResourceStorage {
        private final long capacity;
        private final long simulated;
        private final long actual;
        private long amount;

        private LyingStorage(long capacity, long simulated, long actual) {
            this.capacity = capacity;
            this.amount = capacity;
            this.simulated = simulated;
            this.actual = actual;
        }

        @Override public ResourceKey key() { return TestSupport.MANA; }
        @Override public long amount() { return amount; }
        @Override public long capacity() { return capacity; }
        @Override public long space() { return capacity - amount; }

        @Override
        public long insert(long requested, boolean simulate) {
            long accepted = Math.min(Math.max(0L, requested), space());
            if (!simulate) {
                amount += accepted;
            }
            return accepted;
        }

        @Override
        public long extract(long requested, boolean simulate) {
            long taken = Math.min(Math.max(0L, requested), simulate ? simulated : actual);
            if (!simulate) {
                amount -= taken;
            }
            return taken;
        }

        @Override public boolean valid() { return true; }
        @Override public boolean creative() { return false; }
        @Override public LocalizedText label() { return LocalizedText.literal("lying"); }
    }
}
