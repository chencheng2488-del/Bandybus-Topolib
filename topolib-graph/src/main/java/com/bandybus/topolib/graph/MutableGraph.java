package com.bandybus.topolib.graph;

/**
 * 可变图。
 *
 * <p><b>批量约定：</b>{@link #beginBatch()} 与 {@link #endBatch()} 必须成对调用，可以嵌套。
 * 批量区间内所有结构变更都会正确生效（连通性、邻接关系立即更新），但
 * 监听器事件被合并到 {@code endBatch()} 时一次性发出，版本号也只加一次。
 * 这样"一次玩家点击引发的多步变更"只会对外表现为一次更新。</p>
 *
 * <p><b>异常约定：</b>{@code endBatch()} 多于 {@code beginBatch()} 时抛出
 * {@link IllegalStateException}。批量区间内抛出异常不会自动回滚，调用方需要自行恢复到一致状态。</p>
 *
 * @param <N> 节点键类型
 */
public interface MutableGraph<N> extends GraphView<N> {

    /**
     * 加入节点。
     *
     * @return 该节点此前不存在时为 {@code true}
     */
    boolean addNode(N node);

    /**
     * 移除节点及其全部关联边。
     *
     * @return 该节点此前存在时为 {@code true}
     */
    boolean removeNode(N node);

    /**
     * 加入一条由 {@code from} 指向 {@code to} 的边。允许自环与多重边。
     *
     * @param attrs 边属性，不可为 {@code null}；需要默认值时传 {@link EdgeAttrs#DEFAULT}
     * @return 新建的边句柄
     * @throws java.util.NoSuchElementException 任一节点不存在
     */
    Edge<N> addEdge(N from, N to, EdgeAttrs attrs);

    /**
     * 移除一条边。
     *
     * @return 该边此前存活时为 {@code true}；句柄已失效或与图中记录不符时返回 {@code false}
     */
    boolean removeEdge(Edge<N> edge);

    /** 该边句柄是否仍对应图中一条存活边。 */
    boolean containsEdge(Edge<N> edge);

    /** 清空图，保留监听器与批量状态之外的一切计数归零。 */
    void clear();

    /** 注册监听器；重复注册同一实例会被忽略。 */
    void addListener(MutationListener<N> listener);

    /** 注销监听器。 */
    boolean removeListener(MutationListener<N> listener);

    /** 进入批量区间。 */
    void beginBatch();

    /**
     * 结束批量区间；最外层结束时统一发出事件并把版本号加一。
     *
     * @throws IllegalStateException 当前不在批量区间内
     */
    void endBatch();
}
