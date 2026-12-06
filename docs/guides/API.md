# Topolib 公共 API 清单

> 状态：1.0.0-rc.1 · **公共 API 冻结（2026-12-05）**
> 本文回答“哪些能依赖、哪些会变、冻结后怎么改”。使用教程见 [USAGE.md](./USAGE.md)，事件见 [EVENTS.md](./EVENTS.md)，性能见 [BENCHMARKS.md](./BENCHMARKS.md)。

---

## 1. 稳定性分级

| 级别 | 含义 | 1.0 后承诺 |
|---|---|---|
| **稳定** | 第三方可以依赖的公共契约 | 不破坏签名/语义；新增只能加法 |
| **实验** | 能用，但 1.0 前可能调整 | 变更会写进 changelog，不保证兼容 |
| **内部** | 实现细节 / 加载器胶水 | 不保证，不要依赖 |

---

## 2. 稳定 API（1.0 目标）

### 2.1 标识与值类型

| 类型 | 用途 |
|---|---|
| `NodePos` | 节点位置（维度 + 坐标），不可变、可比较 |
| `TypeId` | 节点类型标识（namespace:path） |
| `NetworkId` | 网络标识，稳定、可比较 |
| `Network` | 网络快照：id、owner、displayName、buffer、capacity |
| `ResourceKey` | 资源身份（如 `infwhat:mana`） |
| `StorageRef` | 外部容器引用与容量/存量快照 |
| `LocalizedText` | 无 MC 依赖的本地化文本载体 |

### 2.2 节点描述

| 类型 | 用途 |
|---|---|
| `NodeType` | 节点类型：角色、连接规则、默认设置、默认过滤器、资源 key |
| `NodeTypes` | 类型注册表；重复注册抛错 |
| `NodeRole` | `OFFER` / `ACCEPT` / `RELAY` / `WIRELESS_TX` / `WIRELESS_RX` / `AUTO_SCAN` / `STORAGE` / `CREATIVE` |
| `NodeRule` | 节点级规则 |
| `LinkRule` | 类型级连接规则（`inbound` / `outbound` / `both`） |
| `NodeSettings` | 单节点设置：开关、缓冲、范围、速率等 |
| `NodeFilter` / `Filters` | 连接过滤器与组合器 |
| `NodeFilterSpec` | 可持久化/可编辑的节点过滤规则（类型/资源/维度/owner 白黑名单） |

### 2.3 连接与结算

| 类型 | 用途 |
|---|---|
| `ConnectPolicy` | 把“类型对”翻译成方向计划 |
| `ConnectResult` | 连接结果，失败原因细分 |
| `ConnectDirection` | `A_TO_B` / `B_TO_A` |
| `Topology` | 图/网络/结算/扫描/存档的引擎入口 |
| `TransferReport` | 一次结算的 moved/lost/created/perNetwork |
| `NodeView` | 结算上下文中只读节点视图 |
| `PullContext` / `PullRule` | 自定义“拉取”规则上下文 |
| `PushContext` / `PushRule` | 自定义“推送”规则上下文 |
| `ResourceStorage` | 适配器实现的外部容器接口 |

### 2.3.1 多资源栈 API（1.0.0-rc.1 冻结）

| 类型 | 用途 |
|---|---|
| `ResourceStack` | 一次多资源栈：`key` + `variant` + `amount` |
| `StackStorage` | 多资源容器接口：`contents` / `insert` / `extract` / `valid` / `label` |
| `StackDirection` | 节点栈方向：`SOURCE` / `SINK` / `BOTH` |

`ResourceKey` / `ResourceStorage` 仍是单资源兼容层：

- 已有第三方只需要单资源时，继续实现 `ResourceStorage` 即可；
- 适配器可同时提供 `StackStorage`，由 `Topology.stackStorageAt` 暴露；
- `StackDirection` 只影响多资源栈结算，旧单资源路径语义不变。

### 2.4 事件

| 类型 | 用途 |
|---|---|
| `TopolibEvent` | 事件标记 + `topologyVersion()` |
| `EventBus` / `EventBus.Subscription` | 订阅/取消订阅 |
| `NodeEvent` | 节点事件公共字段 |
| `NodeRegisteredEvent` / `NodeUnregisteredEvent` | 节点登记/注销 |
| `LinkChangedEvent` | 直接连接建立/断开 |
| `NetworkChangedEvent` | 网络创建/成员变化/移除 |
| `SettlementEvent` | 一次结算汇总 |

### 2.5 Forge 接入门面

| 类型 | 用途 |
|---|---|
| `TopolibApi` | 注册类型、存储解析器、引擎参数、事件、bind/unbind、查询 |
| `NodeRegistration` | 链式注册节点类型 + 方块/解析器绑定 |
| `NodeBindings` | 类型/方块/方块实体解析与 `NodePos` 转换 |
| `TopolibApi.NodeTypeProvider` | 方块实体暴露自己的节点类型 |

---

## 3. 实验 API

| 类型 | 说明 |
|---|---|
| `DataView` / `MemoryDataView` | 通用键值视图；当前主要给存档层用，可能收窄 |
| `DataStore` | 存档读写抽象；加载器适配可依赖，但不是给普通模组的 |
| `WorldAccess` | 世界查询/容器访问抽象；测试和 MC 适配用 |
| `TopologySettings` | 引擎参数；字段可能随性能/玩法调整 |
| `Diagnostic` | 诊断条目；字段可能扩展 |
| `RegisterResult` | 登记失败原因；可能增加枚举值 |
| `DeclarativeConnectPolicy` | 默认策略实现；可继续使用，但不建议继承 |
| `CorePriority` | 选举权重；数值属于玩法调参，可能调整 |
| `Topology.batch(...)` | 批量结构操作，结束时只协调一次网络；批内不要读/结算 |

实验 API **可以用**，但升级时请读 changelog；不会在没有替代方案时直接删除。

---

## 4. 内部 API（不要依赖）

- `topolib-mc-1.20.1`：NBT、SavedData、世界访问的具体实现；
- `topolib-forge-1.20.1`：
  - `TopolibServer` / `TopolibMod` / `TopolibForgeEvents` / 配置 / 命令；
  - `client/*`、`menu/*`、`net/*`、`item/*`、`discovery/NodeDiscovery`；
- `topolib-core`：
  - `SimpleEventBus`、`NetworkReconciler`、`NodeState`、内部图/分配器；
  - `Topology` 的内部/包级方法不属于公共契约。
- 各版本适配器包：`topolib-forge-*`、`topolib-fabric-*`、`topolib-neoforge-*`、
  `topolib-adapter-forge-*` 中的 `TopolibApi` / `NodeBindings` / `ContainerDiscovery`
  / `FluidStackStorageView` / `CombinedStackStorage` / `TopolibServer` 等加载器胶水：
  随版本存在，**不承诺跨 MC 版本同签名**。

---

## 5. 线程与异常约定

- `Topology` 及所有事件：**服务端主线程**；
- 事件同步派发，监听器异常记录并隔离；
- 监听器不得直接修改拓扑；需要修改时调度到下一 tick；
- `Topology` 非线程安全，跨线程调用是未定义行为；
- 加载器适配层负责把 MC 事件切到主线程。

---

## 6. 兼容性策略

**冻结起点：`v1.0.0-rc.1`（2026-12-05）。**

`v0.2.0-beta.0` 起原有的稳定 API 保持兼容；`ResourceStack` / `StackStorage` /
`StackDirection` 以及 `Topology` 的栈方向方法从 `v1.0.0-rc.1` 起纳入稳定 API。

1. **稳定 API**：冻结后不做签名/语义破坏；新增事件类型、枚举值属于加法，但监听器要允许未知值；
2. **实验 API**：可以随 minor 调整，变更必须写进 changelog；
3. **内部 API**：随时改，不写迁移；
4. **弃用**：稳定 API 要删除时，至少保留一个 minor 的 `@Deprecated` 过渡；
5. 事件监听器：新增事件类型不破坏旧监听器；已有事件字段只增不改。

---

## 7. 冻结检查表

| 项 | 状态 |
|---|---|
| 事件 API | ✅ 已实现 + Ars 审计消费者 + 游戏内自测 |
| 过滤器持久化 + UI | ✅ 后端/界面/游戏内自测 + 自动截图；玩家实机流程通过 |
| API 清单（本文） | ✅ |
| 弃用策略 | ✅ 本文 §6 |
| 性能基准 | ✅ 5k batch 目标达标；10k 结算 p95 68 ms 已记录 |
| MC 集成测试 | ✅ `topolib-test-1.20.1` 无头自测 `failures=0` |
| 多资源栈 API | ✅ `ResourceStack` / `StackStorage` / `StackDirection` 纳入稳定 |
| 版本适配器边界 | ✅ 已标记为不跨 MC 版本稳定 |
| 两个消费者编译 | ✅ Ars 编译通过；Botania 未接事件 |
| 玩家实机 GUI/玩法验收 | ✅ 过滤入口、应用、拦截流程通过 |

**结论：公共 API 已于 2026-11-29 冻结。** 之后只接受 bugfix 和加法；实验 API 的调整不视为破坏冻结。
