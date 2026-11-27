package com.bandybus.topolib.api;

/**
 * 节点在拓扑中扮演的角色。
 *
 * <p>库内不出现 {@code BEACON} / {@code ANCHOR} / {@code STORAGE} 这类具体枚举——
 * 那些是消费者注册 {@link NodeType} 时自己组合出来的。这里只保留"参与传输的方式"。</p>
 */
public enum NodeRole {

    /** 能向外供出资源。 */
    OFFER,

    /** 能接收资源。 */
    ACCEPT,

    /** 被动存储：可收可发，但不主动。 */
    STORE,

    /** 收到即转发。 */
    RELAY,

    /** 把资源写入无线缓冲。 */
    WIRELESS_TX,

    /** 从无线缓冲取出并输出。 */
    WIRELESS_RX,

    /** 决定网络归属、owner、权限。 */
    CONTROLLER,

    /** 主动按范围发现并连接目标。 */
    SCANNER,

    /**
     * 创造/无限源：网络里的"无中生有"提供者。
     *
     * <p>它不拉也不推——引擎在收集阶段直接按节点速率往网络缓冲里补资源（容量仍然受限），
     * 所以对网络来说它是"取之不尽的源"。是否允许这类节点由
     * {@code TopologySettings.allowCreativeStorage()} 决定。</p>
     */
    CREATIVE;

    /**
     * 该角色是否会主动向外推资源。
     *
     * <p>{@link #RELAY} 算"会推"：它的语义是"收到即转发"，所以两头都参与。
     * 只声明 {@code RELAY} 的节点（不额外声明 {@code OFFER}/{@code ACCEPT}）也会
     * 在结算的两阶段里各出现一次，这是 v0.1 里"中继"的实现方式。</p>
     */
    public boolean pushes() {
        return this == OFFER || this == WIRELESS_RX || this == RELAY;
    }

    /** 该角色是否会主动向内取资源（{@link #RELAY} 同 {@link #pushes()} 的理由）。 */
    public boolean pulls() {
        return this == ACCEPT || this == WIRELESS_TX || this == RELAY;
    }
}
