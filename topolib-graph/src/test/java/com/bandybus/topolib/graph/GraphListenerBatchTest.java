package com.bandybus.topolib.graph;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GraphListenerBatchTest {

    /** 记录事件顺序的测试监听器。 */
    private static final class Recorder implements MutationListener<String> {

        final List<String> events = new ArrayList<String>();
        int componentsChangedCount;
        long lastVersion = -1L;

        @Override
        public void onNodeAdded(String node) {
            events.add("+" + node);
        }

        @Override
        public void onNodeRemoved(String node) {
            events.add("-" + node);
        }

        @Override
        public void onEdgeAdded(Edge<String> edge) {
            events.add("+" + edge.from + ">" + edge.to);
        }

        @Override
        public void onEdgeRemoved(Edge<String> edge) {
            events.add("-" + edge.from + ">" + edge.to);
        }

        @Override
        public void onComponentsChanged(long version) {
            componentsChangedCount++;
            lastVersion = version;
        }

        @Override
        public void onCleared() {
            events.add("clear");
        }
    }

    @Test
    void eventsFireImmediatelyOutsideBatch() {
        SimpleGraph<String> graph = new SimpleGraph<String>();
        Recorder recorder = new Recorder();
        graph.addListener(recorder);

        graph.addNode("a");
        graph.addNode("b");
        graph.addEdge("a", "b", EdgeAttrs.DEFAULT);

        assertEquals(java.util.Arrays.asList("+a", "+b", "+a>b"), recorder.events);
        assertEquals(3L, graph.version(), "三次变更应产生三个版本");
        assertTrue(recorder.componentsChangedCount >= 3);
    }

    @Test
    void batchCollapsesVersionButKeepsEvents() {
        SimpleGraph<String> graph = new SimpleGraph<String>();
        Recorder recorder = new Recorder();
        graph.addListener(recorder);

        long before = graph.version();
        graph.beginBatch();
        graph.addNode("a");
        graph.addNode("b");
        graph.addEdge("a", "b", EdgeAttrs.DEFAULT);
        assertEquals(before, graph.version(), "批量区间内版本号不应变化");
        assertTrue(recorder.events.isEmpty(), "批量区间内不应派发事件");
        graph.endBatch();

        assertEquals(before + 1L, graph.version(), "一次批量只加一个版本");
        assertEquals(3, recorder.events.size(), "事件不能因为批量而丢失");
        assertEquals(java.util.Arrays.asList("+a", "+b", "+a>b"), recorder.events);
    }

    @Test
    void nestedBatchesFlushOnlyAtOutermost() {
        SimpleGraph<String> graph = new SimpleGraph<String>();
        Recorder recorder = new Recorder();
        graph.addListener(recorder);

        graph.beginBatch();
        graph.addNode("a");
        graph.beginBatch();
        graph.addNode("b");
        graph.endBatch();
        assertTrue(recorder.events.isEmpty(), "内层结束不应派发事件");
        graph.endBatch();

        assertEquals(2, recorder.events.size());
        assertEquals(1L, graph.version());
    }

    @Test
    void unbalancedEndBatchThrows() {
        SimpleGraph<String> graph = new SimpleGraph<String>();
        assertThrows(IllegalStateException.class, graph::endBatch);
    }

    @Test
    void removingEdgeReportsIt() {
        SimpleGraph<String> graph = new SimpleGraph<String>();
        Recorder recorder = new Recorder();
        graph.addListener(recorder);
        graph.addNode("a");
        graph.addNode("b");
        Edge<String> edge = graph.addEdge("a", "b", EdgeAttrs.DEFAULT);
        graph.removeEdge(edge);

        assertEquals(java.util.Arrays.asList("+a", "+b", "+a>b", "-a>b"), recorder.events);
    }

    @Test
    void removingNodeReportsItsEdgesFirst() {
        SimpleGraph<String> graph = new SimpleGraph<String>();
        graph.addNode("a");
        graph.addNode("b");
        graph.addEdge("a", "b", EdgeAttrs.DEFAULT);

        Recorder recorder = new Recorder();
        graph.addListener(recorder);
        graph.removeNode("a");

        assertEquals(java.util.Arrays.asList("-a>b", "-a"), recorder.events,
                "先删边再删节点，保证监听器看到的中间状态也是合法的");
    }

    @Test
    void clearReportsCleared() {
        SimpleGraph<String> graph = new SimpleGraph<String>();
        graph.addNode("a");
        Recorder recorder = new Recorder();
        graph.addListener(recorder);
        graph.clear();

        assertEquals(java.util.Arrays.asList("clear"), recorder.events);
    }

    @Test
    void removedListenerStopsReceiving() {
        SimpleGraph<String> graph = new SimpleGraph<String>();
        Recorder recorder = new Recorder();
        graph.addListener(recorder);
        graph.addNode("a");
        graph.removeListener(recorder);
        graph.addNode("b");

        assertEquals(java.util.Arrays.asList("+a"), recorder.events);
    }

    @Test
    void listenerExceptionPropagatesWithoutCorruptingGraph() {
        SimpleGraph<String> graph = new SimpleGraph<String>();
        graph.addListener(new MutationListener<String>() {
            @Override
            public void onNodeAdded(String node) {
                throw new IllegalStateException("监听器故意失败");
            }
        });
        assertThrows(IllegalStateException.class, () -> graph.addNode("a"));
        // 图本身仍然是一致的：节点已加入，可以继续使用
        assertTrue(graph.containsNode("a"));
        assertEquals(1, graph.nodeCount());
    }
}
