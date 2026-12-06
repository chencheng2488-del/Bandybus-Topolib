package com.bandybus.topolib.graph;

/**
 * 1.6.4 兼容副本：Java 7 没有接口默认方法，所有回调显式声明为抽象方法。
 * 仅用于 1.6.4 构建，不替换主 graph 模块的源码。
 */
public interface MutationListener<N> {

    void onNodeAdded(N node);

    void onNodeRemoved(N node);

    void onEdgeAdded(Edge<N> edge);

    void onEdgeRemoved(Edge<N> edge);

    void onComponentsChanged(long version);

    void onCleared();
}
