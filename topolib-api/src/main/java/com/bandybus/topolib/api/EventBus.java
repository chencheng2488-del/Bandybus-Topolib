package com.bandybus.topolib.api;

import java.util.function.Consumer;

/**
 * 拓扑事件总线。
 *
 * <p>通过 {@code topology.events()} 取得。订阅是同步的，监听器异常会被记录并隔离，
 * 不会中断触发事件的操作。</p>
 *
 * <pre>{@code
 * Subscription sub = topology.events().subscribe(SettlementEvent.class, event -> {
 *     System.out.println("moved=" + event.moved());
 * });
 * // 不再需要时
 * sub.close();
 * }</pre>
 */
public interface EventBus {

    /**
     * 订阅某个事件类型（包含其子类型）。
     *
     * @return 可关闭的订阅句柄；重复 close 安全
     */
    <E extends TopolibEvent> Subscription subscribe(Class<E> eventType, Consumer<? super E> listener);

    interface Subscription extends AutoCloseable {
        @Override
        void close();
    }
}
