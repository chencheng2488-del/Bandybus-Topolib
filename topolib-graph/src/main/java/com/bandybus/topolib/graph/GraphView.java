package com.bandybus.topolib.graph;

import java.util.List;
import java.util.Set;

/**
 * 只读图视图。
 *
 * <p>算法层只应接受本接口，不应接受 {@link MutableGraph}，从而在类型上禁止算法修改图。</p>
 *
 * <p><b>节点存在性约定：</b>除 {@link #containsNode(Object)} 外，所有以节点为参数的方法都要求该节点
 * 存在于图中；节点不存在时抛出 {@link java.util.NoSuchElementException}。这条约定让"用错节点"
 * 立刻暴露，而不是静默返回空结果。</p>
 *
 * <p><b>迭代顺序：</b>所有返回集合/列表的方法都保证与插入顺序相关且在同一状态下稳定，
 * 不使用哈希顺序。确定性是设计不变量 I2 的一部分。</p>
 *
 * @param <N> 节点键类型；必须有稳定的 {@code equals} / {@code hashCode}
 */
public interface GraphView<N> {

    /** 当前节点数。 */
    int nodeCount();

    /** 当前存活的边数。 */
    int edgeCount();

    /** 节点是否存在。 */
    boolean containsNode(Object node);

    /** 所有节点，按加入顺序。 */
    Set<N> nodes();

    /** 出边指向的节点（不含自环产生的重复）。若无出边返回空列表。 */
    List<N> successors(N node);

    /** 指向该节点的边来源（不含自环产生的重复）。 */
    List<N> predecessors(N node);

    /** 出边与入边的并集。 */
    List<N> neighbors(N node);

    /** 出边条数（含多重边）。 */
    int outDegree(N node);

    /** 入边条数（含多重边）。 */
    int inDegree(N node);

    /** 从 {@code from} 指向 {@code to} 的全部存活边（多重边会返回多条）。 */
    List<Edge<N>> edgesBetween(N from, N to);

    /** 该节点的全部出边，按加入顺序。 */
    List<Edge<N>> outEdges(N node);

    /** 该节点的全部入边，按加入顺序。 */
    List<Edge<N>> inEdges(N node);

    /**
     * 连通分量标识。同一个无向连通分量内的两个节点返回相同的值；
     * 不同分量的值一定不同。
     *
     * <p>该值是不透明的：合并或拆分之后可能改变，调用方不应持久化它，
     * 应持久化节点本身。</p>
     */
    int componentId(N node);

    /**
     * 结构版本号。每次结构变更（增删节点、增删边）加一；
     * 批量区间内只加一次。
     */
    long version();

    /** 生成不可变快照。 */
    GraphSnapshot<N> snapshot();
}
