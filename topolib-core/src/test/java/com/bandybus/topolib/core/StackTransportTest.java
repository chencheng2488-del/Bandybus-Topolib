package com.bandybus.topolib.core;

import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStack;
import com.bandybus.topolib.api.StackStorage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StackTransportTest {

    private TestSupport.TestWorld world;
    private Topology topology;
    private final ResourceKey key = TestSupport.MANA;
    private final com.bandybus.topolib.api.NodeTypes types = TestSupport.types();

    @BeforeEach
    void setUp() {
        world = new TestSupport.TestWorld();
        topology = new Topology(types, DeclarativeConnectPolicy.INSTANCE,
                world, TopologySettings.DEFAULT);
    }

    @Test
    void movesMultipleKeysThroughConnectedNetwork() {
        NodePos source = TestSupport.pos(0);
        NodePos sink = TestSupport.pos(1);
        world.put(source, new TestSupport.TestStorage(key, 100L, 0L));
        world.put(sink, new TestSupport.TestStorage(key, 100L, 0L));
        topology.register(source, types.require(TestSupport.SOURCE_ID), null);
        topology.register(sink, types.require(TestSupport.SINK_ID), null);
        assertEquals(com.bandybus.topolib.api.ConnectResult.OK, topology.connect(source, sink));

        MemoryStackStorage from = new MemoryStackStorage(100L);
        from.put(new ResourceStack(key, "a", 3L));
        from.put(new ResourceStack(key, "b", 4L));
        MemoryStackStorage to = new MemoryStackStorage(100L);
        Map<NodePos, StackStorage> storages = new LinkedHashMap<NodePos, StackStorage>();
        storages.put(source, from);
        storages.put(sink, to);

        TransferReport report = StackTransport.settle(topology, storages);
        assertEquals(7L, report.moved());
        assertEquals(0L, from.total());
        assertEquals(3L, to.amount("a"));
        assertEquals(4L, to.amount("b"));
    }

    @Test
    void respectsEdgeCapacity() {
        NodePos source = TestSupport.pos(0);
        NodePos sink = TestSupport.pos(1);
        world.put(source, new TestSupport.TestStorage(key, 100L, 0L));
        world.put(sink, new TestSupport.TestStorage(key, 100L, 0L));
        topology.register(source, types.require(TestSupport.SOURCE_ID), null);
        topology.register(sink, types.require(TestSupport.SINK_ID), null);
        topology.connect(source, sink);
        topology.setEdgeAttrs(source, sink, new com.bandybus.topolib.graph.EdgeAttrs(2L, 0L, 0, 0, 0, 0, false, true));
        MemoryStackStorage from = new MemoryStackStorage(100L);
        from.put(new ResourceStack(key, "a", 5L));
        MemoryStackStorage to = new MemoryStackStorage(100L);
        Map<NodePos, StackStorage> storages = new LinkedHashMap<NodePos, StackStorage>();
        storages.put(source, from);
        storages.put(sink, to);
        TransferReport report = StackTransport.settle(topology, storages);
        assertEquals(2L, report.moved());
        assertEquals(3L, from.amount("a"));
        assertEquals(2L, to.amount("a"));
    }

    @Test
    void usesStorageRegistryOnTopology() {
        NodePos source = TestSupport.pos(0);
        NodePos sink = TestSupport.pos(1);
        world.put(source, new TestSupport.TestStorage(key, 100L, 0L));
        world.put(sink, new TestSupport.TestStorage(key, 100L, 0L));
        topology.register(source, types.require(TestSupport.SOURCE_ID), null);
        topology.register(sink, types.require(TestSupport.SINK_ID), null);
        topology.connect(source, sink);
        MemoryStackStorage from = new MemoryStackStorage(100L);
        from.put(new ResourceStack(key, "a", 2L));
        MemoryStackStorage to = new MemoryStackStorage(100L);
        topology.setStackStorage(source, from);
        topology.setStackStorage(sink, to);
        assertEquals(2L, StackTransport.settle(topology).moved());
        assertEquals(2L, to.amount("a"));
    }

    @Test
    void reportsPathLoss() {
        NodePos source = TestSupport.pos(0);
        NodePos sink = TestSupport.pos(1);
        world.put(source, new TestSupport.TestStorage(key, 100L, 0L));
        world.put(sink, new TestSupport.TestStorage(key, 100L, 0L));
        topology.register(source, types.require(TestSupport.SOURCE_ID), null);
        topology.register(sink, types.require(TestSupport.SINK_ID), null);
        topology.connect(source, sink);
        topology.setEdgeAttrs(source, sink, new com.bandybus.topolib.graph.EdgeAttrs(0L, 0L, 0, 1000, 0, 0, false, true));
        assertEquals(1000, topology.edgeAttrsBetween(source, sink).lossBasisPoints);
        MemoryStackStorage from = new MemoryStackStorage(100L);
        from.put(new ResourceStack(key, "a", 10L));
        MemoryStackStorage to = new MemoryStackStorage(100L);
        Map<NodePos, StackStorage> storages = new LinkedHashMap<NodePos, StackStorage>();
        storages.put(source, from);
        storages.put(sink, to);
        TransferReport report = StackTransport.settle(topology, storages);
        assertEquals(9L, report.moved());
        assertEquals(1L, report.lost());
        assertEquals(0L, from.amount("a"));
        assertEquals(9L, to.amount("a"));
    }

    private final class MemoryStackStorage implements StackStorage {
        private final long capacity;
        private final Map<String, Long> amounts = new LinkedHashMap<String, Long>();
        private final Map<String, ResourceKey> keys = new LinkedHashMap<String, ResourceKey>();

        MemoryStackStorage(long capacity) {
            this.capacity = capacity;
        }

        void put(ResourceStack stack) {
            String id = stack.key() + "\u0000" + stack.variant();
            keys.put(id, stack.key());
            amounts.put(id, Long.valueOf(stack.amount()));
        }

        long amount(String variant) {
            return amounts.getOrDefault(key + "\u0000" + variant, Long.valueOf(0L)).longValue();
        }

        long total() {
            long total = 0L;
            for (Long value : amounts.values()) {
                total += value.longValue();
            }
            return total;
        }

        @Override
        public List<ResourceStack> contents() {
            List<ResourceStack> result = new ArrayList<ResourceStack>();
            for (Map.Entry<String, Long> entry : amounts.entrySet()) {
                String id = entry.getKey();
                int split = id.indexOf('\u0000');
                result.add(new ResourceStack(keys.get(id), id.substring(split + 1),
                        entry.getValue().longValue()));
            }
            return result;
        }

        @Override
        public long insert(ResourceStack stack, boolean simulate) {
            String id = stack.key() + "\u0000" + stack.variant();
            keys.put(id, stack.key());
            long current = amounts.getOrDefault(id, Long.valueOf(0L)).longValue();
            long accepted = Math.min(stack.amount(), capacity - current);
            if (!simulate) {
                amounts.put(id, Long.valueOf(current + accepted));
            }
            return accepted;
        }

        @Override
        public ResourceStack extract(ResourceKey key, String variant, long maxAmount, boolean simulate) {
            String id = key + "\u0000" + variant;
            long current = amounts.getOrDefault(id, Long.valueOf(0L)).longValue();
            long taken = Math.min(current, maxAmount);
            if (!simulate) {
                amounts.put(id, Long.valueOf(current - taken));
            }
            return new ResourceStack(key, variant, taken);
        }

        @Override
        public boolean valid() {
            return true;
        }

        @Override
        public LocalizedText label() {
            return LocalizedText.literal("test");
        }
    }
}
