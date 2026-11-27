package com.bandybus.topolib.api;

/**
 * 一次连接尝试的结果。
 *
 * <p>刻意做成枚举而不是布尔：玩家需要知道"为什么连不上"，
 * 而 {@code false} 无法区分"类型不允许"和"被过滤器拒绝"。</p>
 */
public enum ConnectResult {

    /** 建立了至少一条新边。 */
    OK,

    /** 两个节点之间已经存在同样的边，什么都没变。 */
    ALREADY,

    /** 其中一个位置没有节点。 */
    INVALID_NODE,

    /** 两个节点的类型之间不允许直连。 */
    INVALID_PAIR,

    /** 起点与终点是同一个节点。 */
    SAME_NODE,

    /** 被节点过滤器拒绝。 */
    FILTERED,

    /** 两个节点承载的资源类型不同，不能进同一个网络。 */
    RESOURCE_MISMATCH,

    /** 两个节点不在同一维度。跨维度连接在 v0.1 明确不支持。 */
    DIMENSION_MISMATCH,

    /**
     * 合并后网络里会出现第二个无限源。
     *
     * <p>一个网络至多允许一个"强源"（{@link ResourceStorage#creative()}）。
     * 普通容器（弱源）不受此限制。</p>
     */
    STRONG_SOURCE_LIMIT,

    /** 网络节点数或边数达到上限。 */
    LIMIT_REACHED;

    public boolean isSuccess() {
        return this == OK || this == ALREADY;
    }
}
