package com.bandybus.topolib.api;

import java.util.List;

/**
 * 自定义推送规则能看到的东西。
 *
 * <p>与 {@link PullContext} 对称：只能通过 {@link #withdraw(long)} 动网络缓冲，
 * 通过 {@link #lost(long)} 报告真实损耗。损耗要单列，否则"守恒"这条断言会把线损
 * 当成丢数据。</p>
 */
public interface PushContext {

    /** 本规则所属节点。 */
    NodePos self();

    /** 本 tick 允许推出去的量；{@code 0} 表示不限。 */
    long budget();

    /** 网络缓冲当前量。 */
    long bufferAmount();

    /** 可推送的出边邻居容器，按位置排序（确定性）。 */
    List<StorageRef> targets();

    /**
     * 从网络缓冲取出资源。
     *
     * @return 实际取出量（受缓冲余量与本 tick 预算限制）
     */
    long withdraw(long amount);

    /** 报告在途中真实消失的量（线损等）。 */
    void lost(long amount);
}
