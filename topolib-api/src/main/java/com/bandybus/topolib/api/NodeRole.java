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
    SCANNER;

    /** 该角色是否会主动向外推资源。 */
    public boolean pushes() {
        return this == OFFER || this == WIRELESS_RX;
    }

    /** 该角色是否会主动向内取资源。 */
    public boolean pulls() {
        return this == ACCEPT || this == WIRELESS_TX;
    }
}
