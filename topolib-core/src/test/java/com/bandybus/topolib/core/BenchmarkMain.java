package com.bandybus.topolib.core;

import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeTypes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 可重复的性能基准。用 {@code ./gradlew :topolib-core:benchmark --offline} 运行。
 *
 * <p>没有接 JMH：这里要的是“同一台机器上 1k/5k/10k 的相对变化”，不是发布级微基准。
 * 所有数据都来自同一个 {@link TestSupport.TestWorld} 与固定 seed，重复运行可比较。</p>
 */
public final class BenchmarkMain {

    private static final int SETTLE_RUNS = 20;

    private BenchmarkMain() {
    }

    public static void main(String[] args) {
        System.out.println("Topolib benchmark");
        System.out.println("java=" + System.getProperty("java.version")
                + " maxHeapMB=" + (Runtime.getRuntime().maxMemory() / 1024L / 1024L));
        System.out.println();
        System.out.println("mode,size,registerOrBuildMs,saveMs,loadMs,settleP50Ms,settleP95Ms,heapUsedMB");
        for (int size : new int[]{1_000, 5_000, 10_000}) {
            runIsolated(size);
        }
        for (int size : new int[]{1_000, 5_000}) {
            runChain(size);
        }
        // 10k 链式连接是 O(N^2) 的构造，单次构建可长达数分钟；
        // 10k 的存档/结算数据由 isolated 场景覆盖，chain 只测到 5k。
    }

    private static void runIsolated(int size) {
        TestSupport.TestWorld world = new TestSupport.TestWorld();
        NodeTypes types = TestSupport.types();
        Topology topology = new Topology(types, DeclarativeConnectPolicy.INSTANCE, world,
                TopologySettings.DEFAULT.withMaxNodesPerNetwork(0));
        long start = System.nanoTime();
        for (int i = 0; i < size; i++) {
            NodePos pos = pos(i);
            topology.register(pos, types.require(i % 2 == 0
                    ? TestSupport.SOURCE_ID : TestSupport.SINK_ID), null);
        }
        long registerMs = ms(start);

        TestSupport.MemoryStore store = new TestSupport.MemoryStore();
        start = System.nanoTime();
        topology.saveTo(store, "bench");
        long saveMs = ms(start);

        start = System.nanoTime();
        topology.loadFrom(store, "bench");
        long loadMs = ms(start);

        long[] settle = settleTimes(topology);
        System.out.println(String.join(",",
                "isolated", Integer.toString(size), Long.toString(registerMs),
                Long.toString(saveMs), Long.toString(loadMs),
                Long.toString(settle[0]), Long.toString(settle[1]),
                Long.toString(usedHeapMb())));
    }

    private static void runChain(int size) {
        TestSupport.TestWorld world = new TestSupport.TestWorld();
        NodeTypes types = TestSupport.types();
        Topology topology = new Topology(types, DeclarativeConnectPolicy.INSTANCE, world,
                TopologySettings.DEFAULT.withMaxNodesPerNetwork(0));
        for (int i = 0; i < size; i++) {
            NodePos pos = pos(i);
            long capacity = 1_000L;
            world.put(pos, new TestSupport.TestStorage(TestSupport.MANA, capacity,
                    i % 2 == 0 ? capacity : 0L));
        }
        long start = System.nanoTime();
        for (int i = 0; i < size; i++) {
            topology.register(pos(i), types.require(i % 2 == 0
                    ? TestSupport.SOURCE_ID : TestSupport.SINK_ID), null);
        }
        for (int i = 0; i + 1 < size; i++) {
            ConnectResult result = topology.connect(pos(i), pos(i + 1));
            if (result != ConnectResult.OK) {
                throw new IllegalStateException("chain connect failed at " + i + ": " + result);
            }
        }
        long buildMs = ms(start);

        TestSupport.MemoryStore store = new TestSupport.MemoryStore();
        start = System.nanoTime();
        topology.saveTo(store, "bench");
        long saveMs = ms(start);

        start = System.nanoTime();
        topology.loadFrom(store, "bench");
        long loadMs = ms(start);

        long[] settle = settleTimes(topology);
        System.out.println(String.join(",",
                "chain", Integer.toString(size), Long.toString(buildMs),
                Long.toString(saveMs), Long.toString(loadMs),
                Long.toString(settle[0]), Long.toString(settle[1]),
                Long.toString(usedHeapMb())));
    }

    private static long[] settleTimes(Topology topology) {
        List<Long> samples = new ArrayList<Long>(SETTLE_RUNS);
        for (int i = 0; i < SETTLE_RUNS; i++) {
            long start = System.nanoTime();
            topology.settle();
            samples.add(Long.valueOf(System.nanoTime() - start));
        }
        Collections.sort(samples);
        long p50 = samples.get(samples.size() / 2) / 1_000_000L;
        long p95 = samples.get((int) Math.ceil(samples.size() * 0.95D) - 1) / 1_000_000L;
        return new long[]{p50, p95};
    }

    private static NodePos pos(int index) {
        return new NodePos(TestSupport.OVERWORLD, index, 0, 0);
    }

    private static long ms(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }

    private static long usedHeapMb() {
        Runtime runtime = Runtime.getRuntime();
        return (runtime.totalMemory() - runtime.freeMemory()) / 1024L / 1024L;
    }
}
