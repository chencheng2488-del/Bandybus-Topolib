package com.bandybus.topolib.graph;

import java.util.ArrayList;
import java.util.Arrays;

/**
 * 连通分量的增量维护器。
 *
 * <p><b>算法</b>（设计文档 §5.2）：</p>
 * <ul>
 *   <li>加边：若两端不同分量，把这条边标记为<b>树边</b>，并把较小分量重标到较大分量（小并大）。</li>
 *   <li>删非树边：连通性不变，{@code O(1)}。</li>
 *   <li>删树边：树被切成两侧，从两侧<b>交替逐点扩展</b>，先扩展完的一侧即较小侧；
 *       扫描该侧所有非树边找一条跨越边，找到就提升为新的树边（分量不变），
 *       找不到就判定分裂，给小侧分配新分量。</li>
 * </ul>
 *
 * <p><b>为什么交替扩展</b>：两侧各做一次完整 BFS 的代价是整棵树的规模；
 * 交替逐点扩展时，规模较小的一侧必然先耗尽，总工作量是 {@code O(2 * min(|A|, |B|))}，
 * 这就是"小侧 BFS"的实现方式。</p>
 *
 * <p><b>为什么用代际标记而不是布尔数组</b>：布尔标记每次用完都要清空，
 * 代价是 {@code O(槽位总数)}，会把小侧 BFS 省下来的开销全部吐回去。
 * 代际标记让"清空"变成一次自增。</p>
 *
 * <p><b>为什么不用并查集</b>：并查集不支持分裂。要在删边后恢复正确的分量，
 * 要么每次全量重算，要么维护生成森林——本类选后者。</p>
 *
 * <p>本类是包内实现细节。</p>
 */
final class ComponentIndex {

    /** 对图内部结构的访问接口，避免与 {@link SimpleGraph} 的具体字段互相依赖。 */
    interface Access {

        IntList outEdges(int slot);

        IntList inEdges(int slot);

        int edgeSource(int edgeId);

        int edgeTarget(int edgeId);

        boolean edgeAlive(int edgeId);

        boolean edgeTree(int edgeId);

        void markTree(int edgeId, boolean tree);
    }

    private final Access access;

    /** slot → 分量标识；未使用的 slot 为 -1。 */
    private int[] comp = new int[0];

    /** slot → 标记所处的代际。 */
    private int[] sideGeneration = new int[0];

    /** slot → 侧标记（1 或 2），仅当 {@code sideGeneration[slot] == generation} 时有效。 */
    private byte[] side = new byte[0];

    /** 分量标识 → 节点数。 */
    private int[] compSize = new int[0];

    /** 分量标识 → 成员 slot 列表。 */
    private final ArrayList<IntList> members = new ArrayList<IntList>();

    /** 可复用的分量标识，避免长时间运行后标识无限增长。 */
    private final IntList freeCompIds = new IntList(4);

    /** 分量标识 → 是否处于空闲状态。用于把"重复释放"这种记账错误立刻暴露出来。 */
    private boolean[] free = new boolean[0];

    private int nextCompId;
    private int generation = 1;

    ComponentIndex(Access access) {
        this.access = access;
    }

    void onSlotAdded(int slot) {
        ensureSlotCapacity(slot + 1);
        int id = newComponentId();
        comp[slot] = id;
        compSize[id] = 1;
        members.get(id).add(slot);
    }

    void onSlotRemoved(int slot) {
        int id = comp[slot];
        if (id < 0) {
            return;
        }
        comp[slot] = -1;
        compSize[id]--;
        if (compSize[id] == 0) {
            members.get(id).clear();
            releaseComponentId(id);
        } else {
            members.get(id).removeValue(slot);
        }
    }

    int componentOf(int slot) {
        return comp[slot];
    }

    /** 内部一致性检查用：分量记账的节点数。 */
    int componentSize(int compId) {
        return compSize[compId];
    }

    /** 内部一致性检查用：分量成员表的长度。 */
    int memberCount(int compId) {
        return members.get(compId).size();
    }

    /** 内部一致性检查用：该边是否被标记为树边。 */
    boolean isTreeEdge(int edgeId) {
        return access.edgeTree(edgeId);
    }

    /** 清空全部状态；用于 {@code SimpleGraph#clear()}。 */
    void reset() {
        Arrays.fill(comp, -1);
        Arrays.fill(sideGeneration, 0);
        Arrays.fill(side, (byte) 0);
        Arrays.fill(compSize, 0);
        Arrays.fill(free, false);
        members.clear();
        freeCompIds.clear();
        nextCompId = 0;
        generation = 1;
    }

    void onEdgeAdded(int edgeId, int u, int v) {
        int cu = comp[u];
        int cv = comp[v];
        if (cu == cv) {
            // 落在同一分量内的边形成环，不进入生成森林。
            return;
        }
        access.markTree(edgeId, true);
        merge(cu, cv);
    }

    /**
     * 边已经从图的邻接表中移除之后调用。
     *
     * @param wasTree 移除前这条边是否为树边；由调用方在失效前捕获
     */
    void onEdgeRemoved(int edgeId, int u, int v, boolean wasTree) {
        if (!wasTree) {
            return;
        }
        access.markTree(edgeId, false);
        if (u == v) {
            // 自环永远不会被标记成树边；真走到这里说明记账已经错了，
            // 此时只能把标记清掉，不能让下面的"分两侧"逻辑把节点误拆出去。
            return;
        }
        beginSearch();

        IntList smaller = findSmallerSide(u, v);
        byte smallerMark = side[smaller.get(0)];

        int replacement = findReplacementEdge(smaller, smallerMark);
        if (replacement >= 0) {
            access.markTree(replacement, true);
            return;
        }
        split(smaller, smallerMark);
    }

    // ------------------------------------------------------------------ 搜索

    /**
     * 从 {@code u} 与 {@code v} 各自出发，交替扩展一个节点，先耗尽的一侧即较小侧。
     */
    private IntList findSmallerSide(int u, int v) {
        IntList queueA = new IntList(4);
        IntList queueB = new IntList(4);

        side[u] = 1;
        sideGeneration[u] = generation;
        queueA.add(u);

        side[v] = 2;
        sideGeneration[v] = generation;
        queueB.add(v);

        int cursorA = 0;
        int cursorB = 0;

        while (true) {
            boolean doneA = cursorA >= queueA.size();
            boolean doneB = cursorB >= queueB.size();
            if (doneA || doneB) {
                if (doneA && doneB) {
                    return queueA.size() <= queueB.size() ? queueA : queueB;
                }
                return doneA ? queueA : queueB;
            }
            expand(queueA, cursorA++, (byte) 1);
            expand(queueB, cursorB++, (byte) 2);
        }
    }

    /** 扩展一个节点：把它所有"树边通向且本代未访问"的邻居加入队列。 */
    private void expand(IntList queue, int index, byte mark) {
        int node = queue.get(index);
        pushTreeNeighbors(access.outEdges(node), node, mark, queue);
        pushTreeNeighbors(access.inEdges(node), node, mark, queue);
    }

    private void pushTreeNeighbors(IntList edgeIds, int node, byte mark, IntList queue) {
        for (int i = 0; i < edgeIds.size(); i++) {
            int edgeId = edgeIds.get(i);
            if (!access.edgeAlive(edgeId) || !access.edgeTree(edgeId)) {
                continue;
            }
            int other = other(edgeId, node);
            if (other < 0 || isMarked(other)) {
                continue;
            }
            side[other] = mark;
            sideGeneration[other] = generation;
            queue.add(other);
        }
    }

    /** 在较小侧的节点上扫描非树边，找一条通向另一侧的边。 */
    private int findReplacementEdge(IntList smaller, byte mark) {
        for (int i = 0; i < smaller.size(); i++) {
            int node = smaller.get(i);
            int found = scanForReplacement(access.outEdges(node), node, mark);
            if (found >= 0) {
                return found;
            }
            found = scanForReplacement(access.inEdges(node), node, mark);
            if (found >= 0) {
                return found;
            }
        }
        return -1;
    }

    private int scanForReplacement(IntList edgeIds, int node, byte mark) {
        for (int i = 0; i < edgeIds.size(); i++) {
            int edgeId = edgeIds.get(i);
            if (!access.edgeAlive(edgeId) || access.edgeTree(edgeId)) {
                continue;
            }
            int other = other(edgeId, node);
            // 判据是"另一端不在小侧"，不能写"另一端被标记为另一侧"。
            // 交替扩展在较小侧耗尽时就停了，另一侧只探索了一部分，
            // 用标记判断会把"尚未访问到的另一侧节点"误判成"不在任何一侧"，
            // 从而漏掉真正的替换边。
            if (other >= 0 && !isInSide(other, mark)) {
                return edgeId;
            }
        }
        return -1;
    }

    // ------------------------------------------------------------------ 合并与分裂

    private void merge(int cu, int cv) {
        int keep = cu;
        int drop = cv;
        if (compSize[keep] < compSize[drop]) {
            keep = cv;
            drop = cu;
        }
        IntList dropMembers = members.get(drop);
        IntList keepMembers = members.get(keep);
        for (int i = 0; i < dropMembers.size(); i++) {
            comp[dropMembers.get(i)] = keep;
        }
        keepMembers.addAll(dropMembers);
        compSize[keep] += compSize[drop];
        compSize[drop] = 0;
        dropMembers.clear();
        releaseComponentId(drop);
    }

    private void split(IntList smaller, byte mark) {
        int oldComp = comp[smaller.get(0)];
        int newComp = newComponentId();
        IntList newMembers = members.get(newComp);
        for (int i = 0; i < smaller.size(); i++) {
            int slot = smaller.get(i);
            comp[slot] = newComp;
            compSize[newComp]++;
            compSize[oldComp]--;
        }

        IntList oldMembers = members.get(oldComp);
        IntList kept = new IntList(Math.max(4, oldMembers.size() - smaller.size()));
        for (int i = 0; i < oldMembers.size(); i++) {
            int slot = oldMembers.get(i);
            if (!isMarked(slot) || side[slot] != mark) {
                kept.add(slot);
            }
        }
        newMembers.addAll(smaller);
        members.set(oldComp, kept);
    }

    // ------------------------------------------------------------------ 辅助

    /** 给定边与其中一端，返回另一端；端点不匹配时返回 -1。 */
    private int other(int edgeId, int node) {
        int source = access.edgeSource(edgeId);
        int target = access.edgeTarget(edgeId);
        if (source == node) {
            return target;
        }
        if (target == node) {
            return source;
        }
        return -1;
    }

    /** 本代是否已经给该 slot 打过标记（任意一侧）。 */
    private boolean isMarked(int slot) {
        return sideGeneration[slot] == generation;
    }

    /** 本代该 slot 是否落在标记为 {@code mark} 的那一侧。 */
    private boolean isInSide(int slot, byte mark) {
        return sideGeneration[slot] == generation && side[slot] == mark;
    }

    /** 开启一代新的搜索：清空标记的代价被压成一次自增。 */
    private void beginSearch() {
        if (generation == Integer.MAX_VALUE) {
            Arrays.fill(sideGeneration, 0);
            generation = 1;
        } else {
            generation++;
        }
    }

    private int newComponentId() {
        int id;
        if (freeCompIds.isEmpty()) {
            id = nextCompId++;
            ensureCompCapacity(id + 1);
            ensureFreeCapacity(id + 1);
            compSize[id] = 0;
            free[id] = false;
            members.add(new IntList(4));
        } else {
            id = freeCompIds.removeLast();
            if (!free[id]) {
                throw new IllegalStateException("分量标识 " + id + " 不在空闲状态，内部记账被破坏");
            }
            free[id] = false;
            compSize[id] = 0;
            members.get(id).clear();
        }
        return id;
    }

    /** 释放一个分量标识；重复释放视为内部错误，直接抛出。 */
    private void releaseComponentId(int id) {
        if (free[id]) {
            throw new IllegalStateException("分量标识 " + id + " 被重复释放，内部记账被破坏");
        }
        free[id] = true;
        freeCompIds.add(id);
    }

    private void ensureFreeCapacity(int needed) {
        if (needed <= free.length) {
            return;
        }
        boolean[] next = new boolean[Math.max(needed, free.length == 0 ? 8 : free.length * 2)];
        System.arraycopy(free, 0, next, 0, free.length);
        free = next;
    }

    private void ensureCompCapacity(int needed) {
        if (needed <= compSize.length) {
            return;
        }
        int grown = Math.max(needed, compSize.length == 0 ? 8 : compSize.length * 2);
        int[] nextSize = new int[grown];
        System.arraycopy(compSize, 0, nextSize, 0, compSize.length);
        compSize = nextSize;
    }

    private void ensureSlotCapacity(int needed) {
        if (needed <= comp.length) {
            return;
        }
        int grown = Math.max(needed, comp.length == 0 ? 16 : comp.length * 2);
        int[] nextComp = new int[grown];
        java.util.Arrays.fill(nextComp, -1);
        byte[] nextSide = new byte[grown];
        int[] nextGeneration = new int[grown];
        System.arraycopy(comp, 0, nextComp, 0, comp.length);
        System.arraycopy(side, 0, nextSide, 0, side.length);
        System.arraycopy(sideGeneration, 0, nextGeneration, 0, sideGeneration.length);
        comp = nextComp;
        side = nextSide;
        sideGeneration = nextGeneration;
    }
}
