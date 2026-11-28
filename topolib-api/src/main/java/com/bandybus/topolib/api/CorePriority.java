package com.bandybus.topolib.api;

/**
 * 网络本体（Owner Node）的计分规则。
 *
 * <p>一个连通分量里由谁来当"网络本体"（决定 owner 与默认名），由每个节点的分数决定：
 * 分数来自它的<b>有效角色</b>（规则推导出来的那些），再加上消费者在类型上声明的
 * {@link NodeType#coreScoreDelta() 调整值}。</p>
 *
 * <p>分成三档，分数只是档内排序；跨档由阈值决定：</p>
 * <ul>
 *   <li>{@code ≥ 1000}：强源（创造源）；</li>
 *   <li>{@code ≥ 300}：相对强源（只出不进）；</li>
 *   <li>{@code ≥ 100}：收集端（降级目标）；</li>
 *   <li>{@code < 100}：不可当本体。</li>
 * </ul>
 *
 * <p>排序：分数高者优先；同分按位置字典序（维度 → X → Y → Z → 类型 id），保证读档/重启确定。</p>
 */
public final class CorePriority {

    /** 分数达到该值才算"可当本体"。 */
    public static final int ELIGIBLE = 100;
    public static final int STRONG = 1_000;
    public static final int SOURCE = 300;

    // ---- 角色权重（对有效角色求和） ----
    public static final int W_CREATIVE = 1_000;
    public static final int W_CONTROLLER = 700;
    public static final int W_OFFER = 300;
    public static final int W_ACCEPT = 200;
    public static final int W_WIRELESS_TX = 60;
    public static final int W_WIRELESS_RX = -260;
    public static final int W_RELAY = 80;
    public static final int W_STORE = 0;
    public static final int W_SCANNER = 0;

    /** 强制排除：无论角色如何都不可当本体（由类型上的 {@code notCore()} 使用）。 */
    public static final int NOT_CORE = Integer.MIN_VALUE;

    private CorePriority() {
    }

    /** 该类型的本体分数；{@link #NOT_CORE} 表示被显式排除。 */
    public static int scoreOf(NodeType type) {
        if (type == null || type.notCore()) {
            return NOT_CORE;
        }
        int score = type.coreScoreDelta();
        for (NodeRole role : type.roles()) {
            score += weightOf(role);
        }
        return score;
    }

    public static boolean eligible(NodeType type) {
        return scoreOf(type) >= ELIGIBLE;
    }

    public static int weightOf(NodeRole role) {
        switch (role) {
            case CREATIVE:
                return W_CREATIVE;
            case CONTROLLER:
                return W_CONTROLLER;
            case OFFER:
                return W_OFFER;
            case ACCEPT:
                return W_ACCEPT;
            case WIRELESS_TX:
                return W_WIRELESS_TX;
            case WIRELESS_RX:
                return W_WIRELESS_RX;
            case RELAY:
                return W_RELAY;
            case STORE:
                return W_STORE;
            case SCANNER:
                return W_SCANNER;
            default:
                return 0;
        }
    }
}
