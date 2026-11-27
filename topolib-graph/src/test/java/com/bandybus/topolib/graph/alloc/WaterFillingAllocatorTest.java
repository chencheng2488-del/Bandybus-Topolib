package com.bandybus.topolib.graph.alloc;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WaterFillingAllocatorTest {

    private static final long UNLIMITED = 0L;

    @Test
    void emptyAndZeroCases() {
        assertArrayEquals(new long[0], WaterFillingAllocator.allocate(new long[0], new long[0], 100L));
        assertArrayEquals(new long[]{0L, 0L},
                WaterFillingAllocator.allocate(new long[]{5L, 5L}, new long[]{0L, 0L}, 0L));
        assertArrayEquals(new long[]{0L, 0L},
                WaterFillingAllocator.allocate(new long[]{0L, 0L}, new long[]{0L, 0L}, 100L));
    }

    @Test
    void givesEveryoneTheirDemandWhenSupplyIsEnough() {
        long[] result = WaterFillingAllocator.allocate(
                new long[]{3L, 7L, 1L}, new long[]{UNLIMITED, UNLIMITED, UNLIMITED}, 100L);
        assertArrayEquals(new long[]{3L, 7L, 1L}, result);
    }

    @Test
    void splitsEquallyWhenEveryoneWantsMore() {
        long[] result = WaterFillingAllocator.allocate(
                new long[]{100L, 100L, 100L, 100L}, new long[]{UNLIMITED, UNLIMITED, UNLIMITED, UNLIMITED}, 40L);
        assertArrayEquals(new long[]{10L, 10L, 10L, 10L}, result);
    }

    @Test
    void smallEndpointIsSatisfiedFirst() {
        // 大端点各要 1000，小端点只要 1；总量 100
        long[] result = WaterFillingAllocator.allocate(
                new long[]{1L, 1000L, 1000L}, new long[]{UNLIMITED, UNLIMITED, UNLIMITED}, 100L);
        assertEquals(1L, result[0], "小端点必须拿满，不被大端点稀释");
        assertTrue(result[1] + result[2] <= 99L);
        assertEquals(100L, result[0] + result[1] + result[2], "余量应当继续分配，不能浪费");
    }

    @Test
    void limitsCapEachEndpoint() {
        long[] result = WaterFillingAllocator.allocate(
                new long[]{100L, 100L}, new long[]{5L, 1000L}, 100L);
        assertEquals(5L, result[0]);
        assertEquals(95L, result[1], "被上限卡住的份额应当让给其他端点");
    }

    @Test
    void leftoverIsDistributedNotDropped() {
        // 10 分给 3 个端点：3/3/4 之类的分配，总和必须是 10
        long[] result = WaterFillingAllocator.allocate(
                new long[]{100L, 100L, 100L}, new long[]{UNLIMITED, UNLIMITED, UNLIMITED}, 10L);
        assertEquals(10L, result[0] + result[1] + result[2]);
        long max = Math.max(result[0], Math.max(result[1], result[2]));
        long min = Math.min(result[0], Math.min(result[1], result[2]));
        assertTrue(max - min <= 1L, "差值不应超过 1");
    }

    @Test
    void supplySmallerThanEndpointCountStillDistributes() {
        long[] result = WaterFillingAllocator.allocate(
                new long[]{100L, 100L, 100L, 100L}, new long[]{UNLIMITED, UNLIMITED, UNLIMITED, UNLIMITED}, 2L);
        assertEquals(2L, result[0] + result[1] + result[2] + result[3]);
    }

    @Test
    void allSaturatedStopsEarly() {
        long[] result = WaterFillingAllocator.allocate(
                new long[]{1L, 2L}, new long[]{UNLIMITED, UNLIMITED}, 1_000_000L);
        assertArrayEquals(new long[]{1L, 2L}, result);
    }

    @Test
    void handlesHugeValuesWithoutOverflow() {
        long[] result = WaterFillingAllocator.allocate(
                new long[]{Long.MAX_VALUE, Long.MAX_VALUE},
                new long[]{UNLIMITED, UNLIMITED},
                Long.MAX_VALUE);
        // 除不尽的零头会补给第一个端点，两份额相差不超过 1
        assertEquals(Long.MAX_VALUE, result[0] + result[1]);
        assertTrue(Math.abs(result[0] - result[1]) <= 1L);
        assertTrue(result[0] >= 0L && result[1] >= 0L);
    }

    @Test
    void rejectsBadInput() {
        assertThrows(NullPointerException.class,
                () -> WaterFillingAllocator.allocate(null, new long[0], 0L));
        assertThrows(NullPointerException.class,
                () -> WaterFillingAllocator.allocate(new long[0], null, 0L));
        assertThrows(IllegalArgumentException.class,
                () -> WaterFillingAllocator.allocate(new long[1], new long[2], 0L));
        assertThrows(IllegalArgumentException.class,
                () -> WaterFillingAllocator.allocate(new long[]{1L}, new long[]{0L}, -1L));
        assertThrows(IllegalArgumentException.class,
                () -> WaterFillingAllocator.allocate(new long[]{-1L}, new long[]{0L}, 10L));
    }

    @Test
    void negativeLimitMeansUnlimited() {
        long[] result = WaterFillingAllocator.allocate(
                new long[]{10L}, new long[]{-5L}, 10L);
        assertArrayEquals(new long[]{10L}, result);
    }

    /** 对拍：随机输入下必须守恒、不超需求、不超上限，且满足 max-min 公平性。 */
    @Test
    void randomInputsRespectInvariants() {
        Random random = new Random(20261127L);
        for (int round = 0; round < 2000; round++) {
            int slots = random.nextInt(6);
            long[] demands = new long[slots];
            long[] limits = new long[slots];
            for (int i = 0; i < slots; i++) {
                demands[i] = random.nextInt(50);
                limits[i] = random.nextBoolean() ? 0L : random.nextInt(30);
            }
            long total = random.nextInt(200);

            long[] result = WaterFillingAllocator.allocate(demands, limits, total);

            long sum = 0L;
            for (int i = 0; i < slots; i++) {
                assertTrue(result[i] >= 0L, "出现负数");
                assertTrue(result[i] <= demands[i], "超过需求");
                if (limits[i] > 0L) {
                    assertTrue(result[i] <= limits[i], "超过上限");
                }
                sum += result[i];
            }
            assertTrue(sum <= total, "超过可用总量");
            assertTrue(sum == total || everyoneSaturated(demands, limits, result),
                    "有剩余可用量时必定是所有人都已满足");

            // max-min 公平性：所有未饱和的端点分到的量彼此相差不超过 1
            long minUnsatisfied = Long.MAX_VALUE;
            long maxUnsatisfied = Long.MIN_VALUE;
            for (int i = 0; i < slots; i++) {
                long cap = limits[i] <= 0L ? demands[i] : Math.min(demands[i], limits[i]);
                if (result[i] < cap) {
                    minUnsatisfied = Math.min(minUnsatisfied, result[i]);
                    maxUnsatisfied = Math.max(maxUnsatisfied, result[i]);
                }
            }
            if (minUnsatisfied != Long.MAX_VALUE) {
                assertTrue(maxUnsatisfied - minUnsatisfied <= 1L,
                        "未饱和端点之间的份额差超过 1：" + minUnsatisfied + ".." + maxUnsatisfied);
            }
        }
    }

    private static boolean everyoneSaturated(long[] demands, long[] limits, long[] result) {
        for (int i = 0; i < demands.length; i++) {
            long cap = limits[i] <= 0L ? demands[i] : Math.min(demands[i], limits[i]);
            if (result[i] < cap) {
                return false;
            }
        }
        return true;
    }
}
