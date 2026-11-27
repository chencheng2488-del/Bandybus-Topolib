package com.bandybus.topolib.api;

/**
 * 一次连接计划中的方向。
 *
 * <p>{@link #A_TO_B} 表示"从 plan 的第一个参数指向第二个"。
 * 用枚举而不是直接返回 {@code List<NodeType>}，是为了让调用方无法把"两个方向"
 * 误解成"两个独立连接"。</p>
 */
public enum ConnectDirection {

    /** 第一个节点指向第二个。 */
    A_TO_B,

    /** 第二个节点指向第一个。 */
    B_TO_A
}
