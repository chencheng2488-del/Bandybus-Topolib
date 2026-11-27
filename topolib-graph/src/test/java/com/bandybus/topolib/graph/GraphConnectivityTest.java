package com.bandybus.topolib.graph;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 连通性维护的正确性测试。
 *
 * <p>核心手段是<b>对拍</b>：把增量维护的结果与"每步全量 BFS"这个显然正确的实现比对。
 * 增量算法最容易错的地方是删树边时找不到替换边、或找错了替换边，
 * 这些错误在随机序列下会立刻暴露成划分不一致。</p>
 */
class GraphConnectivityTest {

    // ------------------------------------------------------------------ 显式场景

    @Test
    void removingBridgeSplitsComponent() {
        SimpleGraph<String> graph = chain("a", "b", "c");
        assertTrue(graph.snapshot().componentCount() == 1);

        graph.removeEdge(edgeBetween(graph, "b", "c"));
        assertEquals(2, graph.snapshot().componentCount());
        assertEquals(graph.componentId("a"), graph.componentId("b"));
        assertNotEquals(graph.componentId("a"), graph.componentId("c"));
    }

    @Test
    void removingNonBridgeKeepsComponent() {
        SimpleGraph<String> graph = chain("a", "b", "c");
        graph.addEdge("a", "c", EdgeAttrs.DEFAULT);
        assertEquals(1, graph.snapshot().componentCount());

        // 删掉一条不构成割的边
        graph.removeEdge(edgeBetween(graph, "b", "c"));
        assertEquals(1, graph.snapshot().componentCount(),
                "三角形里删一条边不应该分裂");
        assertEquals(graph.componentId("a"), graph.componentId("c"));
    }

    @Test
    void replacementEdgeIsPromoted() {
        SimpleGraph<String> graph = chain("a", "b", "c");
        // 这条边在加入时两端已连通，因此是非树边
        Edge<String> extra = graph.addEdge("a", "c", EdgeAttrs.DEFAULT);
        assertTrue(graph.containsEdge(extra));

        graph.removeEdge(edgeBetween(graph, "b", "c"));
        assertEquals(1, graph.snapshot().componentCount(),
                "非树边应当被提升为树边，分量保持连通");
        assertEquals(graph.componentId("a"), graph.componentId("c"));
    }

    @Test
    void parallelEdgeActsAsReplacement() {
        SimpleGraph<String> graph = graphOf("a", "b");
        Edge<String> first = graph.addEdge("a", "b", EdgeAttrs.DEFAULT);
        Edge<String> second = graph.addEdge("a", "b", EdgeAttrs.DEFAULT);
        assertEquals(1, graph.snapshot().componentCount());

        graph.removeEdge(first);
        assertEquals(1, graph.snapshot().componentCount(), "平行边应当接管连通性");
        assertEquals(graph.componentId("a"), graph.componentId("b"));

        graph.removeEdge(second);
        assertEquals(2, graph.snapshot().componentCount());
        assertNotEquals(graph.componentId("a"), graph.componentId("b"));
    }

    @Test
    void starLosesLeavesOneByOne() {
        SimpleGraph<String> graph = graphOf("hub", "l1", "l2", "l3");
        List<Edge<String>> spokes = new ArrayList<Edge<String>>();
        spokes.add(graph.addEdge("hub", "l1", EdgeAttrs.DEFAULT));
        spokes.add(graph.addEdge("hub", "l2", EdgeAttrs.DEFAULT));
        spokes.add(graph.addEdge("hub", "l3", EdgeAttrs.DEFAULT));

        for (int i = 0; i < spokes.size(); i++) {
            graph.removeEdge(spokes.get(i));
            assertEquals(1 + i + 1, graph.snapshot().componentCount(),
                    "每删一根辐条应当多出一个分量");
        }
    }

    @Test
    void longChainMiddleRemovalGivesTwoHalves() {
        String[] names = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "10"};
        SimpleGraph<String> graph = chain(names);
        graph.removeEdge(edgeBetween(graph, "5", "6"));

        assertEquals(2, graph.snapshot().componentCount());
        for (String left : new String[]{"1", "2", "3", "4", "5"}) {
            for (String right : new String[]{"6", "7", "8", "9", "10"}) {
                assertNotEquals(graph.componentId(left), graph.componentId(right),
                        left + " 与 " + right + " 应当在不同分量");
            }
        }
        assertEquals(graph.componentId("1"), graph.componentId("5"));
        assertEquals(graph.componentId("6"), graph.componentId("10"));
    }

    @Test
    void nodeRemovalSplitsPath() {
        SimpleGraph<String> graph = chain("a", "b", "c");
        graph.removeNode("b");
        assertEquals(2, graph.snapshot().componentCount());
        assertNotEquals(graph.componentId("a"), graph.componentId("c"));
    }

    @Test
    void selfLoopDoesNotAffectComponent() {
        SimpleGraph<String> graph = graphOf("a", "b");
        graph.addEdge("a", "a", EdgeAttrs.DEFAULT);
        assertEquals(2, graph.snapshot().componentCount());
        assertNotEquals(graph.componentId("a"), graph.componentId("b"));

        Edge<String> loop = graph.outEdges("a").get(0);
        graph.removeEdge(loop);
        assertEquals(2, graph.snapshot().componentCount());
    }

    @Test
    void directionsAreIgnoredForConnectivity() {
        SimpleGraph<String> graph = graphOf("a", "b");
        graph.addEdge("b", "a", EdgeAttrs.DEFAULT);
        assertEquals(1, graph.snapshot().componentCount(),
                "连通性是无向概念，方向不影响分量");
    }

    // ------------------------------------------------------------------ 随机对拍

    @Test
    void randomOperationsMatchBreadthFirstOracle() {
        for (long seed = 1; seed <= 16; seed++) {
            Random random = new Random(seed);
            SimpleGraph<String> graph = new SimpleGraph<String>();
            for (int i = 0; i < 12; i++) {
                graph.addNode("n" + i);
            }
            List<String> log = new ArrayList<String>();
            for (int step = 0; step < 600; step++) {
                log.add(step + ": " + applyRandomOperation(graph, random));
                if (log.size() > 20) {
                    log.remove(0);
                }
                try {
                    assertMatchesOracle(graph, "seed=" + seed + ", step=" + step);
                } catch (AssertionError error) {
                    StringBuilder message = new StringBuilder();
                    message.append(error.getMessage()).append("\n最近的操作：");
                    for (int i = 0; i < log.size(); i++) {
                        message.append("\n  ").append(log.get(i));
                    }
                    throw new AssertionError(message.toString(), error);
                }
            }
        }
    }

    /**
     * 先堆出稠密图，再集中删边。这专门压"删树边后找替换边"这条路径：
     * 稠密图里几乎每次删边都能找到替换边，写错了很容易漏判。
     */
    @Test
    void denseGraphThenHeavyRemovalMatchesOracle() {
        for (long seed = 100; seed <= 112; seed++) {
            Random random = new Random(seed);
            SimpleGraph<String> graph = new SimpleGraph<String>();
            for (int i = 0; i < 8; i++) {
                graph.addNode("d" + i);
            }
            for (int i = 0; i < 8; i++) {
                for (int j = 0; j < 8; j++) {
                    if (i != j) {
                        graph.addEdge("d" + i, "d" + j, EdgeAttrs.DEFAULT);
                    }
                }
            }
            assertMatchesOracle(graph, "稠密图构建完成 seed=" + seed);

            List<String> log = new ArrayList<String>();
            for (int step = 0; step < 200; step++) {
                List<Edge<String>> edges = graph.snapshot().edges();
                if (edges.isEmpty()) {
                    break;
                }
                Edge<String> victim = edges.get(random.nextInt(edges.size()));
                log.add(step + ": removeEdge " + victim.from + "->" + victim.to);
                if (log.size() > 15) {
                    log.remove(0);
                }
                graph.removeEdge(victim);
                try {
                    assertMatchesOracle(graph, "seed=" + seed + ", removal step=" + step);
                } catch (AssertionError error) {
                    StringBuilder message = new StringBuilder();
                    message.append(error.getMessage()).append("\n最近的删除：");
                    for (int i = 0; i < log.size(); i++) {
                        message.append("\n  ").append(log.get(i));
                    }
                    throw new AssertionError(message.toString(), error);
                }
            }
        }
    }

    /** 反复拆掉再重建同一批节点，压 slot 复用与分量标识复用。 */
    @Test
    void repeatedNodeChurnKeepsComponentsCorrect() {
        Random random = new Random(777L);
        SimpleGraph<String> graph = new SimpleGraph<String>();
        for (int round = 0; round < 200; round++) {
            for (int i = 0; i < 5; i++) {
                graph.addNode("c" + i);
            }
            for (int i = 0; i + 1 < 5; i++) {
                graph.addEdge("c" + i, "c" + (i + 1), EdgeAttrs.DEFAULT);
            }
            assertMatchesOracle(graph, "churn round=" + round + " 构建后");

            List<String> nodes = new ArrayList<String>(graph.nodes());
            int victim = random.nextInt(nodes.size());
            graph.removeNode(nodes.get(victim));
            assertMatchesOracle(graph, "churn round=" + round + " 删除 " + nodes.get(victim) + " 后");

            graph.clear();
            assertMatchesOracle(graph, "churn round=" + round + " 清空后");
        }
    }

    @Test
    void randomOperationsInsideBatchMatchOracle() {
        Random random = new Random(99L);
        SimpleGraph<String> graph = new SimpleGraph<String>();
        for (int i = 0; i < 8; i++) {
            graph.addNode("b" + i);
        }
        for (int step = 0; step < 120; step++) {
            graph.beginBatch();
            for (int inner = 0; inner < 3; inner++) {
                applyRandomOperation(graph, random);
            }
            graph.endBatch();
            assertMatchesOracle(graph, "batch step=" + step);
        }
    }

    /** 规模测试：5000 节点的链，删中间一条边应当切成两半，且不需要全量重算也能立刻回答。 */
    @Test
    void largeChainRemainsConsistent() {
        int size = 5000;
        SimpleGraph<Integer> graph = new SimpleGraph<Integer>();
        for (int i = 0; i < size; i++) {
            graph.addNode(Integer.valueOf(i));
        }
        for (int i = 0; i + 1 < size; i++) {
            graph.addEdge(Integer.valueOf(i), Integer.valueOf(i + 1), EdgeAttrs.DEFAULT);
        }
        assertEquals(1, graph.snapshot().componentCount());

        int cut = size / 2;
        Edge<Integer> bridge = graph.edgesBetween(Integer.valueOf(cut), Integer.valueOf(cut + 1)).get(0);
        graph.removeEdge(bridge);

        assertEquals(2, graph.snapshot().componentCount());
        assertEquals(graph.componentId(Integer.valueOf(0)), graph.componentId(Integer.valueOf(cut)));
        assertEquals(graph.componentId(Integer.valueOf(cut + 1)),
                graph.componentId(Integer.valueOf(size - 1)));

        // 重新接上之后应当合并回一个分量
        graph.addEdge(Integer.valueOf(cut), Integer.valueOf(cut + 1), EdgeAttrs.DEFAULT);
        assertEquals(1, graph.snapshot().componentCount());
        graph.checkInvariants();
    }

    @Test
    void emptyGraphHasNoComponents() {
        SimpleGraph<String> graph = new SimpleGraph<String>();
        assertEquals(0, graph.snapshot().componentCount());
        assertEquals(0, graph.snapshot().nodeCount());
        assertEquals(0, graph.snapshot().edgeCount());
        assertTrue(graph.nodes().isEmpty());
    }

    // ------------------------------------------------------------------ 辅助

    private static String applyRandomOperation(SimpleGraph<String> graph, Random random) {
        List<String> live = new ArrayList<String>(graph.nodes());
        int choice = random.nextInt(100);
        if (choice < 15 || live.size() < 2) {
            String node = "n" + random.nextInt(10);
            return (graph.addNode(node) ? "addNode " : "addNode(dup) ") + node;
        }
        if (choice < 30) {
            String node = live.get(random.nextInt(live.size()));
            return (graph.removeNode(node) ? "removeNode " : "removeNode(miss) ") + node;
        }
        if (choice < 70) {
            String from = live.get(random.nextInt(live.size()));
            String to = live.get(random.nextInt(live.size()));
            graph.addEdge(from, to, EdgeAttrs.DEFAULT);
            return "addEdge " + from + "->" + to;
        }
        List<Edge<String>> edges = graph.snapshot().edges();
        if (edges.isEmpty()) {
            return "removeEdge(skip)";
        }
        Edge<String> edge = edges.get(random.nextInt(edges.size()));
        return (graph.removeEdge(edge) ? "removeEdge " : "removeEdge(miss) ")
                + edge.from + "->" + edge.to;
    }

    private static void assertMatchesOracle(SimpleGraph<String> graph, String context) {
        // 先查内部不变量：它能把"生成森林没张成分量"这类根因和"划分对不上"这个表象分开。
        graph.checkInvariants();
        Set<Set<String>> expected = partitionByBreadthFirst(graph);
        Set<Set<String>> actual = partitionByComponentId(graph);
        assertEquals(expected, actual, "连通分量与全量 BFS 不一致：" + context);
        assertEquals(expected.size(), graph.snapshot().componentCount(),
                "分量计数不一致：" + context);
        assertEquals(graph.edgeCount(), graph.snapshot().edgeCount(),
                "边计数与快照不一致：" + context);
        assertEquals(graph.nodeCount(), graph.snapshot().nodeCount(),
                "节点计数与快照不一致：" + context);
    }

    private static Set<Set<String>> partitionByComponentId(SimpleGraph<String> graph) {
        Map<Integer, Set<String>> byComponent = new HashMap<Integer, Set<String>>();
        for (String node : graph.nodes()) {
            int id = graph.componentId(node);
            Set<String> bucket = byComponent.get(Integer.valueOf(id));
            if (bucket == null) {
                bucket = new TreeSet<String>();
                byComponent.put(Integer.valueOf(id), bucket);
            }
            bucket.add(node);
        }
        return new HashSet<Set<String>>(byComponent.values());
    }

    private static Set<Set<String>> partitionByBreadthFirst(SimpleGraph<String> graph) {
        Map<String, Set<String>> adjacency = new LinkedHashMap<String, Set<String>>();
        for (String node : graph.nodes()) {
            adjacency.put(node, new LinkedHashSet<String>());
        }
        for (Edge<String> edge : graph.snapshot().edges()) {
            adjacency.get(edge.from).add(edge.to);
            adjacency.get(edge.to).add(edge.from);
        }

        Set<Set<String>> result = new HashSet<Set<String>>();
        Set<String> visited = new HashSet<String>();
        for (String start : adjacency.keySet()) {
            if (!visited.add(start)) {
                continue;
            }
            Set<String> component = new TreeSet<String>();
            Deque<String> queue = new ArrayDeque<String>();
            queue.add(start);
            component.add(start);
            while (!queue.isEmpty()) {
                String current = queue.poll();
                for (String next : adjacency.get(current)) {
                    if (visited.add(next)) {
                        component.add(next);
                        queue.add(next);
                    }
                }
            }
            result.add(component);
        }
        return result;
    }

    private static SimpleGraph<String> graphOf(String... nodes) {
        SimpleGraph<String> graph = new SimpleGraph<String>();
        for (String node : nodes) {
            graph.addNode(node);
        }
        return graph;
    }

    /** 按顺序连成一条链。 */
    private static SimpleGraph<String> chain(String... nodes) {
        SimpleGraph<String> graph = graphOf(nodes);
        for (int i = 0; i + 1 < nodes.length; i++) {
            graph.addEdge(nodes[i], nodes[i + 1], EdgeAttrs.DEFAULT);
        }
        return graph;
    }

    private static Edge<String> edgeBetween(SimpleGraph<String> graph, String from, String to) {
        List<Edge<String>> candidates = graph.edgesBetween(from, to);
        if (candidates.isEmpty()) {
            candidates = graph.edgesBetween(to, from);
        }
        assertTrue(!candidates.isEmpty(), "找不到 " + from + " 与 " + to + " 之间的边");
        return candidates.get(0);
    }
}
