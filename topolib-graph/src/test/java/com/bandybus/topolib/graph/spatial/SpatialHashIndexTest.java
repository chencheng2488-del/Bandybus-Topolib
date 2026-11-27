package com.bandybus.topolib.graph.spatial;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpatialHashIndexTest {

    @Test
    void rejectsInvalidCellSize() {
        assertThrows(IllegalArgumentException.class, () -> new SpatialHashIndex<String>(0.0));
        assertThrows(IllegalArgumentException.class, () -> new SpatialHashIndex<String>(-1.0));
        assertThrows(IllegalArgumentException.class,
                () -> new SpatialHashIndex<String>(Double.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class,
                () -> new SpatialHashIndex<String>(Double.NaN));
    }

    @Test
    void insertMoveAndRemove() {
        SpatialHashIndex<String> index = new SpatialHashIndex<String>(8.0);
        assertTrue(index.update("a", 0, 0, 0));
        assertEquals(1, index.size());
        assertTrue(index.contains("a"));

        // 同一格子内移动：不算新增
        assertFalse(index.update("a", 1, 1, 1));
        assertEquals(1, index.size());

        // 跨格子移动
        assertFalse(index.update("a", 100, 100, 100));
        assertTrue(index.contains("a"));
        assertEquals(1, index.size());

        assertTrue(index.remove("a"));
        assertFalse(index.remove("a"));
        assertEquals(0, index.size());
    }

    @Test
    void queryRespectsRadius() {
        SpatialHashIndex<String> index = new SpatialHashIndex<String>(4.0);
        index.update("origin", 0, 0, 0);
        index.update("near", 3, 0, 0);
        index.update("edge", 5, 0, 0);
        index.update("far", 50, 0, 0);

        List<String> hits = index.query(0, 0, 0, 5.0);
        assertTrue(hits.contains("origin"));
        assertTrue(hits.contains("near"));
        assertTrue(hits.contains("edge"), "半径边界上的点必须被包含");
        assertFalse(hits.contains("far"));
    }

    @Test
    void queryWithZeroRadiusReturnsExactMatches() {
        SpatialHashIndex<String> index = new SpatialHashIndex<String>(4.0);
        index.update("exact", 7, 7, 7);
        index.update("nearby", 8, 7, 7);
        List<String> hits = index.query(7, 7, 7, 0.0);
        assertEquals(Collections.singletonList("exact"), hits);
    }

    @Test
    void queryOnEmptyIndexReturnsEmpty() {
        assertTrue(new SpatialHashIndex<String>(4.0).query(0, 0, 0, 10).isEmpty());
    }

    @Test
    void rejectsNegativeOrNonFiniteRadius() {
        SpatialHashIndex<String> index = new SpatialHashIndex<String>(4.0);
        assertThrows(IllegalArgumentException.class, () -> index.query(0, 0, 0, -1.0));
        assertThrows(IllegalArgumentException.class,
                () -> index.query(0, 0, 0, Double.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> index.query(0, 0, 0, Double.NaN));
    }

    @Test
    void rejectsNonFiniteCoordinates() {
        SpatialHashIndex<String> index = new SpatialHashIndex<String>(4.0);
        assertThrows(IllegalArgumentException.class,
                () -> index.update("a", Double.NaN, 0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> index.update("a", 0, Double.NEGATIVE_INFINITY, 0));
        assertThrows(IllegalArgumentException.class, () -> index.query(Double.NaN, 0, 0, 1));
    }

    @Test
    void rejectsNullNode() {
        SpatialHashIndex<String> index = new SpatialHashIndex<String>(4.0);
        assertThrows(NullPointerException.class, () -> index.update(null, 0, 0, 0));
        assertFalse(index.remove(null));
    }

    @Test
    void handlesNegativeCoordinates() {
        SpatialHashIndex<String> index = new SpatialHashIndex<String>(10.0);
        index.update("neg", -25, -25, -25);
        assertTrue(index.query(-25, -25, -25, 0.0).contains("neg"));
        assertTrue(index.query(-20, -20, -20, 10.0).contains("neg"));
        assertFalse(index.query(0, 0, 0, 5.0).contains("neg"));
    }

    @Test
    void clearEmptiesEverything() {
        SpatialHashIndex<String> index = new SpatialHashIndex<String>(4.0);
        index.update("a", 0, 0, 0);
        index.update("b", 10, 10, 10);
        index.clear();
        assertEquals(0, index.size());
        assertFalse(index.contains("a"));
        assertTrue(index.query(0, 0, 0, 100).isEmpty());
    }

    /**
     * 对拍：随机点位与随机查询，结果必须与暴力距离过滤完全一致。
     * 这是索引正确性的主要保障——暴力实现显然正确，索引实现要与之等价。
     */
    @Test
    void hugeRadiusDoesNotScanEmptySpace() {
        SpatialHashIndex<String> index = new SpatialHashIndex<String>(4.0);
        index.update("a", 0, 0, 0);
        index.update("b", 1000, 1000, 1000);

        // 半径远大于索引范围：必须走"扫已占用格子"的退化路径，而不是遍历上百万个空格子。
        List<String> hits = index.query(0, 0, 0, 1_000_000.0);
        assertEquals(2, hits.size());
        assertTrue(hits.contains("a"));
        assertTrue(hits.contains("b"));
    }

    @Test
    void absurdRadiusStillReturnsAllWithoutThrowing() {
        SpatialHashIndex<String> index = new SpatialHashIndex<String>(4.0);
        index.update("a", 0, 0, 0);
        // 这个半径换算成格子下标会超出 int 范围，必须退化成全表扫描而不是抛异常
        List<String> hits = index.query(0, 0, 0, 1.0e15);
        assertEquals(Collections.singletonList("a"), hits);
    }

    @Test
    void queryResultsAreOrderedDeterministically() {
        SpatialHashIndex<Integer> index = new SpatialHashIndex<Integer>(8.0);
        for (int i = 0; i < 50; i++) {
            index.update(Integer.valueOf(i), i, 0, 0);
        }
        List<Integer> first = index.query(25, 0, 0, 30.0);
        List<Integer> second = index.query(25, 0, 0, 30.0);
        assertEquals(first, second, "同一状态的查询顺序必须可复现");
    }

    @Test
    void rejectsCoordinatesThatOverflowCellIndex() {
        // 格子极小 + 坐标极大 → 格子下标超出 int 范围，必须明确报错而不是静默截断
        SpatialHashIndex<String> index = new SpatialHashIndex<String>(0.001);
        assertThrows(IllegalArgumentException.class,
                () -> index.update("far", 1.0e9, 0, 0));
    }

    @Test
    void matchesBruteForceOnRandomData() {
        Random random = new Random(20261127L);
        SpatialHashIndex<Integer> index = new SpatialHashIndex<Integer>(7.0);
        List<double[]> points = new ArrayList<double[]>();

        for (int i = 0; i < 400; i++) {
            double x = random.nextDouble() * 200.0 - 100.0;
            double y = random.nextDouble() * 200.0 - 100.0;
            double z = random.nextDouble() * 200.0 - 100.0;
            points.add(new double[]{x, y, z});
            index.update(Integer.valueOf(i), x, y, z);
        }

        for (int round = 0; round < 200; round++) {
            double cx = random.nextDouble() * 200.0 - 100.0;
            double cy = random.nextDouble() * 200.0 - 100.0;
            double cz = random.nextDouble() * 200.0 - 100.0;
            double radius = random.nextDouble() * 60.0;

            Set<Integer> expected = new LinkedHashSet<Integer>();
            for (int i = 0; i < points.size(); i++) {
                double[] p = points.get(i);
                double dx = p[0] - cx;
                double dy = p[1] - cy;
                double dz = p[2] - cz;
                if (dx * dx + dy * dy + dz * dz <= radius * radius) {
                    expected.add(Integer.valueOf(i));
                }
            }

            Set<Integer> actual = new LinkedHashSet<Integer>(index.query(cx, cy, cz, radius));
            assertEquals(expected, actual, "第 " + round + " 轮查询结果不一致");
        }
    }
}
