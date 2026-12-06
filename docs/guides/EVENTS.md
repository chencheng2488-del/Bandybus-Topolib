# Topolib 事件 API

> 状态：0.2.0-beta 起可用；事件同步派发，监听器异常被隔离。

## 1. 取总线

核心层：

```java
topology.events().subscribe(NodeRegisteredEvent.class, event -> {
    System.out.println("registered " + event.pos() + " / " + event.type().id());
});
```

Forge 层（服务端）：

```java
TopolibApi.events(serverLevel).subscribe(SettlementEvent.class, event -> {
    System.out.println("moved=" + event.moved() + ", networks=" + event.perNetwork());
});
```

## 2. 接口形状

```java
public interface EventBus {
    <E extends TopolibEvent> Subscription subscribe(Class<E> eventType,
                                                     Consumer<? super E> listener);

    interface Subscription extends AutoCloseable {
        @Override
        void close();
    }
}
```

- `subscribe(TopolibEvent.class, ...)` 会收到所有事件；
- `subscribe(NodeEvent.class, ...)` 会收到节点登记/注销；
- `close()` 幂等，关闭后不再收到事件。

## 3. 事件列表

| 事件 | 触发时机 | 字段 |
|---|---|---|
| `NodeRegisteredEvent` | 节点登记成功后 | `pos`、`type`、`owner`、`topologyVersion` |
| `NodeUnregisteredEvent` | 节点注销后 | 同上，值来自注销前快照 |
| `LinkChangedEvent` | 直接连接建立/断开后 | `from`、`to`、`connected`、`auto`、`topologyVersion` |
| `NetworkChangedEvent` | 网络创建/成员变化/移除 | `networkId`、`kind`（CREATED/UPDATED/REMOVED）、`members` 快照 |
| `SettlementEvent` | 一次 `settle()` 完成后 | `moved`、`lost`、`created`、`sourceCount`、`sinkCount`、`perNetwork` |

所有事件都是不可变快照；`members` / `perNetwork` 是只读副本。

## 4. 线程与异常规则

1. **只在服务端主线程派发**；
2. 事件在触发它的方法返回前同步派发；
3. 监听器抛 `RuntimeException`：记录 `java.util.logging` 警告，继续执行其他监听器，不中断原操作；
4. **监听器里不要直接改拓扑**（`register` / `connect` / `disconnect` / `settle`）；
   需要修改时调度到下一 tick，避免重入；
5. 订阅在拓扑实例生命周期内有效；服务器关闭时随实例丢弃。

## 5. 顺序说明

- `register`：先 `reconcile` 产生 `NetworkChangedEvent`，再发 `NodeRegisteredEvent`；
- `connect` / `disconnect`：先 `NetworkChangedEvent`，再 `LinkChangedEvent`；
- `unregister`：先网络变化，再 `NodeUnregisteredEvent`；
- `settle`：最后发 `SettlementEvent`。

不保证跨操作顺序，只保证单次操作内上述顺序。

## 6. 例子：统计每次结算

```java
EventBus.Subscription sub = TopolibApi.events(level)
        .subscribe(SettlementEvent.class, event -> {
            if (event.moved() > 0) {
                LOGGER.info("Topolib moved {} (lost {}, created {})",
                        event.moved(), event.lost(), event.created());
            }
        });

// 不需要时
sub.close();
```

## 7. 例子：网络创建后刷新客户端

```java
TopolibApi.events(level).subscribe(NetworkChangedEvent.class, event -> {
    if (event.kind() == NetworkChangedEvent.Kind.CREATED
            || event.kind() == NetworkChangedEvent.Kind.UPDATED) {
        refreshNetworkUi(event.networkId(), event.members());
    }
});
```

注意：网络事件是“有变化”，不是“每 tick”；不要在回调里做重 IO。

## 8. 兼容性

- 事件类型在 `topolib-api`，不依赖 Minecraft；
- `topolib-core` 提供总线实现；
- `topolib-forge` 只做服务端门面；
- 事件字段只增不改；新增事件类型不破坏旧监听器。
