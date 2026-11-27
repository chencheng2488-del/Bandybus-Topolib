package com.bandybus.topolib.api;

import java.util.List;

/**
 * 自定义拉取规则的实现。
 *
 * <p>引擎在"收集"阶段调用它。返回值是<b>本 tick 实际拉进的量</b>（应与
 * {@link PullContext#deposit(long)} 的累计一致）；返回值用于报告，不作为账本——
 * 账本以缓冲的实际变化为准。</p>
 */
public interface PullRule {

    long pull(PullContext context);
}
