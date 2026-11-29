package com.bandybus.topolib.core;

import com.bandybus.topolib.api.EventBus;
import com.bandybus.topolib.api.TopolibEvent;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/** 同步、线程安全、异常隔离的事件总线实现。 */
final class SimpleEventBus implements EventBus {

    private static final Logger LOGGER = Logger.getLogger("Topolib");

    private final CopyOnWriteArrayList<Listener<?>> listeners =
            new CopyOnWriteArrayList<Listener<?>>();

    @Override
    public <E extends TopolibEvent> Subscription subscribe(Class<E> eventType,
                                                          Consumer<? super E> listener) {
        if (eventType == null) {
            throw new NullPointerException("eventType 不能为 null");
        }
        if (listener == null) {
            throw new NullPointerException("listener 不能为 null");
        }
        Listener<E> entry = new Listener<E>(eventType, listener);
        listeners.add(entry);
        return new SubscriptionImpl(entry);
    }

    void publish(TopolibEvent event) {
        if (event == null) {
            return;
        }
        for (Listener<?> listener : listeners) {
            listener.acceptIfMatching(event);
        }
    }

    private final class SubscriptionImpl implements Subscription {
        private final Listener<?> listener;
        private volatile boolean closed;

        private SubscriptionImpl(Listener<?> listener) {
            this.listener = listener;
        }

        @Override
        public void close() {
            if (!closed) {
                closed = true;
                listeners.remove(listener);
            }
        }
    }

    private static final class Listener<E extends TopolibEvent> {
        private final Class<E> eventType;
        private final Consumer<? super E> consumer;

        private Listener(Class<E> eventType, Consumer<? super E> consumer) {
            this.eventType = eventType;
            this.consumer = consumer;
        }

        private void acceptIfMatching(TopolibEvent event) {
            if (!eventType.isInstance(event)) {
                return;
            }
            try {
                consumer.accept(eventType.cast(event));
            } catch (RuntimeException exception) {
                // 一个监听器坏了不能中断拓扑操作，也不能拖垮其他监听器。
                LOGGER.log(Level.WARNING,
                        "Topolib 事件监听器抛出异常，已隔离：" + eventType.getName(), exception);
            }
        }
    }
}
