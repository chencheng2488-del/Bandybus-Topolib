package com.bandybus.topolib.core;

/**
 * 一次节点登记的结果。
 *
 * <p>为什么不是布尔：登记失败有<b>多种</b>原因，而调用方对它们的处理完全不同——
 * "已登记"是正常的幂等结果，"类型没注册"是编程错误，"玩家上限"是该给玩家提示的玩法限制。
 * 压成一个 {@code false} 就只能靠猜。</p>
 */
public enum RegisterResult {

    /** 登记成功。 */
    OK,

    /** 该位置此前已经有节点，什么都没变。 */
    ALREADY,

    /** 节点类型没有注册过（消费者忘了在初始化阶段注册）。 */
    TYPE_NOT_REGISTERED,

    /** 该归属者的节点数已达上限（{@link TopologySettings#maxNodesPerPlayer()}）。 */
    PLAYER_LIMIT;

    public boolean isSuccess() {
        return this == OK || this == ALREADY;
    }
}
