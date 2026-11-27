package com.bandybus.topolib.graph;

/**
 * 图结构变更监听器。
 *
 * <p>所有方法都有空的默认实现，实现者只覆盖需要的那几个。</p>
 *
 * <p><b>调用约定：</b>事件在结构变更完成、图处于一致状态之后发出。
 * 批量区间内的事件会累积到 {@code endBatch()} 时按发生顺序一次性发出，
 * 因此监听器看到的是批量结束后的图状态，而不是中间态。</p>
 *
 * <p><b>异常约定：</b>监听器抛出的异常会传播给调用方，图本身不会因此回滚。
 * 监听器不应在回调里修改同一张图（会得到重组后的视图）。</p>
 *
 * @param <N> 节点键类型
 */
public interface MutationListener<N> {

    default void onNodeAdded(N node) {
    }

    default void onNodeRemoved(N node) {
    }

    default void onEdgeAdded(Edge<N> edge) {
    }

    default void onEdgeRemoved(Edge<N> edge) {
    }

    /** 连通分量在本轮变更后可能改变；携带当前版本号。 */
    default void onComponentsChanged(long version) {
    }

    /** {@link MutableGraph#clear()} 被调用。 */
    default void onCleared() {
    }
}
