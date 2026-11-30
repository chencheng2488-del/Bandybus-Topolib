# Topolib 代码审查与交接文档

> 审查对象：`d:/JavaYY/InfWh Transplant/libraries/Topolib`
> 审查提交：`9318b29`（代码审查基线；本文及配套说明文档不在该提交内）
> 审查日期：2026-11-30
> 审查性质：**只读静态审查**，没有修改任何源码、构建文件或资源
> 给下一个 Agent：先读完本文，再决定是否动手；不要直接大重构

---

## 0. TL;DR

**结论：不是典型屎山，工程质量中上；但有一个跨适配器的数据安全 P0，以及一个职责过于集中的核心类。**

优先级从高到低：

1. **P0**：七个服务器适配器在读档异常后仍有后续保存路径，可能用空/半载入状态覆盖原存档。
2. **P1**：`Topology.java` 约 3,054 行，同时负责注册、连边、扫描、结算、诊断、持久化、网络协调、事件。
3. **P1**：`scan()` 没走 batch，自动连一条边就全量 `reconcile()` 一次；`settle()` 每 tick 反复排序/全表扫描。
4. **P1**：`collect()` 用模拟抽取量而不是实际抽取量计算入缓冲，存在守恒漏洞。
5. **P2**：`TopologySettings` 多数 `withX()` 会静默丢失 `uniqueStrongSource`。
6. **P2**：当前 CI 已覆盖 1.12.2–1.21.1 的多个组合；问题是 `build.yml`/`ci.yml` 重复、README 矩阵落后。1.7.10/26.3 是尚未落地的远期兼容目标，不应与当前支持混写。
7. **P3**：文档漂移、静默 catch、`verifyCorePurity` 只查 import 行。

**API 已冻结不影响拆分**：冻结的是公开签名和公开类型，不是实现。把 `Topology` 保留为门面、把逻辑搬进包内私有协作类，可以做到源码和二进制兼容。

---

## 1. 审查范围与方法

### 1.1 范围

- 根构建：`settings.gradle`、`build.gradle`
- 核心模块：`topolib-graph`、`topolib-api`、`topolib-core`
- MC 适配：`topolib-mc-1.20.1`、`topolib-mc-1.21.1`
- 加载器：`topolib-forge-1.20.1`、`topolib-neoforge-1.21.1`、`topolib-fabric-1.20.1/1.21.1`
- 旧适配器：`topolib-adapter-forge-1.12.2/1.16.5/1.18.2/1.19.2`
- 七个服务器入口的读档异常处理与后续保存路径
- 测试与文档：`src/test`、README、DESIGN、API、USAGE、ADAPTERS、PORTING、SELFTEST

### 1.2 方法

1. 读构建脚本和模块依赖，确认分层是否真实存在。
2. 统计每个模块的 Java 文件数、行数、`@Test` 数量。
3. 检查 git 状态和最近提交，确认审查基线。
4. 搜索 TODO/FIXME、随机数、挂钟时间、线程、宽泛 catch。
5. 逐段阅读核心路径：注册、连边、扫描、结算、诊断、存/读档、网络协调。
6. 对照文档声明与实现，找出“文档说做了、代码没做”或“代码做了、文档没写”的差异。

### 1.3 量化基线

| 模块 | Java 文件 | 行数 |
|---|---:|---:|
| `topolib-graph` | 18 | 3,040 |
| `topolib-api` | 52 | 3,953 |
| `topolib-core` | 34 | 7,212 |
| `topolib-mc-1.20.1` | 7 | 929 |
| `topolib-mc-1.21.1` | 7 | 934 |
| `topolib-forge-1.20.1` | 20 | 3,102 |
| `topolib-neoforge-1.21.1` | 18 | 2,025 |
| `topolib-fabric-1.20.1` | 16 | 1,103 |
| `topolib-fabric-1.21.1` | 16 | 1,126 |
| `topolib-test-1.20.1` | 7 | 998 |
| 旧 Forge 适配器 1.12.2/1.16.5/1.18.2/1.19.2 | 25/18/8/7 | 2,215/1,540/643/544 |

- `Topology.java` 单文件 3,054 行（物理行数），占 `topolib-core` 相当比例；该值随源码变更而变化。
- 源码中按 `@Test` 注解统计约 **393** 处（README 写 357，可能统计的是测试方法、测试用例或其他口径；两者不能直接视为同一指标）。
- 没有 TODO/FIXME/HACK/XXX。
- 本次审查**没有运行测试**，只做静态阅读；下一步必须先跑基线测试。

---

## 2. 总体判断

### 2.1 为什么说“不是典型屎山”

- **分层是真的**：`graph/api/core` 纯 Java 8，零 Minecraft/加载器依赖；`topolib-mc` 才开始碰 MC；根构建有 `verifyCorePurity`。
- **测试是真的**：图、API、核心都有独立测试；核心测试能脱离游戏跑。
- **确定性是设计出来的**：遍历排序、无随机数、`NetworkReconciler` 是纯函数；不是碰巧稳定。
- **值类型是克制的**：`NodeType`、`NodeSettings` 等不可变，集合适配防御性拷贝。
- **异常隔离有意识**：`SimpleEventBus` 会隔离监听器异常，不会因为一个监听器坏了中断拓扑操作。
- **文档密度高**：README、DESIGN、API、USAGE、ADAPTERS、EVENTS、PORTING、SELFTEST、BENCHMARKS 都在，且不是空壳。

这些是“有设计的工程”的特征，不是“随手堆出来的屎山”。

### 2.2 为什么仍然危险

- 问题高度集中在 `Topology` 一个类：它不是乱，而是**什么都往里塞**。
- P0 是真正的数据安全问题，不是风格问题。
- 性能设计与文档不一致：文档说增量、tick 预算、休眠；实现是每 tick 全量扫描/排序。
- 适配器声明的远期兼容范围不能等同于当前支持承诺；本次 CI 实际覆盖 1.12.2–1.21.1 的若干组合。另有 `build.yml`/`ci.yml` 重复和 README 矩阵漂移。
- API 在 0.2.0-beta 就宣布冻结，而实现还有 P0/P1；冻结过早会让后续修正变别扭。

**一句话：现在是“可维护的单人工程”，再往上堆功能而不拆 `Topology`，半年后会变成真屎山。**

---

## 3. 必须保留的优点

接手后不要“重写一遍”来体现存在感。下面这些是资产：

1. **四层分层 + Java 8 字节码**：`graph` / `api` / `core` 强制 Java 8，为复用核心代码提供基础；这本身不能证明任一 MC 版本已受支持。不要为了新语法破坏它，也不要把 MC 类型塞进 core。
2. **纯函数协调器**：`NetworkReconciler` 是无状态纯函数，带独立测试；这是拆 `Topology` 的样板。
3. **确定性约定**：排序遍历、无 RNG、固定 seed 测试。任何新代码都要遵守。
4. **事件总线异常隔离**：`SimpleEventBus` 的 `try/catch` + 日志是对的，不要删。
5. **不可变值类型**：`NodeType`、`NodeSettings`、`EdgeAttrs` 等；不要引入可变公共字段。
6. **文档体系**：README/DESIGN/API/USAGE/ADAPTERS/PORTING/EVENTS。改行为要同步改文档。
7. **测试文化**：核心测试不依赖 Minecraft，跑得快；新增逻辑优先补纯 JVM 测试。

---

## 4. 问题清单

### P0：读档失败后自动保存会覆盖原档

**证据**

- 下列七个服务器入口均存在读档异常处理及后续周期/停止保存路径：Forge 1.20.1、Forge 1.16.5/1.18.2/1.19.2、Fabric 1.20.1/1.21.1、NeoForge 1.21.1。各实现的保存时机略有差异，应逐个核实，不能只修 Forge 1.20.1。
- `topolib-mc-1.20.1/src/main/java/com/bandybus/topolib/mc/storage/TopolibSavedData.java:34-52`
  - `save` 用当前 `payload` 覆盖；`payload(CompoundTag)` 直接替换并 `setDirty()`。

**为什么是问题**

`Topology.loadFrom` 会先重置状态、再逐步解析；异常发生时对象可能为空或只载入了一部分。若适配器捕获异常后继续运行，后续周期保存或停服保存就可能把原存档覆盖。这是数据丢失风险，不是“读档失败但可恢复”。

**建议动作**

1. 所有受影响的适配器都要有等价的 `loadFailed` 状态；读档失败后禁止周期保存和停服保存，并明确记录存档、异常及保护状态。
2. 更稳妥的结构是先解析到临时状态，完整成功后再替换正在使用的拓扑；若短期内不能做到，失败状态必须保持不可保存，直到人工恢复或明确重试成功。
3. 可选：保留原 payload 备份；若提供人工解锁入口，应要求明确的恢复动作，并避免服务器启动时自动清除保护状态。
4. 不要在捕获后静默继续并暗示“原文件未被覆盖”。

**验收**

- 对七个适配器分别验证高版本和中途损坏的存档：经过周期保存、停服保存后，原始 payload 仍受保护。
- 正常存档仍能读入并按间隔保存；失败后重试成功时，保护状态只在确认完整载入后解除。

---

### P1：`Topology` 职责过于集中

**证据**

- `topolib-core/src/main/java/com/bandybus/topolib/core/Topology.java`（审查基线为 3,054 个物理行；行数仅作规模提示）
  - 约 100 个方法，覆盖至少 8 类职责：
    1. 节点注册/注销/查询（`register`、`unregister`、`nodes`、`typeAt`…）
    2. 连边/断边/边属性/排除表（`connect`、`disconnect`、`excludeAuto`…）
    3. 自动扫描（`scan`、`scanOne`、`candidatesInBox`）
    4. 结算（`settle`、`collect`、`distribute`、自定义规则上下文）
    5. 诊断（`diagnose`、`orphanNodes`）
    6. 持久化（`saveTo`、`loadFrom` 及 20 多个辅助方法，约 550 行）
    7. 网络协调/本体选举（`reconcile`、`electCore`、`dropNetwork`…）
    8. 事件派发与批量变更
- 私有内部类：`NodeBufferStorage`、`CustomPullContext`、`CustomPushContext`、`EdgePlan`。

**为什么是问题**

- 任何一个改动（结算、存档、扫描）都要在同一个文件里动，回归面巨大。
- 测试只能通过 `Topology` 的公开入口覆盖内部逻辑，定位失败成本高。
- 新人/新 Agent 很难建立“哪些方法属于哪条链路”的心智模型。
- 这不是“长但 cohesive”，而是多个可独立演化的职责被绑死。

**建议动作**

保留 `Topology` 作为**门面**，把实现拆成同包私有协作类：

| 协作类 | 负责 | 粗略估计 |
|---|---|---:|
| `TopologyPersistence` | `saveTo`/`loadFrom`/字段读写/孤儿保留 | ~550 |
| `SettlementEngine` | `settle`/`collect`/`distribute`/自定义规则 | ~700 |
| `AutoScanner` | `scan`/`scanOne`/`candidatesInBox` | ~160 |
| `TopologyDiagnostics` | `diagnose`/孤立节点/断端点统计 | ~150 |
| `NodeRegistry` | `states`/`nodeBuffers`/注册/注销/owner 限制 | ~250 |
| `LinkManager` | `connect`/`disconnect`/排除表/边属性 | ~300 |
| `NetworkCoordinator` | `reconcile`/本体选举/成员快照 | ~250 |

约束：

- `Topology` 的 public 构造器和 public 方法签名**一个都不改**。
- 新协作类全部 `package-private`，不进入公开 API。
- 测试已经在 `com.bandybus.topolib.core` 包内，可以直接测协作类。
- `NodeBufferStorage` 等私有内部类可以一起搬，不影响外部。
- `NetworkReconciler` 已经是包内纯函数，继续保留。

**验收**

- 保持 `Topology` 作为兼容门面；按职责拆分后，主类应明显缩小并只保留公共入口与必要协调。不要把“300 行”当作质量门槛，拆分边界和耦合情况比行数更重要。
- `Topology` 的 public 方法列表与拆分前完全一致（可用 `javap` 对比）。
- 全量测试通过；新增协作类的包内单测。
- 不新增任何 public 类型。

---

### P1：`scan()` 没走 batch，自动连一条边就全量协调一次

**证据**

- `Topology.java:1015-1044`：`scan()` 遍历扫描器，调用 `scanOne`。
- `Topology.java:1079-1094`：`scanOne` 对每个候选调用 `connectInternal(scanner, target, true)`。
- `Topology.java:588-593`：`connectInternal` 只有在 `batchDepth > 0` 时才延迟协调；否则立即 `reconcile()`。
- `scan()` 没有 `beginBatch()` / `endBatch()`。

**后果**

一次扫描最多 64 条自动边（`MAX_AUTO_LINKS_PER_SCAN`），就是最多 64 次 `reconcile()`。每次 `reconcile()` 都会：

- `snapshotNetworkMembers()`：对每个网络调用 `nodesOfNetwork()`，而 `nodesOfNetwork()` 每次都 `sortedStates()` 排序；
- `activeComponents(sortedStates())`：再排序 + 并查集；
- `fireNetworkChanges()`：再次 `snapshotNetworkMembers()`。

节点数和网络数一上来，扫描会成为主线程尖峰。文档说“扫描比结算贵得多”，实现却在扫描里做最贵的全量协调。

**建议动作**

1. 把整个 `scan()` 包进 `beginBatch()` / `endBatch()`，让所有自动连接只协调一次。
2. 注意事件语义：`endBatch()` 会把 `PendingLink` 统一按 `connected=true` 派发；被回收的自动边是在 `scan` 里单独 `fire(..., false, true, ...)` 的，不要重复。
3. 如果担心 `endBatch` 的事件顺序，先加测试锁定现有事件序列，再改。
4. 更彻底的做法：给扫描一个专用的“结构变更批次”，只抑制 `reconcile`，不改变事件派发顺序。

**验收**

- 新增计数测试：一次扫描建立 N 条自动边，`reconcile` 只调用 1 次（可通过包内计数器或测试替身验证）。
- 现有 `ScanTest` 全绿。
- 事件测试：手动边、自动边、自动回收的事件顺序不变。

---

### P1：`settle()` 每 tick 全量排序/扫描，没有 tick 预算

**证据**

- `TopolibServer.java:111-136`：每 tick 调用 `state.topology.settle()`。
- `Topology.java:1176-1256`：
  - `sortedNetworkIds()` 排序；
  - 每个网络 `nodesOfNetwork(id)`，而 `nodesOfNetwork()` 在 `:2998-3008` 每次 `sortedStates()`；
  - `settle()` 里再次 `activeComponents(sortedStates())`（`:1227`）；
  - 每个网络 `countByDirection(members, ...)`（`:1217-1218`）。
- `sortedStates()` 在 `:2986-2990` 每次分配 + 排序。

**后果**

每 tick 的成本与“网络数 × 节点数”相关，且包含重复排序。对于大网络，这是稳定 CPU 开销，不是偶发尖峰。设计文档提到的“tick 预算/休眠/脏标记”在当前 `settle` 路径里没有体现。

**建议动作**

1. 在 `Topology` 内缓存 `sortedStates`，在注册/注销/设置变更时失效；不要在每次查询时排序。
2. `settle()` 先构建一次 `Map<NetworkId, List<NodePos>>`（或按 assignment 分桶），不要每个网络全表扫。
3. 不要只凭 `states`、`edges`、`assignment` 未变化就跳过结算：外部存储的库存可在拓扑不变时变化，现有接口也没有存储变更通知。只有把库存、规则和配置变化纳入失效条件后，才适合用 dirty 标志跳过结算。
4. 可选：按配置做 tick 预算/分帧，但要先定义公平性和报告语义，再用基准验证收益。
5. 不要在没有基准的情况下引入复杂调度器。

**验收**

- 加一个 1,000 节点 / 100 网络的基准（`BenchmarkMain` 已有基础），记录改前/改后 `settle` 时间。
- 行为测试全绿；`TransferReport` 数值不变。

---

### P1：`collect()` 的守恒漏洞

**证据**

- `Topology.java:1368-1384`：

```text
long real = storage.extract(want, true);   // 模拟
want = min(want, real);
long loss = lossOf(want, ...);
long arrived = want - loss;
long got = storage.extract(want, false);   // 实际
long inserted = own.insert(arrived, false);
```

- `arrived` 用的是模拟后的 `want`，不是实际抽到的 `got`。
- `got` 只做了越界检查，没有参与 `arrived` 计算。
- `own.insert(arrived - inserted)` 和 `storage.insert(...)` 的返回值也被忽略。

**后果**

当前 `ResourceStorage` 文档只对模拟插入承诺“同一 tick 内紧接着实际插入应接受相同数量”；它没有承诺模拟抽取和实际抽取相等。因而抽取返回值可能小于模拟值，`collect()` 必须以实际 `got` 计算到达量。若按模拟量入缓冲，就可能凭空增加 `want - got`。此外，退款/插入返回值未被完整处理，也是守恒风险的一部分。

**建议动作**

1. 用实际 `got` 计算：

```text
long got = storage.extract(want, false);
if (got <= 0) continue;
long loss = lossOf(got, plan.lossBasisPoints);
long arrived = got - loss;
```

2. 检查所有 `insert` 的返回值；退款失败时按 API 语义计入报告或记录可追踪错误，不能静默丢。
3. 审计 `distribute()` 的 `taken`/`got` 组合：理论上 `NodeBufferStorage.extract` 会精确返回，但退款逻辑仍建议用 `min(arrived, taken)` 防御。
4. 审计 `collectWithRules` / `distributeWithRules` 是否有同样的模拟/实际混用。

**验收**

- 新增 `LyingStorage` 测试：`extract(want, true)` 返回 10，`extract(want, false)` 返回 5；断言总资源守恒（外部减少 = 缓冲增加 + 损耗）。
- 新增退款失败测试：目标容器实际只接受一半，断言多出来的部分回到源或计入 `lost`。
- `StrictConservationTest` 保持全绿。

---

### P2：`TopologySettings.withX()` 会丢 `uniqueStrongSource`

**证据**

- `topolib-core/src/main/java/com/bandybus/topolib/core/TopologySettings.java:147-185`
  - `withDefaultTransferRate`
  - `withNetworkCapacity`
  - `withMaxNodesPerNetwork`
  - `withMaxNodesPerPlayer`
  - `withAllowCreativeStorage`
  - `withEnabled`
  - 以上都调用 7 参数构造器（`:54-63`），该构造器把 `uniqueStrongSource` 设为 `false`。
  - 只有 `withDefaultEdgeAttrs`（`:177-180`）和 `withUniqueStrongSource`（`:182-185`）保留该字段。

**为什么是问题**

当前 `TopolibConfig.settings()` 最后才调用 `withUniqueStrongSource`（`:83-91`），所以配置路径没炸。但公开 API 的使用者如果写：

```java
settings.withUniqueStrongSource(true).withEnabled(false)
```

`uniqueStrongSource` 会被静默重置为 `false`。这是典型的“复制粘贴 with 方法”留下的坑。

**建议动作**

- 所有 `withX` 统一走 8 参数构造器，把当前 `uniqueStrongSource` 原样传下去。
- 增加链式调用测试：`.withUniqueStrongSource(true).withEnabled(false)` 后仍为 `true`。
- 不需要改公开签名，属于行为修复。

---

### P2：多版本 CI 覆盖较广；剩下的是 workflow 重复和状态对齐

**证据**

- `ADAPTERS.md` 将 1.7.10 和 26.x 列为尚未开始的方向；1.6.4 也未开始。Java 8 字节码为共享核心提供条件，但不能替代对应适配器和构建验证。应把这些标为长期兼容愿景，除非项目明确把它们纳入当前发布承诺。
- `.github/workflows/ci.yml` 有 core、forge-1-20-1、neoforge-1-21-1、forge-1-12-2、forge-1-16-5、forge-1-18-2、forge-1-19-2、fabric-1-21-1、fabric-1-20-1 共 9 个 job；1.16.5/1.18.2/1.19.2/Fabric/Neo 还跑服务端 selftest；1.12.2 只做可复现构建（注释解释了 selftest NPE）。
- `topolib-adapter-forge-1.12.2/1.16.5/1.18.2/1.19.2` 是独立 Gradle 工程，各自有 wrapper；它们不在根 `settings.gradle`，但在 `ci.yml` 的独立 job 中构建。
- `build.yml` 与 `ci.yml` 都在 push/PR 到 main 时触发；`build.yml` 重复执行 core test + purity + forge 1.20.1 build。
- 1.18.2 用 sourceSet 拼接 1.20.1 的 `topolib-mc`，只排除两个文件；CI 目前能编译/自测，但这是靠测试锁住的兼容，不是结构上的隔离。
- README 兼容矩阵还写 1.20.1 Forge “规划中”（`README.md:156-164`），但正文又说已实现（`:99-106`、英文 `:189`）。

**为什么是问题**

多版本覆盖不是负债；当前 CI 也已经覆盖 1.12.2–1.21.1 的大部分组合，这点要肯定。剩下的风险是：

- `build.yml` 和 `ci.yml` 重复，浪费 CI 时间，也容易在改 Java 版本/命令时只改一个、另一个漂移。
- 若决定承诺 1.7.10 或 26.x，应先补最小 adapter 和编译证明；在承诺之前，它们属于路线图，不是当前 CI 缺陷。
- 1.18.2 的 sourceSet 拼接现在被 CI 保护，但版本差异一旦扩大（SavedData、NBT、Dimension API）仍可能断；它的可维护性依赖“共享源集 + 版本 shim”的纪律。
- README 矩阵落后于 CI，会让消费者误判支持状态。

**建议动作**

1. **先确认 required checks**：若要收敛 workflow，先检查分支保护引用的 status check 名称，再决定保留、改名或合并，避免无意移除合并门禁。
2. **明确版本状态**：README/ADAPTERS 区分已实现并验证、仅编译、selftest 覆盖和计划中；1.7.10/26.x 是否补骨架取决于是否确认为发布承诺。
3. **把 1.18.2 的拼接正式化**：在 `ADAPTERS.md` 写清“共享 `topolib-mc-1.20.1` 源集 + exclude + shim”的规则；如果差异继续扩大，再拆 `topolib-mc-1.18.2`。
4. **README 矩阵对齐 CI**：区分全量测试、编译/selftest 和计划中，并写清 1.12.2 仅构建的原因。
5. **给 CI 加路径过滤**（可选）：只改某个 adapter 时不必跑所有 job；但不要过滤掉 core 相关变更。
6. 不要删除旧适配器；若版本不再支持，应通过明确的兼容政策和发布说明处理。

---

### P2：静默 catch 会掩盖数据/UI 问题

**证据**

- `Topology.java:2409-2414`：`readFilter` 抛 `RuntimeException` 时直接回落 `NodeFilterSpec.EMPTY`，没有日志。
- `topolib-fabric-1.21.1/.../FabricEndpointScreen.java:43`、`topolib-neoforge-1.21.1/.../TopolibEndpointScreen.java:50`：`catch (RuntimeException ignored)`。
- `Topology.java:2723/2740/2762/2779`：保存/复制未知字段时的 catch 也需要确认是否有日志。

**为什么是问题**

过滤规则坏掉不是“没有过滤”这么简单：它可能让原本被禁止的连接/资源通过。静默回落是行为改变，必须至少 WARN 日志，最好保留原始字段以便下次保存回写。

**建议动作**

- `readFilter` 失败：WARN 日志带节点位置、异常；确认是否能保留原始字段或标记该节点数据不可改写，避免规范化成空过滤器后在下次保存时静默丢失原内容。
- UI catch：至少 `LOGGER.debug`，不要把异常完全吞掉。
- 给“坏过滤器存档”加一个读档测试。

---

### P3：`verifyCorePurity` 有绕过空间

**证据**

- 根 `build.gradle:47-92` 只扫描 `src/main/java` 中以 `import ` 开头的行。
- 不检查全限定名（`net.minecraft.core.BlockPos` 直接写在代码里）、注解、`build.gradle` 依赖、资源文件。

**建议动作**

- 至少把扫描范围扩到“整行包含 `net.minecraft.` / `net.minecraftforge.` / `net.fabricmc.`”，而不只是 import。
- 给 `topolib-api` / `graph` / `core` 加依赖白名单检查。
- 这不是紧急问题，但既然把纯度当不变量，检查就应该闭合。

### P3：远程仓库总体不乱，主要是收纳问题

**好的部分**

- 远程 `origin/main` 与本地 `9318b29` 一致；129 个提交、单一 `main` 分支、5 个版本 tag（alpha.1–alpha.4、beta.0），提交信息是 `feat/fix/docs/test` 风格。
- `.gitignore` 覆盖 `.gradle/`、`build/`、`run/`、`logs/`、`libs/` 等；`git ls-files` 里没有构建产物、运行目录或世界存档。
- `LICENSE`、`NOTICE` 存在；README 链接的 license 不是空指向。
- `ci.yml` 覆盖 core + 1.12.2/1.16.5/1.18.2/1.19.2 Forge + 1.20.1 Forge + 1.21.1 NeoForge + Fabric 1.20.1/1.21.1，多数还跑服务端 selftest。
- 没有大量历史分支/合并垃圾；源码审查基线是提交 `9318b29`。这份审查文档和配套说明文档是未跟踪的工作区文件，不应把它们误认为该提交中的内容。

**值得收的**

- `build.yml` 与 `ci.yml` 重复：同样在 push/PR 到 main 时跑 core test + purity + Forge 1.20.1 build；一个用 setup-java v5，一个用 v4，容易漂移。删除或改名之前要核对分支保护的 required check。
- README 兼容矩阵落后于 CI（1.20.1 Forge 还写“规划中”）。README 的 357 与源码约 393 处 `@Test` 可能采用不同统计口径；应选定并说明同一口径，必要时标注测试实际运行结果。
- `docs/gui-*.png` 6 张图约 580 KB 在 Git 里；不算大，但后续截图变多会膨胀，可以考虑 release assets 或 LFS。
- 5 个 adapter 各自带 `gradle-wrapper.jar`（约 224 KB）；这是旧 Gradle 不兼容的合理代价，但应在 ADAPTERS 里写明“不要共用根 wrapper”。
- `.github/release-notes-alpha1.md` 只有 alpha.1；alpha.2–beta.0 的 tag 没有对应 release notes。建议用 GitHub Releases 补齐。
- 没有 issue/PR 模板、CONTRIBUTING；单人项目可以没有，但公开库建议至少有一个 issue 模板。

**判断**

远程仓库**不属于“很乱”**：布局清楚、产物没入库、CI 覆盖广、提交历史干净。它的问题是“收纳/同步”级别，不是“仓库变成垃圾场”。真正会拖后腿的仍然是 `Topology` 结构，而不是 Git 仓库本身。

---

## 5. API 冻结下怎么拆

### 5.1 冻结的边界

冻结的是：

- `topolib-api` 的公开类型、公开方法签名、公开字段/常量；
- 消费者直接调用的门面方法（`Topology` 的 public 构造器和 public 方法）；
- 已发布的 `topolib-forge-1.20.1` 等产物中的公开类名/包名。

不冻结的是：

- 方法体；
- private 字段；
- 包内私有类；
- 测试；
- 日志、注释、内部缓存。

补充：多版本兼容方向意味着 `topolib-api` 的纯度比普通库更重要——公开签名一旦沾上 MC 类型，就会限制核心在不同适配器之间复用。是否支持 1.7.10–26.x 仍需由对应适配器和实际验证确认。

### 5.2 拆分原则

1. `Topology` 保持 `public final class com.bandybus.topolib.core.Topology`。
2. 构造器签名不变：`Topology(NodeTypes, ConnectPolicy, WorldAccess, TopologySettings)`。
3. 所有 public 方法签名不变；方法体改为委托。
4. 新协作类全部 `package-private`，放在 `com.bandybus.topolib.core`。
5. 不新增 public 类型；如果测试需要访问，测试本来就在同包。
6. 不删除 public 方法，不换包名，不改方法参数顺序。
7. 私有内部类可以搬走；它们不是公开 API。

### 5.3 推荐拆分顺序

1. **持久化**：`TopologyPersistence`。边界最清楚，和结算/扫描耦合最少；先拆它，风险最低。
2. **自动扫描**：`AutoScanner`。顺手修 `scan` 的 batch 问题。
3. **结算**：`SettlementEngine`。最核心，必须在测试保护下拆；拆完再修守恒。
4. **诊断**：`TopologyDiagnostics`。依赖面小，最后拆。
5. **注册/连边/网络协调**：可以后续再拆；不要第一刀就动。

每一刀都保持：

- public 方法列表不变；
- 全量测试通过；
- 行为不变（除非是明确的 bug fix）；
- 单独 commit，便于回滚。

---

## 6. 分阶段执行计划

### Phase 0：止血（只修 P0，不改 API）

- [ ] 加 `loadFailed` 标志，读档失败后禁止自动保存/关闭保存。
- [ ] 加回归测试：坏存档等待超过保存间隔，原文件不变。
- [ ] 日志写清楚存档名、异常、已禁止保存。
- [ ] 不改任何公开签名。

### Phase 1：基线测试与守恒测试

- [ ] 跑 `:topolib-graph:test :topolib-api:test :topolib-core:test`，记录基线。
- [ ] 新增 `LyingStorage` 守恒测试（先红后绿）。
- [ ] 新增 `scan` 协调次数测试（先红后绿）。
- [ ] 新增 `TopologySettings` 链式调用测试（先红后绿）。

### Phase 2：拆持久化（门面兼容）

- [ ] 新建包内 `TopologyPersistence`。
- [ ] `Topology.saveTo/loadFrom` 改为委托。
- [ ] `javap` 对比 public 方法列表。
- [ ] 全量测试通过。

### Phase 3：修扫描与结算性能

- [ ] `scan()` 包 batch，确保只协调一次。
- [ ] 缓存 `sortedStates`，按 assignment 分桶。
- [ ] 加 1,000 节点基准，记录改前/改后。
- [ ] 行为测试全绿。

### Phase 4：修守恒与配置

- [ ] `collect()` 用实际 `got` 计算 `arrived`。
- [ ] 检查退款返回值，必要时计 `lost`/日志。
- [ ] 修 `TopologySettings.withX` 丢字段。
- [ ] 审计自定义规则路径。

### Phase 5：收尾

- [ ] 拆 `AutoScanner`、`SettlementEngine`、`TopologyDiagnostics`。
- [ ] 更新 README 兼容矩阵、测试数量、API 冻结说明。
- [ ] 核对 required checks 后收敛重复 workflow；README/ADAPTERS 矩阵对齐 CI。若确认承诺 1.7.10/26.x，再补 adapter 骨架与编译 job。
- [ ] 修静默 catch 和 `verifyCorePurity`。

---

## 7. 明确不要做

- **不要**大爆炸重写 `Topology`。按协作类一刀一刀拆。
- **不要**改 `Topology` 的 public 签名、包名、构造器。
- **不要**把新协作类暴露成 public API；除非明确决定升 minor 并写迁移说明。
- **不要**为了通过测试而放宽/删除守恒断言。
- **不要**把 `loadFailed` 的自动保存“修”成覆盖后备份；原文件必须先保住。
- **不要**在没有基准的情况下引入线程池/异步结算；这个库明确是服务端主线程模型。
- **不要**删除旧适配器；多版本覆盖是目标，现有 CI 已覆盖大部分组合。
- **不要**只改 README 的“规划中”而不管实际构建；文档和 CI 要一起对齐。

---

## 8. 验证命令

根工程（1.20.1 Forge / 1.21.1 NeoForge / Fabric）：

```bash
./gradlew :topolib-graph:test :topolib-api:test :topolib-core:test
./gradlew verifyCorePurity
./gradlew build
```

只跑核心（最快）：

```bash
./gradlew :topolib-graph:test :topolib-api:test :topolib-core:test
```

旧适配器（独立工程，需要对应 JDK/Gradle）：

```bash
# 1.12.2：JDK 8 + ForgeGradle 3 + Gradle 4.9
# 1.16.5：JDK 8/11 + ForgeGradle 5
# 1.18.2 / 1.19.2：JDK 17 + ModDevGradle legacyforge
```

每次改动前先 `git status`，确认工作树干净；每次改动后跑核心测试 + `verifyCorePurity`。

---

## 9. 关键文件索引

| 主题 | 文件 |
|---|---|
| 读档失败/自动保存 | `topolib-forge-1.20.1/src/main/java/com/bandybus/topolib/forge/TopolibServer.java:92-149` |
| 存档负载覆盖 | `topolib-mc-1.20.1/src/main/java/com/bandybus/topolib/mc/storage/TopolibSavedData.java:34-52` |
| God class | `topolib-core/src/main/java/com/bandybus/topolib/core/Topology.java` |
| 扫描 | `Topology.java:1015-1097` |
| 结算 | `Topology.java:1176-1256` |
| 收集/守恒 | `Topology.java:1264-1402` |
| 分发 | `Topology.java:1404-1534` |
| 持久化 | `Topology.java:2245-2793` |
| 网络协调 | `Topology.java:2796-2888` |
| 配置丢字段 | `topolib-core/src/main/java/com/bandybus/topolib/core/TopologySettings.java:147-185` |
| 事件总线 | `topolib-core/src/main/java/com/bandybus/topolib/core/SimpleEventBus.java` |
| 纯函数协调器 | `topolib-core/src/main/java/com/bandybus/topolib/core/NetworkReconciler.java` |
| 1.18.2 sourceSet 拼接 | `topolib-adapter-forge-1.18.2/build.gradle:32-45` |
| 兼容矩阵漂移 | `README.md:99-106`、`README.md:156-164`、`README.md:189` |

---

## 10. 交接结论

这不是一个需要推倒重来的项目。它已经有清晰的分层、真实的测试和成体系的文档；当前主要风险是 `Topology` 的职责膨胀、跨适配器的数据安全 P0，以及 CI/README 的状态同步。1.7.10/26.x 是否进入实施范围，应先由项目确定兼容承诺。

接手顺序建议：

1. **先修 P0**，不要先重构。
2. **再补测试**，尤其是坏存档、守恒、扫描批处理。
3. **然后按门面模式拆 `Topology`**，从持久化开始。
4. **最后收敛多版本 CI 与文档矩阵**：先核对 required checks，再决定如何合并重复 workflow；明确当前支持与远期目标，再按已确认的范围补版本骨架。

在 API 冻结的前提下，以上全部可以做到不破坏公开签名。真正需要避免的不是“拆”，而是“边拆边改 API、边加新功能”。
