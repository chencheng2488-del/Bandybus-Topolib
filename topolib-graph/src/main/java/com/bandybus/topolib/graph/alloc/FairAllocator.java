package com.bandybus.topolib.graph.alloc;

/**
 * 差额轮询（DRR，Deficit Round Robin）分配器。
 *
 * <p>用途：把一个共享缓冲按权重分给多个端点，且不饿死小端点。
 * 每轮给每个端点补充一份额度（quantum），本轮用不完的额度留到下一轮，
 * 但保留的额度有上限（两倍 quantum），防止空闲端点在长时间不参与后积攒出巨额信用、
 * 一恢复就把别人挤空。</p>
 *
 * <p><b>守恒</b>：返回数组的总和永远不超过 {@code available}，且每个元素不超过对应的需求。
 * 这两条是可直接断言的硬约束。</p>
 *
 * <p><b>为什么需要轮数上限</b>：如果要分配的余量超过"轮数 × 总 quantum"，
 * 理论上需要一直轮下去。为了避免在游戏 tick 里出现不可控的循环，本类限制轮数；
 * 到上限后剩下的量留在缓冲里，下一 tick 继续。这是"分配不足"而不是"分配错误"——
 * 守恒仍然成立。</p>
 *
 * <p><b>线程</b>：非线程安全。</p>
 */
public final class FairAllocator {

    /** 默认轮数上限。取值足够大，正常场景不会触顶；触顶时只影响本 tick 的分配比例。 */
    public static final int DEFAULT_MAX_ROUNDS = 1024;

    private final long[] quantum;
    private final long[] credit;
    private final long[] creditCap;
    private final int maxRounds;
    private int cursor;

    public FairAllocator(int slots) {
        this(slots, DEFAULT_MAX_ROUNDS);
    }

    /**
     * @param slots     端点数，不得为负
     * @param maxRounds 每次分配的最大轮数，必须为正
     */
    public FairAllocator(int slots, int maxRounds) {
        if (slots < 0) {
            throw new IllegalArgumentException("slots 不能为负：" + slots);
        }
        if (maxRounds <= 0) {
            throw new IllegalArgumentException("maxRounds 必须为正：" + maxRounds);
        }
        this.quantum = new long[slots];
        this.credit = new long[slots];
        this.creditCap = new long[slots];
        this.maxRounds = maxRounds;
    }

    public int slots() {
        return quantum.length;
    }

    /**
     * 设置某个端点的额度。
     *
     * @param value 非负；0 表示该端点不参与分配
     */
    public void setQuantum(int index, long value) {
        checkIndex(index);
        if (value < 0L) {
            throw new IllegalArgumentException("quantum 不能为负：" + value);
        }
        quantum[index] = value;
        creditCap[index] = value > (Long.MAX_VALUE / 2) ? Long.MAX_VALUE : value * 2L;
        if (credit[index] > creditCap[index]) {
            credit[index] = creditCap[index];
        }
    }

    public long quantum(int index) {
        checkIndex(index);
        return quantum[index];
    }

    /** 当前保留的额度（调试与测试用）。 */
    public long credit(int index) {
        checkIndex(index);
        return credit[index];
    }

    /** 清空所有保留额度并把轮转起点复位。 */
    public void reset() {
        for (int i = 0; i < credit.length; i++) {
            credit[i] = 0L;
        }
        cursor = 0;
    }

    /**
     * 执行一次分配。
     *
     * @param demand    每个端点的需求量，长度必须等于 {@link #slots()}，元素非负
     * @param available 本轮可用总量，非负
     * @return 每个端点实际分到的量；长度与 {@code demand} 相同
     */
    public long[] allocate(long[] demand, long available) {
        if (demand == null) {
            throw new NullPointerException("demand 不能为 null");
        }
        if (demand.length != quantum.length) {
            throw new IllegalArgumentException(
                    "demand 长度 " + demand.length + " 与端点数 " + quantum.length + " 不一致");
        }
        if (available < 0L) {
            throw new IllegalArgumentException("available 不能为负：" + available);
        }
        for (int i = 0; i < demand.length; i++) {
            if (demand[i] < 0L) {
                throw new IllegalArgumentException("demand[" + i + "] 不能为负：" + demand[i]);
            }
        }

        long[] result = new long[demand.length];
        int slots = demand.length;
        if (slots == 0 || available == 0L) {
            return result;
        }

        long[] remainingDemand = new long[slots];
        System.arraycopy(demand, 0, remainingDemand, 0, slots);
        long remaining = available;

        for (int round = 0; round < maxRounds; round++) {
            boolean progress = false;
            for (int offset = 0; offset < slots; offset++) {
                int index = (cursor + offset) % slots;
                credit[index] = capCredit(credit[index], quantum[index], creditCap[index]);
                if (credit[index] <= 0L) {
                    continue;
                }
                long want = Math.min(remainingDemand[index], remaining);
                if (want <= 0L) {
                    continue;
                }
                long send = Math.min(want, credit[index]);
                if (send <= 0L) {
                    continue;
                }
                result[index] += send;
                remainingDemand[index] -= send;
                credit[index] -= send;
                remaining -= send;
                progress = true;
                if (remaining == 0L) {
                    break;
                }
            }
            if (remaining == 0L || !progress) {
                break;
            }
        }

        if (slots > 0) {
            cursor = (cursor + 1) % slots;
        }
        return result;
    }

    private static long capCredit(long current, long quantum, long cap) {
        long next;
        if (current > Long.MAX_VALUE - quantum) {
            next = Long.MAX_VALUE;
        } else {
            next = current + quantum;
        }
        return next > cap ? cap : next;
    }

    private void checkIndex(int index) {
        if (index < 0 || index >= quantum.length) {
            throw new IndexOutOfBoundsException("index=" + index + ", slots=" + quantum.length);
        }
    }
}
