package com.bandybus.topolib.graph.alloc;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FairAllocatorTest {

    @Test
    void rejectsInvalidConstruction() {
        assertThrows(IllegalArgumentException.class, () -> new FairAllocator(-1));
        assertThrows(IllegalArgumentException.class, () -> new FairAllocator(1, 0));
        assertThrows(IllegalArgumentException.class, () -> new FairAllocator(1, -5));
    }

    @Test
    void rejectsInvalidQuantum() {
        FairAllocator allocator = new FairAllocator(2);
        assertThrows(IllegalArgumentException.class, () -> allocator.setQuantum(0, -1L));
        assertThrows(IndexOutOfBoundsException.class, () -> allocator.setQuantum(-1, 1L));
        assertThrows(IndexOutOfBoundsException.class, () -> allocator.setQuantum(2, 1L));
    }

    @Test
    void zeroSlotsIsAllowed() {
        FairAllocator allocator = new FairAllocator(0);
        long[] result = allocator.allocate(new long[0], 100L);
        assertEquals(0, result.length);
    }

    @Test
    void rejectsBadDemandAndAvailable() {
        FairAllocator allocator = new FairAllocator(2);
        assertThrows(NullPointerException.class, () -> allocator.allocate(null, 10L));
        assertThrows(IllegalArgumentException.class,
                () -> allocator.allocate(new long[]{1L}, 10L));
        assertThrows(IllegalArgumentException.class,
                () -> allocator.allocate(new long[]{1L, -1L}, 10L));
        assertThrows(IllegalArgumentException.class,
                () -> allocator.allocate(new long[]{1L, 1L}, -1L));
    }

    @Test
    void zeroAvailableAllocatesNothing() {
        FairAllocator allocator = new FairAllocator(2);
        allocator.setQuantum(0, 10L);
        allocator.setQuantum(1, 10L);
        long[] result = allocator.allocate(new long[]{100L, 100L}, 0L);
        assertEquals(0L, result[0]);
        assertEquals(0L, result[1]);
    }

    @Test
    void zeroDemandIsRespected() {
        FairAllocator allocator = new FairAllocator(2);
        allocator.setQuantum(0, 10L);
        allocator.setQuantum(1, 10L);
        long[] result = allocator.allocate(new long[]{0L, 100L}, 100L);
        assertEquals(0L, result[0]);
        assertTrue(result[1] > 0L);
    }

    @Test
    void neverExceedsAvailableTotal() {
        Random random = new Random(4242L);
        FairAllocator allocator = new FairAllocator(5);
        for (int i = 0; i < 5; i++) {
            allocator.setQuantum(i, 1L + random.nextInt(20));
        }
        for (int round = 0; round < 500; round++) {
            long[] demand = new long[5];
            for (int i = 0; i < 5; i++) {
                demand[i] = random.nextInt(1000);
            }
            long available = random.nextInt(2000);
            long[] result = allocator.allocate(demand, available);
            long total = 0L;
            for (int i = 0; i < 5; i++) {
                assertTrue(result[i] <= demand[i], "分配量不能超过需求");
                assertTrue(result[i] >= 0L);
                total += result[i];
            }
            assertTrue(total <= available, "总分配量不能超过可用量");
        }
    }

    @Test
    void rotatesFairlyWhenDemandIsSaturated() {
        FairAllocator allocator = new FairAllocator(3);
        for (int i = 0; i < 3; i++) {
            allocator.setQuantum(i, 10L);
        }
        long[] total = new long[3];
        long[] demand = new long[]{Long.MAX_VALUE / 4, Long.MAX_VALUE / 4, Long.MAX_VALUE / 4};
        for (int tick = 0; tick < 300; tick++) {
            long[] result = allocator.allocate(demand, 30L);
            for (int i = 0; i < 3; i++) {
                total[i] += result[i];
            }
        }
        long sum = total[0] + total[1] + total[2];
        assertEquals(300L * 30L, sum, "守恒：总量必须等于可用总量");
        for (int i = 0; i < 3; i++) {
            assertTrue(Math.abs(total[i] - sum / 3L) <= 20L,
                    "各端点的长期分配应接近均等，实际 " + total[i]);
        }
    }

    @Test
    void smallEndpointIsServedQuickly() {
        FairAllocator allocator = new FairAllocator(2);
        allocator.setQuantum(0, 10L);
        allocator.setQuantum(1, 10L);
        long[] result = allocator.allocate(new long[]{1L, 10000L}, 100L);
        assertEquals(1L, result[0], "小需求端点必须被满足，不能被大端点挤掉");
    }

    @Test
    void creditIsCappedAtTwiceQuantum() {
        FairAllocator allocator = new FairAllocator(1);
        allocator.setQuantum(0, 5L);
        for (int i = 0; i < 50; i++) {
            allocator.allocate(new long[]{0L}, 100L);
            assertTrue(allocator.credit(0) <= 10L,
                    "空闲端点积攒的额度必须封顶在 2 倍 quantum，实际 " + allocator.credit(0));
        }
    }

    @Test
    void zeroQuantumEndpointsGetNothing() {
        FairAllocator allocator = new FairAllocator(2);
        allocator.setQuantum(0, 0L);
        allocator.setQuantum(1, 10L);
        long[] result = allocator.allocate(new long[]{100L, 100L}, 100L);
        assertEquals(0L, result[0]);
        assertTrue(result[1] > 0L);
    }

    @Test
    void handlesHugeQuantumWithoutOverflow() {
        FairAllocator allocator = new FairAllocator(1);
        allocator.setQuantum(0, Long.MAX_VALUE);
        long[] result = allocator.allocate(new long[]{Long.MAX_VALUE}, Long.MAX_VALUE);
        assertEquals(Long.MAX_VALUE, result[0]);
        assertTrue(allocator.credit(0) >= 0L, "额度不能溢出成负数");
    }

    @Test
    void roundCapLeavesRemainderUnallocatedButConserves() {
        // 每轮每端点只加 1 点额度，10 轮最多分配 30
        FairAllocator allocator = new FairAllocator(3, 10);
        for (int i = 0; i < 3; i++) {
            allocator.setQuantum(i, 1L);
        }
        long[] demand = new long[]{Long.MAX_VALUE / 4, Long.MAX_VALUE / 4, Long.MAX_VALUE / 4};
        long[] result = allocator.allocate(demand, 100000L);
        long total = result[0] + result[1] + result[2];
        assertTrue(total <= 100000L, "守恒：不能超过可用量");
        assertEquals(30L, total,
                "轮数上限应当把本轮分配压到 quantum × 端点数 × 轮数");
    }

    @Test
    void resetClearsCredits() {
        FairAllocator allocator = new FairAllocator(1);
        allocator.setQuantum(0, 10L);
        allocator.allocate(new long[]{0L}, 10L);
        assertTrue(allocator.credit(0) > 0L);
        allocator.reset();
        assertEquals(0L, allocator.credit(0));
    }
}
