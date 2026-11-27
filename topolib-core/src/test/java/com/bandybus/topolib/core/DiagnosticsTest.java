package com.bandybus.topolib.core;

import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeTypes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiagnosticsTest {

    private TestSupport.TestWorld world;
    private NodeTypes types;
    private Topology topology;

    @BeforeEach
    void setUp() {
        world = new TestSupport.TestWorld();
        types = TestSupport.types();
        topology = new Topology(types, DeclarativeConnectPolicy.INSTANCE, world, TopologySettings.DEFAULT);
    }

    private void add(int x, com.bandybus.topolib.api.TypeId typeId) {
        NodePos pos = TestSupport.pos(x);
        world.put(pos, new TestSupport.TestStorage(TestSupport.MANA, 100L));
        topology.register(pos, types.require(typeId), null);
    }

    private static boolean has(List<Diagnostic> diagnostics, Diagnostic.Kind kind, NodePos pos) {
        for (int i = 0; i < diagnostics.size(); i++) {
            Diagnostic diagnostic = diagnostics.get(i);
            if (diagnostic.kind() == kind && (pos == null || pos.equals(diagnostic.pos()))) {
                return true;
            }
        }
        return false;
    }

    @Test
    void lonelyNodeIsReportedAsOrphan() {
        add(0, TestSupport.SOURCE_ID);
        List<Diagnostic> diagnostics = topology.diagnose();
        assertTrue(has(diagnostics, Diagnostic.Kind.ORPHAN_NODE, TestSupport.pos(0)));
    }

    @Test
    void connectedNodesAreNotOrphans() {
        add(0, TestSupport.SOURCE_ID);
        add(1, TestSupport.SINK_ID);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));

        assertTrue(topology.diagnose().isEmpty(), "健康网络不应产生诊断");
    }

    @Test
    void missingContainerIsReported() {
        add(0, TestSupport.SOURCE_ID);
        world.remove(TestSupport.pos(0));

        List<Diagnostic> diagnostics = topology.diagnose();
        assertTrue(has(diagnostics, Diagnostic.Kind.INVALID_CONTAINER, TestSupport.pos(0)));
    }

    @Test
    void invalidContainerIsReported() {
        add(0, TestSupport.SOURCE_ID);
        world.storages.get(TestSupport.pos(0)).valid();

        TestSupport.TestStorage storage = (TestSupport.TestStorage) world.storageAt(TestSupport.pos(0));
        storage.valid = false;
        assertTrue(has(topology.diagnose(), Diagnostic.Kind.INVALID_CONTAINER, TestSupport.pos(0)));
    }

    @Test
    void resourceMismatchInsideNetworkIsReported() {
        add(0, TestSupport.SOURCE_ID);
        add(1, TestSupport.SINK_ID);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));
        world.put(TestSupport.pos(1), new TestSupport.TestStorage(TestSupport.SOURCE, 100L));

        List<Diagnostic> diagnostics = topology.diagnose();
        assertTrue(has(diagnostics, Diagnostic.Kind.RESOURCE_MISMATCH, TestSupport.pos(1)));
    }

    @Test
    void diagnosticCarriesNodeAndDetail() {
        add(0, TestSupport.SOURCE_ID);
        List<Diagnostic> diagnostics = topology.diagnose();
        assertEquals(1, diagnostics.size());
        Diagnostic diagnostic = diagnostics.get(0);
        assertNotNull(diagnostic.pos());
        assertNotNull(diagnostic.detail());
        assertTrue(diagnostic.detail().length() > 0);
        assertNotNull(diagnostic.kind());
    }

    @Test
    void emptyTopologyHasNoDiagnostics() {
        assertTrue(topology.diagnose().isEmpty());
    }
}
