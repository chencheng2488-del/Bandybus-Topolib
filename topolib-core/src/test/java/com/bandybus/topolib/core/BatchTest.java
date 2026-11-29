package com.bandybus.topolib.core;

import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.LinkChangedEvent;
import com.bandybus.topolib.api.NodeFilterSpec;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeTypes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BatchTest {

    private TestSupport.TestWorld world;
    private NodeTypes types;
    private Topology topology;

    @BeforeEach
    void setUp() {
        world = new TestSupport.TestWorld();
        types = TestSupport.types();
        topology = new Topology(types, DeclarativeConnectPolicy.INSTANCE, world, TopologySettings.DEFAULT);
        for (int i = 0; i < 3; i++) {
            NodePos pos = TestSupport.pos(i);
            world.put(pos, new TestSupport.TestStorage(TestSupport.MANA, 100L, 50L));
            topology.register(pos, types.require(i % 2 == 0
                    ? TestSupport.SOURCE_ID : TestSupport.SINK_ID), null);
        }
    }

    @Test
    void linkEventsAreDeferredUntilBatchEnds() {
        List<LinkChangedEvent> events = new ArrayList<LinkChangedEvent>();
        topology.events().subscribe(LinkChangedEvent.class, events::add);

        topology.beginBatch();
        assertEquals(ConnectResult.OK, topology.connect(TestSupport.pos(0), TestSupport.pos(1)));
        assertEquals(ConnectResult.OK, topology.connect(TestSupport.pos(1), TestSupport.pos(2)));
        assertTrue(events.isEmpty(), "批内不派发连接事件");
        topology.endBatch();

        assertEquals(2, events.size());
        assertTrue(events.get(0).connected());
        assertEquals(1, topology.networks().size());
    }

    @Test
    void batchKeepsFilterValidationPerConnection() {
        topology.setNodeFilter(TestSupport.pos(0), NodeFilterSpec.builder()
                .denyType(TestSupport.SINK_ID).build());
        topology.batch(() -> {
            assertEquals(ConnectResult.FILTERED,
                    topology.connect(TestSupport.pos(0), TestSupport.pos(1)));
        });
        assertTrue(topology.linksFrom(TestSupport.pos(0)).isEmpty());
    }

    @Test
    void nestedBatchReconcilesOnce() {
        topology.batch(() -> topology.batch(() -> {
            topology.connect(TestSupport.pos(0), TestSupport.pos(1));
            topology.connect(TestSupport.pos(1), TestSupport.pos(2));
        }));
        assertEquals(1, topology.networks().size());
    }
}
