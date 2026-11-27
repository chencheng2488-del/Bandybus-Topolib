package com.bandybus.topolib.graph.alloc;

/**
 * 最大最小公平分配（水位法）。
 *
 * <p>用途：一次结算里把有限的可用量分给多个端点，要求"不饿死小端点"。
 * 语义是标准的 max-min fairness：先把可用量在所有未饱和端点间均分，
 * 需求小于均分额的端点拿满并退出，剩下的量继续在其余端点间均分，直到分完或全部满足。</p>
 *
 * <p><b>为什么不用差额轮询（DRR）</b>：DRR 是为"不知道未来需求、每 tick 只发一小笔"的
 * 流式场景设计的。结算时所有端点的需求已经通过模拟精确知道，用 DRR 会引入轮数上限
 * 或收敛问题；水位法一次调用就能给出精确的公平份额，且没有残留状态。</p>
 *
 * <p><b>溢出</b>：全部用 {@code long} 运算，任何时候 {@code result[i] <= cap[i]}，
 * 总和 {@code <= total}，因此不会溢出。</p>
 *
 * <p><b>确定性</b>：结果只取决于输入。当可用量除不尽时，多出来的零头按索引升序
 * 每个端点补 1，最多补 {@code n-1} 个，不会影响公平性。</p>
 *
 * <p>无状态、线程安全。</p>
 */
public final class WaterFillingAllocator {

    private WaterFillingAllocator() {
    }

    /**
     * 分配。
     *
     * @param demands 各端点需求，非负
     * @param limits  各端点上限（例如每 tick 速率）；{@code <= 0} 表示不限
     * @param total   当前可用总量，非负
     * @return 各端点实际分到的量；长度为 0 时返回空数组
     * @throws IllegalArgumentException 数组长度不一致，或含负数
     */
    public static long[] allocate(long[] demands, long[] limits, long total) {
        if (demands == null) {
            throw new NullPointerException("demands 不能为 null");
        }
        if (limits == null) {
            throw new NullPointerException("limits 不能为 null");
        }
        if (demands.length != limits.length) {
            throw new IllegalArgumentException(
                    "demands 长度 " + demands.length + " 与 limits 长度 " + limits.length + " 不一致");
        }
        if (total < 0L) {
            throw new IllegalArgumentException("total 不能为负：" + total);
        }

        int slots = demands.length;
        long[] result = new long[slots];
        if (slots == 0 || total == 0L) {
            return result;
        }

        long[] caps = new long[slots];
        for (int i = 0; i < slots; i++) {
            if (demands[i] < 0L) {
                throw new IllegalArgumentException("demands[" + i + "] 不能为负：" + demands[i]);
            }
            long limit = limits[i] <= 0L ? Long.MAX_VALUE : limits[i];
            caps[i] = Math.min(demands[i], limit);
        }

        boolean[] active = new boolean[slots];
        int activeCount = 0;
        for (int i = 0; i < slots; i++) {
            if (caps[i] > 0L) {
                active[i] = true;
                activeCount++;
            }
        }

        long remaining = total;
        while (activeCount > 0 && remaining > 0L) {
            long share = remaining / activeCount;
            if (share == 0L) {
                // 可用量已经少于端点数，剩下的零头交给下面的收尾循环
                break;
            }
            boolean anyoneSaturated = false;
            for (int i = 0; i < slots; i++) {
                if (!active[i]) {
                    continue;
                }
                long need = caps[i] - result[i];
                long give = Math.min(need, share);
                if (give > 0L) {
                    result[i] += give;
                    remaining -= give;
                }
                if (need <= give) {
                    active[i] = false;
                    activeCount--;
                    anyoneSaturated = true;
                }
            }
            if (!anyoneSaturated || remaining == 0L) {
                break;
            }
        }

        // 收尾：把除不尽的零头按索引顺序每个端点补 1。
        // 这里必须限制"每个最多补 1"——剩余量一定小于活跃端点数，
        // 如果按需求补，第一个端点会把余量全部吃掉，就变成了[3,0,0,0]这种不公平结果。
        for (int i = 0; i < slots && remaining > 0L; i++) {
            if (!active[i]) {
                continue;
            }
            long give = Math.min(1L, caps[i] - result[i]);
            if (give > 0L) {
                result[i] += give;
                remaining -= give;
            }
        }
        return result;
    }
}
