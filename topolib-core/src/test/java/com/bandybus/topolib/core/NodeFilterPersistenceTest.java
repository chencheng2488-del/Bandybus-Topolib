package com.bandybus.topolib.core;

import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.NodeFilterSpec;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.TypeId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NodeFilterPersistenceTest {

    private TestSupport.TestWorld world;
    private NodeTypes types;
    private Topology topology;

    @BeforeEach
    void setUp() {
        world = new TestSupport.TestWorld();
        types = TestSupport.types();
        topology = new Topology(types, DeclarativeConnectPolicy.INSTANCE, world, TopologySettings.DEFAULT);
    }

    private void addNode(int x, TypeId type) {
        NodePos pos = TestSupport.pos(x);
        world.put(pos, new TestSupport.TestStorage(TestSupport.MANA, 100L, 50L));
        topology.register(pos, types.require(type), null);
    }

    @Test
    void nodeFilterRejectsConnectionAndSurvivesSaveLoad() {
        addNode(0, TestSupport.SOURCE_ID);
        addNode(1, TestSupport.SINK_ID);
        NodePos source = TestSupport.pos(0);
        NodePos sink = TestSupport.pos(1);

        NodeFilterSpec spec = NodeFilterSpec.builder()
                .denyType(TestSupport.SINK_ID)
                .denyResource(ResourceKey.of("test", "other"))
                .denyOwner(UUID.fromString("00000000-0000-0000-0000-000000000001"))
                .build();
        assertTrue(topology.setNodeFilter(source, spec));
        assertEquals(ConnectResult.FILTERED, topology.connect(source, sink));

        TestSupport.MemoryStore store = new TestSupport.MemoryStore();
        topology.saveTo(store, "filter");
        Topology loaded = new Topology(types, DeclarativeConnectPolicy.INSTANCE, world,
                TopologySettings.DEFAULT);
        assertTrue(loaded.loadFrom(store, "filter"));
        assertEquals(spec, loaded.nodeFilterSpec(source));
        assertEquals(ConnectResult.FILTERED, loaded.connect(source, sink));
    }

    @Test
    void clearingFilterFallsBackToTypeDefault() {
        addNode(0, TestSupport.SOURCE_ID);
        addNode(1, TestSupport.SINK_ID);
        NodePos source = TestSupport.pos(0);
        NodePos sink = TestSupport.pos(1);

        topology.setNodeFilter(source, NodeFilterSpec.builder()
                .denyType(TestSupport.SINK_ID).build());
        assertEquals(ConnectResult.FILTERED, topology.connect(source, sink));

        topology.setNodeFilter(source, NodeFilterSpec.EMPTY);
        assertEquals(ConnectResult.OK, topology.connect(source, sink));
        assertTrue(topology.nodeFilterSpec(source).isEmpty());
    }

    @Test
    void resourceAllowListIsApplied() {
        addNode(0, TestSupport.SOURCE_ID);
        addNode(1, TestSupport.SINK_ID);
        NodePos source = TestSupport.pos(0);
        NodePos sink = TestSupport.pos(1);

        topology.setNodeFilter(source, NodeFilterSpec.builder()
                .allowResource(ResourceKey.of("test", "mana")).build());
        assertEquals(ConnectResult.OK, topology.connect(source, sink));

        topology.disconnect(source, sink);
        topology.setNodeFilter(source, NodeFilterSpec.builder()
                .allowResource(ResourceKey.of("test", "not_mana")).build());
        assertEquals(ConnectResult.FILTERED, topology.connect(source, sink));
    }

    @Test
    void emptySpecDoesNotChangeTypeDefault() {
        addNode(0, TestSupport.SOURCE_ID);
        topology.setNodeFilter(TestSupport.pos(0),
                NodeFilterSpec.builder().allowDimension(TestSupport.OVERWORLD).build());
        assertFalse(topology.nodeFilterSpec(TestSupport.pos(0)).isEmpty());
        topology.setNodeFilter(TestSupport.pos(0), NodeFilterSpec.EMPTY);
        assertTrue(topology.nodeFilterSpec(TestSupport.pos(0)).isEmpty());
    }
}
