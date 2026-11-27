package com.bandybus.topolib.api;

import java.util.List;

/**
 * 自定义拉取规则能看到的东西。
 *
 * <p><b>只能通过 {@link #deposit(long)} 改动网络缓冲</b>：这样引擎才能守住
 * "不与缓冲容量冲突、不超本 tick 预算"这两条底线。规则自己直接去改缓冲的实现是错的，
 * 也拿不到改的能力。</p>
 *
 * <p>邻居列表已经由引擎筛过：只保留已加载、容器有效、边启用的目标，
 * 规则不需要重复做这些检查（做了也不会错，只是浪费）。</p>
 */
public interface PullContext {

    /** 本规则所属节点。 */
    NodePos self();

    /** 本 tick 允许存入的量；{@code 0} 表示不限。 */
    long budget();

    /** 网络缓冲剩余空间。 */
    long bufferSpace();

    /** 网络缓冲当前量。 */
    long bufferAmount();

    /** 可拉取的入边邻居容器，按位置排序（确定性）。 */
    List<StorageRef> suppliers();

    /**
     * 把拉到的资源存入网络缓冲。
     *
     * @return 实际存入量（受缓冲空间与本 tick 预算限制）
     */
    long deposit(long amount);
}
