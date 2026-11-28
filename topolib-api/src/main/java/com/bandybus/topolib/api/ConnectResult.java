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

    /**
     * 两个<b>各自已有网络</b>的网络都含无限源，尝试合并。
     *
     * <p>与 {@link #STRONG_SOURCE_LIMIT} 分开，是为了让链接器能告诉玩家
     * "这是合并两个已有强源的网络"，而不是笼统的"连不上"。</p>
     */
    STRONG_SOURCE_MERGE,

    /** 网络节点数或边数达到上限。 */
    LIMIT_REACHED,

    /**
     * 这条<b>自动</b>连接被玩家手动排除过，扫描不该再把它连回来。
     *
     * <p>只拦自动扫描；玩家手动连接不受影响，否则排除表会变成"永久封禁"。</p>
     */
    EXCLUDED,

    /** 引擎总开关关掉了（服务端配置），此时不做任何拓扑变更。 */
    DISABLED,

    /**
     * 涉及创造/无限源的连接被服务端配置禁止。
     *
     * <p>专用服务器默认允许，管理员可以关掉，避免"无限源免费供电"。</p>
     */
    CREATIVE_DISABLED;

    public boolean isSuccess() {
        return this == OK || this == ALREADY;
    }
}
