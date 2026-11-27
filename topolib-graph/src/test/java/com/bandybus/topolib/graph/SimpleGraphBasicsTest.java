package com.bandybus.topolib.graph;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SimpleGraphBasicsTest {

    private static SimpleGraph<String> graphOf(String... nodes) {
        SimpleGraph<String> graph = new SimpleGraph<String>();
        for (String node : nodes) {
            graph.addNode(node);
        }
        return graph;
    }

    @Test
    void addAndRemoveNodes() {
        SimpleGraph<String> graph = graphOf();
        assertTrue(graph.addNode("a"));
        assertFalse(graph.addNode("a"), "重复添加同一节点应返回 false");
        assertEquals(1, graph.nodeCount());
        assertTrue(graph.containsNode("a"));
        assertTrue(graph.removeNode("a"));
        assertFalse(graph.removeNode("a"));
        assertEquals(0, graph.nodeCount());
    }

    @Test
    void rejectsNullNode() {
        SimpleGraph<String> graph = graphOf();
        assertThrows(NullPointerException.class, () -> graph.addNode(null));
        assertFalse(graph.containsNode(null));
        assertFalse(graph.removeNode(null));
    }

    @Test
    void missingNodeThrows() {
        SimpleGraph<String> graph = graphOf("a");
        assertThrows(NoSuchElementException.class, () -> graph.successors("zzz"));
        assertThrows(NoSuchElementException.class, () -> graph.predecessors("zzz"));
        assertThrows(NoSuchElementException.class, () -> graph.neighbors("zzz"));
        assertThrows(NoSuchElementException.class, () -> graph.outDegree("zzz"));
        assertThrows(NoSuchElementException.class, () -> graph.inDegree("zzz"));
        assertThrows(NoSuchElementException.class, () -> graph.componentId("zzz"));
        assertThrows(NoSuchElementException.class, () -> graph.outEdges("zzz"));
        assertThrows(NoSuchElementException.class, () -> graph.inEdges("zzz"));
        assertThrows(NoSuchElementException.class,
                () -> graph.addEdge("a", "zzz", EdgeAttrs.DEFAULT));
        assertThrows(NoSuchElementException.class,
                () -> graph.addEdge("zzz", "a", EdgeAttrs.DEFAULT));
    }

    @Test
    void addEdgeRequiresExistingNodesAndAttrs() {
        SimpleGraph<String> graph = graphOf("a", "b");
        assertThrows(NullPointerException.class, () -> graph.addEdge(null, "b", EdgeAttrs.DEFAULT));
        assertThrows(NullPointerException.class, () -> graph.addEdge("a", null, EdgeAttrs.DEFAULT));
        assertThrows(NullPointerException.class, () -> graph.addEdge("a", "b", null));
    }

    @Test
    void directedEdgesAreAsymmetric() {
        SimpleGraph<String> graph = graphOf("a", "b");
        graph.addEdge("a", "b", EdgeAttrs.DEFAULT);

        assertEquals(Arrays.asList("b"), graph.successors("a"));
        assertEquals(Arrays.asList(), graph.successors("b"));
        assertEquals(Arrays.asList(), graph.predecessors("a"));
        assertEquals(Arrays.asList("a"), graph.predecessors("b"));
        assertEquals(Arrays.asList("b"), graph.neighbors("a"));
        assertEquals(Arrays.asList("a"), graph.neighbors("b"));
        assertEquals(1, graph.outDegree("a"));
        assertEquals(0, graph.inDegree("a"));
        assertEquals(0, graph.outDegree("b"));
        assertEquals(1, graph.inDegree("b"));
    }

    @Test
    void selfLoopIsCountedOnBothSides() {
        SimpleGraph<String> graph = graphOf("a");
        graph.addEdge("a", "a", EdgeAttrs.DEFAULT);

        assertEquals(1, graph.outDegree("a"));
        assertEquals(1, graph.inDegree("a"));
        assertEquals(Arrays.asList("a"), graph.successors("a"));
        assertEquals(Arrays.asList("a"), graph.predecessors("a"));
        assertEquals(Arrays.asList("a"), graph.neighbors("a"), "自环不应在邻居列表里重复");
        assertEquals(1, graph.edgeCount());
    }

    @Test
    void removingNodeWithSelfLoopRemovesTheEdgeOnce() {
        SimpleGraph<String> graph = graphOf("a", "b");
        graph.addEdge("a", "a", EdgeAttrs.DEFAULT);
        graph.addEdge("a", "b", EdgeAttrs.DEFAULT);
        assertEquals(2, graph.edgeCount());

        assertTrue(graph.removeNode("a"));
        assertEquals(0, graph.edgeCount(), "自环在出/入两张表里各出现一次，只能算一条边");
        assertEquals(1, graph.nodeCount());
        assertEquals(0, graph.inDegree("b"));
    }

    @Test
    void parallelEdgesAreDistinct() {
        SimpleGraph<String> graph = graphOf("a", "b");
        Edge<String> first = graph.addEdge("a", "b", EdgeAttrs.DEFAULT);
        Edge<String> second = graph.addEdge("a", "b", EdgeAttrs.DEFAULT);

        assertNotEquals(first.id, second.id);
        assertEquals(2, graph.edgeCount());
        assertEquals(2, graph.edgesBetween("a", "b").size());
        assertEquals(2, graph.outDegree("a"));

        assertTrue(graph.removeEdge(first));
        assertEquals(1, graph.edgeCount());
        assertEquals(1, graph.edgesBetween("a", "b").size());
        assertFalse(graph.containsEdge(first));
        assertTrue(graph.containsEdge(second));
    }

    @Test
    void staleHandleCannotRemoveAnotherEdge() {
        SimpleGraph<String> graph = graphOf("a", "b");
        Edge<String> old = graph.addEdge("a", "b", EdgeAttrs.DEFAULT);
        assertTrue(graph.removeEdge(old));

        Edge<String> fresh = graph.addEdge("a", "b", EdgeAttrs.DEFAULT);
        assertFalse(graph.removeEdge(old), "过期句柄不能删除新边");
        assertTrue(graph.containsEdge(fresh));
        assertEquals(1, graph.edgeCount());
    }

    @Test
    void handleWithWrongEndpointsIsRejected() {
        SimpleGraph<String> graph = graphOf("a", "b", "c");
        Edge<String> edge = graph.addEdge("a", "b", EdgeAttrs.DEFAULT);
        Edge<String> forged = new Edge<String>(edge.id, "a", "c", EdgeAttrs.DEFAULT);
        assertFalse(graph.removeEdge(forged));
        assertFalse(graph.containsEdge(forged));
        assertTrue(graph.containsEdge(edge));
    }

    @Test
    void removeEdgeRejectsForeignHandles() {
        SimpleGraph<String> graph = graphOf("a", "b");
        assertFalse(graph.removeEdge(null));
        assertFalse(graph.removeEdge(new Edge<String>(999, "a", "b", EdgeAttrs.DEFAULT)));
        assertFalse(graph.removeEdge(new Edge<String>(-1, "a", "b", EdgeAttrs.DEFAULT)));
    }

    @Test
    void nodeSlotsAreReused() {
        SimpleGraph<String> graph = graphOf("a", "b");
        graph.addEdge("a", "b", EdgeAttrs.DEFAULT);
        graph.removeNode("a");
        assertTrue(graph.addNode("c"));

        assertEquals(2, graph.nodeCount());
        assertEquals(0, graph.edgeCount(), "复用的 slot 不能残留旧边");
        assertEquals(0, graph.outDegree("c"));
        assertEquals(0, graph.inDegree("b"));
    }

    @Test
    void edgesAreRemovedWithTheirNodes() {
        SimpleGraph<String> graph = graphOf("a", "b", "c");
        graph.addEdge("a", "b", EdgeAttrs.DEFAULT);
        graph.addEdge("b", "c", EdgeAttrs.DEFAULT);
        graph.removeNode("b");
        assertEquals(0, graph.edgeCount());
        assertEquals(2, graph.nodeCount());
        assertFalse(graph.nodes().contains("b"));
    }

    @Test
    void clearRemovesEverything() {
        SimpleGraph<String> graph = graphOf("a", "b");
        graph.addEdge("a", "b", EdgeAttrs.DEFAULT);
        graph.clear();

        assertEquals(0, graph.nodeCount());
        assertEquals(0, graph.edgeCount());
        assertTrue(graph.nodes().isEmpty());
        // 清空后仍可正常使用
        graph.addNode("x");
        assertEquals(1, graph.nodeCount());
        assertEquals(1, graph.snapshot().componentCount());
    }

    @Test
    void snapshotIsImmutableAndConsistent() {
        SimpleGraph<String> graph = graphOf("a", "b");
        graph.addEdge("a", "b", EdgeAttrs.DEFAULT);
        GraphSnapshot<String> snapshot = graph.snapshot();

        graph.addNode("c");
        assertEquals(2, snapshot.nodeCount(), "快照不受后续变更影响");
        assertEquals(1, snapshot.edgeCount());
        assertEquals(3, graph.nodeCount());

        assertThrows(UnsupportedOperationException.class, () -> snapshot.nodes().add("x"));
        assertThrows(UnsupportedOperationException.class, () -> snapshot.edges().clear());
    }

    @Test
    void componentsReflectConnectivity() {
        SimpleGraph<String> graph = graphOf("a", "b", "c", "d");
        graph.addEdge("a", "b", EdgeAttrs.DEFAULT);
        graph.addEdge("b", "c", EdgeAttrs.DEFAULT);

        assertEquals(graph.componentId("a"), graph.componentId("c"));
        assertNotEquals(graph.componentId("a"), graph.componentId("d"));
        assertEquals(2, graph.snapshot().componentCount());
    }

    @Test
    void isolatedNodeIsItsOwnComponent() {
        SimpleGraph<String> graph = graphOf("a");
        assertEquals(1, graph.snapshot().componentCount());
        graph.addNode("b");
        assertEquals(2, graph.snapshot().componentCount());
        assertEquals(2, graph.snapshot().components().size());
    }

    @Test
    void listenerRegistrationIgnoresDuplicates() {
        SimpleGraph<String> graph = graphOf();
        MutationListener<String> listener = new MutationListener<String>() {
        };
        graph.addListener(listener);
        graph.addListener(listener);
        assertTrue(graph.removeListener(listener));
        assertFalse(graph.removeListener(listener));
        assertThrows(NullPointerException.class, () -> graph.addListener(null));
    }

    @Test
    void nodesReturnsInsertionOrder() {
        SimpleGraph<String> graph = graphOf("z", "a", "m");
        assertEquals(Arrays.asList("z", "a", "m"), Arrays.asList(graph.nodes().toArray()));
    }

    @Test
    void edgeOrderIsStableAcrossReads() {
        SimpleGraph<String> graph = graphOf("a", "b", "c");
        graph.addEdge("a", "b", EdgeAttrs.DEFAULT);
        graph.addEdge("a", "c", EdgeAttrs.DEFAULT);

        List<Edge<String>> first = graph.outEdges("a");
        List<Edge<String>> second = graph.outEdges("a");
        assertEquals(first, second);
        assertEquals("b", first.get(0).to);
        assertEquals("c", first.get(1).to);
    }

    @Test
    void edgeAttributesArePreserved() {
        SimpleGraph<String> graph = graphOf("a", "b");
        EdgeAttrs attrs = new EdgeAttrs(100L, 20L, 3, 500, 7, 2, true, false);
        Edge<String> edge = graph.addEdge("a", "b", attrs);
        assertSame(attrs, edge.attrs);
        assertEquals(attrs, graph.outEdges("a").get(0).attrs);
    }
}
