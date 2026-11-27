package com.bandybus.topolib.api;

/**
 * 自定义推送规则的实现。
 *
 * <p>返回值是<b>本 tick 实际推给端点的量</b>；与 {@link PushContext#withdraw(long)} 的累计
 * 之间可以差一个"损耗"（用 {@link PushContext#lost(long)} 报）。</p>
 */
public interface PushRule {

    long push(PushContext context);
}
