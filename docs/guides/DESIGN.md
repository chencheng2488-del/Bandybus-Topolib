# BandyBus's Topolib 设计文档

> 版本：v2.1 · 2026-11-27
> 状态：**历史设计基线**；当前实现、版本矩阵与移植规则以 README / API / ADAPTERS / PORTING 为准。
> 替代：[BandyBus-Topolib方案.md](../../../docs/libs/topolib/design/BandyBus-Topolib方案.md)（v1，保留作对照）
> 位置说明：本文档随工程走，位于库自己的仓库根目录。工作区文档树里仍保留 v1。
> 首批消费者：Infinity What: Ars Nouveau Additions（1.20.1 Forge，未发布）、Infinity What: Botania Additions（1.20.1 Forge，已发布 6 个版本）

---

## 0. 一句话定位

**Topolib 是一套可分四层使用、核心完全脱离 Minecraft 的拓扑引擎。**

| 层 | 模块 | 依赖 | 能用来做什么 |
|---|---|---|---|
| 图内核 | `topolib-graph` | **零依赖**（纯 Java 8） | 任何"节点 + 边 + 连通性 + 分配"问题：电网、物流、铁路、任务依赖、数据流 |
| 拓扑语义 | `topolib-api` | **零依赖**（纯 Java 8） | 节点角色、连接策略、过滤、资源抽象、设置、事件 |
| 引擎 | `topolib-core` | **零依赖**（纯 Java 8） | 网络注册表、结算管线、自动扫描、诊断、Tick 调度 |
| 游戏适配 | `topolib-mc` + `topolib-forge/neoforge/fabric` + `topolib-client` | Minecraft / 加载器 | 方块实体绑定、存档、同步、GUI、渲染 |

**前三个模块不含一行 Minecraft 代码。** 这不是洁癖，是三条硬收益：

1. **能脱离游戏跑单元测试** —— 整个引擎在纯 JVM 里毫秒级验证，不需要启动游戏。
2. **一份代码跨全部 MC 版本** —— 从 1.7.10 到 26.x，核心不用改。
3. **换加载器不用重写** —— NeoForge / Fabric 只写适配层。

这套结构和 WorldEdit 的 `worldedit-core` + 平台 adapter 是同一个模型（见[第 18 节](#18-参考来源)），区别在于 Topolib 不操作方块和区块，**不需要碰 NMS**，所以能做得更彻底。

---

## 1. 为什么要重写

v1 是一份结构完整的方案，但有九类硬问题。此外本版在设计过程中还做了一次**自我修正**（第 10 条）。

| # | 问题 | 位置 | 后果 | 本版处理 |
|---|---|---|---|---|
| 1 | **API 里能不能用 Minecraft 类自相矛盾**：§14 接口写了 `Component` / `BlockState`，§15 又要求"不把 Minecraft 类放进 api" | v1 §14 / §15 | API 无法定稿 | 见第 4 节：api 全面改用自有类型 |
| 2 | **v0.1 范围有三个版本**：§16 不含诊断/命令，§20.1 列为必做，§20.5 的 v0.1 又含 | v1 §16 / §20.1 / §20.5 | 排期无法估算 | 见第 15 节里程碑表 |
| 3 | **`ResourceStorage` 用 `long`，而 §19 自己说不能这么干** | v1 §7.2 / §19 | 接口与自述冲突 | 见 6.7 |
| 4 | **链接器交互与真实实现不符**：v1 写"潜行 + 右键已连接节点 = 断开"，实测断开在**普通右键**，自动排除只对 STORAGE↔ANCHOR | v1 §10 vs `ChannelLinkerItem` | 照文档实现会改手感 | 见 9.2（逐行核对） |
| 5 | **过滤器只有单节点签名**，而连接是成对的 | v1 §6 / §14 | 四层过滤落不了地 | 见 6.6 |
| 6 | **未识别"网络身份 = 显示名"**（现有代码 `buffers: Map<String,Long>`，名字由投票选出） | v1 未提 | 改名牵动缓冲区 | 见 6.3 |
| 7 | **未识别非确定性**：身份选择与命名用了 `ThreadLocalRandom` | v1 未提 | 存档两次运行可能分叉 | 见 5.6 |
| 8 | **§21 调研有断言不成立或无法核实**：RS2 的"必须有控制器""INetwork 统一缓存"**均不成立**；Pipe Graph 三条**无公开源码** | v1 §21.4 / §21.8 | 设计支柱建立在错误前提上 | 见第 18 节 |
| 9 | **缺工程要素**：存档迁移、分发形态、测试策略、工期、License、版本号规则 | v1 全文 | 无法开工 | 各节补齐 |
| 10 | **本版草稿的第一版曾决定"api 允许用 MC 类"**，理由是"两个附属八成九相同，别折腾" | v2 草稿 §15 | 与"跨全部 MC 版本"的目标直接冲突 | **已推翻**：api 改为零 MC 依赖（第 4 节） |

关于第 10 条，把逻辑说清楚，因为它是个容易反复的坑：

- 用 MC 类型（`BlockPos` / `Component`）能让 api 少写几百行，**对"只服务现有两个附属"是更优解**。
- 但代价是 api / core 被钉死在特定 MC 版本线上，每条版本线都要各抄一份——**正好是这个库要消灭的复制**。
- 目标是"核心一份、通吃所有版本"，那么底层必须主动放弃这点便利。

---

## 2. 定位与边界

### 2.1 四层的实际价值

**图内核**回答：给定节点和边，怎么高效维护连通性、找路径、把一份资源公平分给多个端点、在大图上每 tick 结算而不卡主线程。这些问题和 Minecraft 无关。

**拓扑语义**回答：节点有哪些角色、两块方块能不能连、连了方向朝谁、网络怎么合并、过滤怎么生效、资源怎么抽象。这些也和 Minecraft 无关——只是"方块"这个词听起来像。

**引擎**回答：每 tick 按什么顺序结算、什么时候重算图、何时休眠、数据怎么存、诊断怎么出。仍然与 Minecraft 无关。

**适配层**回答：怎么把 MC 的 `BlockEntity` 变成 `NodeHost`、`ResourceLocation` 变成 `TypeId`、`CompoundTag` 变成 `DataView`、`Component` 变成 `LocalizedText`、以及注册/事件/包/GUI。

### 2.2 非目标

- **不做内容**：不注册方块、物品、配方、战利品、模型、贴图、语言文本。
- **不绑定资源语义**：Mana 抽取比例、EU 电压电流、物品槽位限制不进核心类型（见 6.7）。
- **不强制控制器**：Refined Storage 2 的 `NetworkBuilderImpl.initialize()` **不检查控制器**（已核实源码），说明"必须有控制器"是玩法策略而非拓扑不变量。Topolib 中控制器是可选角色。
- **不做区块加载**：跨维度只操作已加载端点（v1 这点写对了，保留）。
- **不做玩法平衡**：速率、配方、成长曲线归消费者。
- **不做世界编辑**：不提供 setBlock 之类的写世界能力，那是 WorldEdit 的领域。

### 2.3 设计不变量

以下十条是硬约束，每条都可以写成测试或 CI 检查：

| # | 不变量 | 可测方式 |
|---|---|---|
| **I1** | **守恒**：一次结算中，网络实际输出 ≤ 实际输入 + 缓冲余量 | 性质测试：总量恒等 |
| **I2** | **确定性**：相同输入序列产生相同状态（禁止 RNG / 挂钟 / 未排序的哈希迭代） | 固定 seed 跑两遍比对序列化 |
| **I3** | **身份稳定**：`NetworkId` 不随显示名变化 | 改名后行为不变 |
| **I4** | **服务端权威**：客户端只读摘要，修改须服务端校验 | 客户端改包被拒 |
| **I5** | **外部节点可失效**：非本 mod 的节点必须能被检测并清理 | 拆除外部容器后链接消失 |
| **I6** | **数据可迁移**：持久化带 `dataVersion`，未知字段保留、降级不硬读 | 旧档载入 + 版本断言 |
| **I7** | **加载器隔离**：`graph` / `api` / `core` 不得 import `net.minecraftforge.*` / `net.fabricmc.*` | CI 静态检查 import |
| **I8** | **graph 零依赖**：不得 import Minecraft，也不得 import 第三方库 | CI 静态检查 |
| **I9** | **api 不依赖 Minecraft**：公开签名中只出现 api 自己定义的类型 | CI 静态检查 `net.minecraft.*` |
| **I10** | **core 不依赖 Minecraft**：世界访问与持久化通过 SPI 接口，实现放在 `topolib-mc` | CI 静态检查 + 纯 JVM 跑通引擎测试 |

---

## 3. 架构

### 3.1 模块与依赖方向

```
                    ┌────────────────────┐
                    │   topolib-graph    │  纯 Java 8 · 零依赖
                    │ 图 / 连通 / 空间 / 分配│
                    └─────────┬──────────┘
                              │
                    ┌─────────▼──────────┐
                    │    topolib-api     │  纯 Java 8 · 零依赖
                    │ 类型 / 角色 / 规则  │
                    │ 过滤 / 资源 / 事件  │
                    └─────────┬──────────┘
                              │
                    ┌─────────▼──────────┐
                    │    topolib-core    │  纯 Java 8 · 零依赖
                    │ 注册表 / 结算管线   │  WorldAccess / DataStore 为 SPI
                    │ 扫描 / 诊断 / Tick  │
                    └─────────┬──────────┘
                              │
                    ┌─────────▼──────────┐
                    │    topolib-mc      │  ← 从这里开始接触 Minecraft
                    │ 类型转换 / 世界实现  │  每个 MC 世代一份
                    │ NodeHost 绑定 / 存档│
                    └─────────┬──────────┘
                              │
        ┌─────────────────────┼─────────────────────┐
        │                     │                     │
┌───────▼────────┐  ┌─────────▼────────┐  ┌─────────▼────────┐
│ topolib-forge  │  │ topolib-neoforge │  │ topolib-fabric   │
│  (1.20.1)      │  │   (1.21.1)       │  │                  │
└───────┬────────┘  └──────────────────┘  └──────────────────┘
        │
┌───────▼────────┐  ┌────────────────────┐
│ topolib-client │  │    topolib-test    │
│ GUI / 链接器/渲染│  │  测试 mod（五节点） │
└────────────────┘  └────────────────────┘

▲ 下游消费者：Botania Additions / Ars Additions / 未来的 GT、MI 适配
```

**关键事实**：前三个模块（graph / api / core）**一行 Minecraft 代码都没有**，且都是 Java 8 字节码。这意味着：

- 从 MC 1.7.10 到 26.x，这三个模块**用同一份源码、同一个 jar**；
- 每个 MC 世代只需要写一份 `topolib-mc`；
- 每个「MC 版本 × 加载器」只需要写一层注册代码。

### 3.2 模块职责

| 模块 | 允许依赖 | 职责 | 禁止出现 |
|---|---|---|---|
| `topolib-graph` | 无 | 图表示、连通性、空间索引、公平分配、快照、事件 | 任何 Minecraft / 加载器 / 第三方库 |
| `topolib-api` | `topolib-graph` | 自有值类型、`NodeType`、`NodeRole`、`LinkRule`、`ConnectPolicy`、`NodeFilter`、`ResourceStorage`、`NodeSettings`、事件接口 | 任何 `net.minecraft.*` |
| `topolib-core` | api、graph | 网络注册表、结算管线、自动扫描、诊断、Tick 调度、`WorldAccess` / `DataStore` SPI 定义 | 任何 Minecraft / 加载器 / GUI |
| `topolib-mc` | core、Minecraft | 类型转换器、`WorldAccess` 实现、`DataStore` 实现（NBT）、`NodeHost` 与 `BlockEntity` 绑定、能力适配 | 加载器专属 API（`DeferredRegister` 等） |
| `topolib-forge` / `neoforge` / `fabric` | mc、对应加载器 | 注册、事件订阅、网络通道、配置 | 业务判定、算法 |
| `topolib-client` | api、对应加载器 | 通用 Screen、控件、链接器、光束、范围框、摘要同步 | 服务端合法性判定 |
| `topolib-test` | 全部 | 五种节点的测试 mod | 复用逻辑 |

### 3.3 放错层的后果

| 东西 | 正确层 | 放错的后果 |
|---|---|---|
| 注册（`DeferredRegister`） | forge/neoforge | mc 层变成单加载器 |
| 网络通道（`SimpleChannel` / `ServerPlayNetworking`） | 各加载器 | 同上 |
| Capability 类型 | mc（且隔离进独立类） | 触碰第三方类即 `NoClassDefFoundError` |
| 配置系统 | 各加载器 | `ForgeConfigSpec` 泄漏进 core |
| **图算法** | graph | 无法单测、无法跨版本（**现有代码就是这么干的**） |
| **结算管线** | core | 同上 |
| `BlockPos` / `Component` / `CompoundTag` | mc | api 被钉死在某个 MC 版本（I9 违规） |
| GUI 布局 | client | 服务端白占内存 |
| 合法性判定 | api/core | 客户端可伪造（违反 I4） |

---

## 4. 自有类型体系

> 这一节是 v2.1 相对 v2 草稿的最大改动。**api 层不再使用任何 Minecraft 类型**，所有跨越核心与 MC 边界的值都由 api 自己定义，`topolib-mc` 负责双向转换。

### 4.1 为什么值得

| 用 MC 类型（v2 草稿） | 用自有类型（v2.1） |
|---|---|
| api 少写约 600 行 | 多写约 600 行类型 + 300 行转换器 |
| core 只能用在该 MC 版本线 | core 一份，通吃 1.7.10 → 26.x |
| 每个版本线各一份 api/core | 只有 `topolib-mc` 按世代分叉 |
| 引擎无法脱离 MC 单测 | 引擎纯 JVM 可测 |
| 升级 MC 要改业务代码 | 只需改转换器 |

一句话：**多写 900 行，换来核心不用抄 N 份。**

### 4.2 类型清单

全部不可变、Java 8 语法（`final class` + 构造器 + `equals`/`hashCode`/`toString`）。

| api 类型 | 对应 MC 概念 | 字段 |
|---|---|---|
| `TypeId` | `ResourceLocation` | `namespace`, `path` |
| `NodePos` | `BlockPos` + 维度 | `dimension: TypeId`, `x/y/z: int` |
| `LocalizedText` | `Component` | `key: String`, `args: Object[]` |
| `BlockRef` | `BlockState` | `id: TypeId`, `properties: Map<String,String>` |
| `ItemRef` | `ItemStack`（PACKET 用） | `id: TypeId`, `count: int`, `data: DataView` |
| `DataView` | `CompoundTag` | 小型 tagged 树（见 4.4） |
| `ResourceKey` | —— | `id: TypeId` |
| `NetworkId` | —— | `value: long` |

### 4.3 转换责任

转换器**全部放在 `topolib-mc`**，且只有这一处碰 MC 类型：

```java
package com.bandybus.topolib.mc.convert;

public final class Converters {
    public static TypeId   of(ResourceLocation id);
    public static ResourceLocation to(TypeId id);

    public static NodePos  of(ResourceKey<Level> dim, BlockPos pos);
    public static BlockPos toPos(NodePos pos);

    public static LocalizedText of(Component text, String fallbackKey);
    public static Component     to(LocalizedText text);

    public static BlockRef of(BlockState state);
    // BlockState 无逆变换（不应由库创建方块状态）

    public static DataView    of(CompoundTag tag);
    public static CompoundTag to(DataView view);
}
```

**方向约束**：

- MC → api 的转换必须无损（除了 `Component` 只能保留翻译键与参数，这是刻意限制——见下）。
- api → MC 的转换只允许出现在**渲染与同步**路径上，不允许出现在合法性判定里。
- 库**不提供**从 `BlockRef` 反查 `BlockState`、也不提供写世界的接口（非目标明确不做世界编辑）。

### 4.4 `DataView` 的设计

`CompoundTag` 是 Minecraft 的 NBT 实现，直接搬进 api 就等于把版本钉死。替代方案是一个极小的 tagged 值树，只覆盖持久化真正需要的类型：

```java
public interface DataView {
    // 读
    byte   getByte(String key, byte fallback);
    int    getInt(String key, int fallback);
    long   getLong(String key, long fallback);
    String getString(String key, String fallback);
    boolean getBoolean(String key, boolean fallback);
    List<String> keys();          // 遍历（含未知字段，用于 I6 的保留）
    DataView child(String key);   // 嵌套
    List<DataView> children(String key);

    // 写
    void putByte(String key, byte value);
    void putInt(String key, int value);
    void putLong(String key, long value);
    void putString(String key, String value);
    DataView createChild(String key);
}

/** 生产实现由 topolib-mc 提供（包一层 CompoundTag）。 */
```

**关键点：`keys()` 必须可遍历全部字段。** 这是实现 I6"未知字段保留"的前提——升级时读到不认识的字段，原样写回，不静默丢弃。

### 4.5 `LocalizedText` 的取舍

`Component` 能表达颜色、点击事件、数组嵌套等一大堆东西。库只需要"给玩家看一句带参数的话"。

```java
public final class LocalizedText {
    private final String key;        // 例如 "topolib.message.link.ok"
    private final Object[] args;     // 只允许 String / 数字 / 嵌套 LocalizedText
}
```

要表达颜色等富文本时，消费者在自己的 GUI 层处理，不走库的文本类型。这个限制是刻意的——否则 `LocalizedText` 会一路膨胀成 `Component` 的克隆。

---

## 5. 图内核（`topolib-graph`）

> 参考 Guava Graph / JGraphT 的分层范式与动态连通性的工程做法（见第 18 节）。

### 5.1 表示选型

**外部泛型 key，内部 `int` 索引 + CSR 邻接表。**

- 对外接口以 `N`（调用方自己的 key）为参数，只要求 `equals`/`hashCode` 稳定。
- 内部把 `N` 映射到 `int` 索引，邻接用扁平数组（CSR），避免 `HashMap<N, Set<N>>` 的装箱与指针追逐。
- 支持多重边，每条边有独立属性。

```java
public interface GraphView<N> {
    Set<N> nodes();
    Set<N> successors(N node);
    Set<N> predecessors(N node);
    Set<N> neighbors(N node);
    List<Edge> edgesBetween(N a, N b);
    int degree(N node);
    long version();
}

public final class EdgeAttrs {
    public long capacity;       // 每 tick 上限，0 = 不限
    public long rateLimit;      // 每秒上限，0 = 不限
    public int  latencyTicks;
    public int  lossBasisPoints;
    public int  priority;
    public int  tier;
    public boolean auto;
    public boolean enabled;
}

public interface MutableGraph<N> extends GraphView<N> {
    boolean addNode(N node);
    boolean removeNode(N node);
    EdgeHandle addEdge(N from, N to, EdgeAttrs attrs);
    boolean removeEdge(EdgeHandle edge);
    void beginBatch();      // 批量变更：延迟重算、抑制事件
    void endBatch();        // 一次性重算 + 合并发一次事件
}
```

**为什么需要 `beginBatch`/`endBatch`**：现有代码一次 `connect()` 里调用了 `rebuild()` 两到三次（`SourceNetworkData` L463、L479，加上 `pruneIsolatedStorage` 内部可能再一次），每次都是全图 BFS。批量接口把"多步变更 → 一次重算"变成库的职责。AE2 的做法同源：`PathingService.repath()` 不在改边时立即算，而是延迟到 server tick 末尾统一重算（已核实）。

### 5.2 连通性与增量更新

**结论：并查集只负责加边；删边用「生成森林 + 小侧 BFS 找替换边」。不实现并查集分裂。**

- 并查集加边是 `O(α(n))`，但**不支持分裂**。现有代码的应对是每次结构变更全量 `rebuild()`，代价 `O(V+E)`。
- 无压缩 DSU 支持回滚但不支持分裂，走这条路等于放弃路径压缩，得不偿失。
- HLT 全动态连通性 `O(log²n)` 均摊，但实现难度极高（层级图 + 欧拉回路树），对单人维护的 mod 库不划算。

| 操作 | 做法 | 复杂度 |
|---|---|---|
| 加边 | 并查集合并；若两端原本不同分量，标记为**树边** | `O(α(n))` |
| 删非树边 | 计数减一，不动连通性 | `O(1)` |
| 删树边 | 从**较小一侧** BFS，扫该侧非树边找跨越边；找到则提升为树边，否则判分裂并分配新分量 id | 均摊近 `O(1)`，最坏 `O(V+E)` |
| 查询分量 | 并查集 | `O(α(n))` |

**升级触发条件**（出现任一再换算法）：① 单次重算 `p99 > 1 ms`；② 节点 `> 10⁵` 且删边占比高；③ 存在反复删桥的对抗场景；④ 需要的不再是连通性而是双连通 / 动态 MST / 网络流（属另一算法族，引入成熟实现，不自研）。

**确定性（I2）**：分量 id 从**持久化的单调计数器**分配，不从随机数、也不从遍历顺序取。

### 5.3 空间索引

**结论：空间哈希网格。** 单元格边长取常用查询半径 `r`，坐标按 `21 bit/轴` 打包成 `long` 作桶 key；增删移是"旧格删 + 新格加"，期望 `O(1)`；范围查询扫 `⌈r/cell⌉³` 格；每 tick 批量刷脏格，不在查询中改表。

k-d 树在频繁移动下需重建，八叉树对象开销与重平衡成本更高；节点数一万以内、密度无明显热点时均匀网格最优。升级条件：密度跨度超两个数量级，或查询半径跨多个量级。

```java
public interface SpatialIndex<N> {
    void update(N node, int x, int y, int z);
    void remove(N node);
    List<N> query(int x, int y, int z, int radius);
}
```

**实现约束**：I8 要求零第三方依赖，因此需要手写一个原始类型开放寻址哈希表（约 150 行），不引入 fastutil。

### 5.4 公平分配

**结论：整数水位法（max-min fairness / progressive filling）。**

> **修订（2026-11-27，M1 实现期）**：原方案定的是 DRR（差额轮询）。实做时发现它和结算场景不匹配——
> DRR 是为"不知道未来需求、每 tick 只发一小笔"的流式场景设计的；而结算时每个端点的需求已经通过
> 模拟精确知道，用 DRR 会引入轮数上限或收敛问题。水位法一次调用就能给出精确的公平份额且没有残留状态，
> 因此改用水位法，DRR 未实现。

```
未饱和集合 = 所有端点
while 还有可用量 and 未饱和集合非空:
    share = 剩余量 / 未饱和端点数
    for 每个未饱和端点:
        给 min(需求, 上限, share)；拿满的移出未饱和集合
收尾: 除不尽的零头按索引顺序每个端点补 1
```

性质：整数精确、天然支持 `long`、**守恒可直接断言**、未饱和端点的份额彼此相差不超过 1。
复杂度 `O(N × 饱和轮数)`，实际通常 1–3 轮。

对比：纯轮询不分权重；加权轮询受单元大小影响会饿死小端点；WFQ/SFQ 用虚拟完成时间 + 堆 `O(log N)`，对 mod 场景过度。

### 5.5 快照与事件

```java
public final class GraphSnapshot<N> {
    public final long version;
    public final Set<N> nodes;
    public final List<EdgeSnapshot<N>> edges;
}

public interface MutationListener<N> {
    void onNodeAdded(N node);
    void onNodeRemoved(N node);
    void onEdgeAdded(EdgeSnapshot<N> edge);
    void onEdgeRemoved(EdgeSnapshot<N> edge);
    void onComponentsChanged(long newVersion);
}
```

监听器是**可选装饰器**，不注册时零开销（JGraphT `ListenableGraph` 是同一做法）。批量变更期间抑制事件，`endBatch()` 合并发出。

### 5.6 确定性契约

图内核**禁止**：`Math.random()`、`ThreadLocalRandom`、`System.currentTimeMillis()`、`System.nanoTime()`、未排序的 `HashMap` 迭代顺序。

需要随机性时注入 `RandomSource`；需要时间时传入 `tick`。这条契约让 I2 可以被 CI 验证。

---

## 6. 拓扑语义（`topolib-api`）

### 6.1 角色与节点类型

```java
public enum NodeRole {
    OFFER,        // 能向外供出资源
    ACCEPT,       // 能接收资源
    STORE,        // 被动存储：可收可发但不主动
    RELAY,        // 收到即转
    WIRELESS_TX,  // 写入无线缓冲
    WIRELESS_RX,  // 从无线缓冲取出并输出
    CONTROLLER,   // 决定网络归属与权限
    SCANNER       // 主动按范围发现并连接
}

public interface NodeType {
    TypeId id();
    LocalizedText displayName();
    Set<NodeRole> roles();
    Set<LinkRule> linkRules();
    NodeSettings defaults();
    NodeScreenSpec screenSpec();
}
```

**库内不出现 `BEACON` / `ANCHOR` / `STORAGE` 这类具体枚举**，信标、锚点、魔源罐都是消费者注册出来的类型。

### 6.2 连接策略（替换硬编码的 3×3 表）

现有代码 `SourceNetworkData.planEdges()` 是一张写死的 (kindA, kindB) → 有向边表。通用化为声明式：

```java
public final class LinkRule {
    public final TypeId otherType;
    public final Direction direction;
    public enum Direction { INBOUND, OUTBOUND, BOTH }   // INBOUND: other → me
}

public interface ConnectPolicy {
    List<DirectedEdge> plan(NodeType a, NodeType b);   // 空列表 = 不允许直连
}
```

默认实现 `DeclarativeConnectPolicy` 的推导：

- `a` 声明了对 `b` 的 `OUTBOUND`，或 `b` 声明了对 `a` 的 `INBOUND` → 产生 `a → b`
- 反向同理 → 产生 `b → a`
- 两条都成立 → 双向（两条有向边）
- 都不成立 → 非法对

**验证：这套模型能否覆盖现有的 9 种组合？**

| 组合 | 现有 `planEdges` 结果 | 等价声明 | 推导结果 |
|---|---|---|---|
| BEACON + BEACON | a→b, b→a | 两者互声明 `BOTH` | 双向 ✓ |
| BEACON + ANCHOR | beacon→anchor | beacon 对 anchor `OUTBOUND` | beacon→anchor ✓ |
| ANCHOR + BEACON | beacon→anchor | 同上（对称） | beacon→anchor ✓ |
| BEACON + STORAGE | storage→beacon | storage 对 beacon `OUTBOUND` | storage→beacon ✓ |
| STORAGE + BEACON | storage→beacon | 同上（对称） | storage→beacon ✓ |
| ANCHOR + STORAGE | anchor→storage | anchor 对 storage `OUTBOUND` | anchor→storage ✓ |
| STORAGE + ANCHOR | anchor→storage | 同上（对称） | anchor→storage ✓ |
| ANCHOR + ANCHOR | a→b, b→a | 两者互声明 `BOTH` | 双向 ✓ |
| STORAGE + STORAGE | 非法（`null`） | 无声明 | 非法 ✓ |

**9/9 完全等价。** 通用模型是现有语义的严格超集，方向从类型声明推导，不从点击顺序（现有代码已做到这点，保留）。

### 6.3 网络与身份

现有实现把**身份、标签、资源归属**混成一体：

- `names: Map<NodeKey, String>` —— 节点属于哪个网络，靠显示名字符串
- `buffers: Map<String, Long>` —— 缓冲区按名字索引
- 合并靠"节点投票选名字"（`pickMost`），拆分靠"大的一侧保留名字"（`pickLargest`），平票用随机数

后果：改名牵动缓冲区，合并/拆分要一整套迁移逻辑，且平票随机导致状态非确定。

**新设计把身份和名字彻底分开：**

```java
public final class NetworkId {
    public final long value;
}

public final class Network {
    private final NetworkId id;       // 身份：永不改变
    private String displayName;       // 标签：可为 null，玩家可随意改
    private UUID owner;
    private long buffer;              // 缓冲属于网络本体
    private long capacity;            // 容量属于网络本体（不再每次调用传入）
    private int priority;
}
```

- **合并**：保留节点更多的一侧；数量相同时保留 `NetworkId` 较小的一侧（确定性，不用随机数）。缓冲求和。
- **拆分**：主流分量保留原 id；其余从单调计数器分配新 id，缓冲从 0 开始，**不按名字投票迁移**。
- **改名**：只改 `displayName`，不触达任何拓扑或缓冲逻辑。

同时解决第 1 节的缺陷 #6 与 #7。

### 6.4 边属性

`Link` 不再只是"连/不连"（字段见 5.1 的 `EdgeAttrs`）：

| 属性 | 语义 | 诊断用途 |
|---|---|---|
| `capacity` / `rateLimit` | 每边独立限速 | 堵塞边检测 |
| `latencyTicks` | 延迟 | 时序分析 |
| `lossBasisPoints` | 损耗 | 吞吐统计 |
| `priority` | 有路径选择时优先 | 多路径 |
| `tier` | 等级 | 等级不匹配诊断 |
| `auto` / `enabled` | 自动边 / 临时禁用 | GUI、批量操作 |

### 6.5 规则与结算管线

规则**无状态**，参数放节点设置：

```java
public interface TransferRule {
    long settle(RuleContext ctx);   // 只读图与设置，不得修改世界
}
```

六个阶段，每阶段**遍历一次即结束**，不存在"逐边试一下"：

> **修订（2026-11-27，M1/M2 实现期）**：下面这张表定的是"全连接分量内结算"。
> 读 Ars 的实现后发现真实模型是**局部边 + 网络缓冲**，已按 v0.2 改为两阶段：
> **收集**（`ACCEPT` / `WIRELESS_TX` 节点把入边邻居的资源抽进网络缓冲）→
> **分发**（`OFFER` / `WIRELESS_RX` 节点把缓冲按水位法发给出边邻居）。
> 仍保留"先模拟再提交"的原则；实现细节随代码与 git 历史维护，不在本文重复。

| 阶段 | 内容 | 依据 |
|---|---|---|
| 1 | **收集需求**：遍历本 tick 活跃网络，收集各端点的供给与需求 | Pipe Graph 的需求批处理思路（**注：无公开源码，仅作思路参考**） |
| 2 | **模拟**：用 `simulate=true` 求解每个端点"最多能收多少" | Mekanism `Target.sendToAcceptors` 的 `sendPossible` |
| 3 | **分配**：水位法按最大最小公平分配，受各端点上限约束 | Mekanism `SplitInfo` 的公平拆分思路 |
| 4 | **提交**：只对模拟过的量执行真实 `insert` | 守恒的前提 |
| 5 | **清理**：失效节点/边、满缓冲、断源 | 现有 `validateLinks` |
| 6 | **同步**：每 N tick 推一次摘要增量 | 见 8.5 |

**为什么必须先模拟再提交**：直接 `extract → insert` 会在一端失败时丢资源。Mekanism 的 `sendPossible` → `shiftNeeded` → `sendRemainingSplit` 三步正是为此（已核实源码）。

**强源唯一**：一个网络里至多允许一个无限源（`ResourceStorage.creative()`）。
连边时合并后若出现第二个则拒绝（`STRONG_SOURCE_LIMIT`）；结算只让位置最小的参与；
读档或运行期变化导致的多个由诊断报告（`STRONG_SOURCE_MULTIPLE`）。弱源不受限制。

### 6.6 过滤

```java
public interface NodeFilter {
    boolean canConnect(NodeView a, NodeView b);   // 连边时，两侧都满足才通过
    boolean accepts(ResourceKey key);             // 传资源时
}
```

组合器：`allowType` / `denyType` / `allowBlock` / `denyBlock` / `allowTag` / `denyTag` / `allowOwner` / `denyOwner` / `allowDimension` / 自定义 `Predicate<NodeView>`（代码注册，**不写入 NBT**）。

四层作用域，分阶段实现：

| 层 | 作用 | 版本 |
|---|---|---|
| 节点级 | 这个节点能连谁 | v0.1 |
| 自动扫描级 | 扫描跳过哪些目标（含手动排除表） | v0.1 |
| 边级 | 单条边额外限制 | v0.2 |
| 网络级 | 整个网络禁止某类节点/资源 | v0.2 |

规则：**黑名单优先于白名单**；连接时与传输时**都检查**；改配置立即生效。

### 6.7 资源抽象

```java
public final class ResourceKey {
    public final TypeId id;      // e.g. infwhat_ars:source / botania:mana / gtceu:eu
}

public interface ResourceStorage {
    ResourceKey key();
    long amount();
    long capacity();
    long space();
    long insert(long amount, boolean simulate);
    long extract(long amount, boolean simulate);
    boolean valid();
    boolean creative();
    LocalizedText label();
}
```

**关于 v1 的 `long` 之争，本版明确：连续流用 `long` 足够，语义扩展独立设计。**

依据是两个消费者的真实形态——`SourceNetworkData.deposit/withdraw` 参数就是 `long`，端点取值 `int amount = Math.min(min(budget, space), rate)`，Mana 与魔源都是简单标量。EU 电压电流、物品槽位在两个附属里**不存在**。

- v0.1 / v0.2：`long` 连续流。
- v0.3：引入 `TransferMode.PACKET`，为物品/包裹设计独立包模型（槽位、数据、堆叠）。

#### 6.7.1 传输模式（2026-11-27 补充）

资源形态不同，搬运方式也不同，本库只做**第一种**，第二种明确预留：

| 模式 | 形态 | 适用 | 状态 |
|---|---|---|---|
| **A 缓冲型** | 代理节点把资源收进网络缓冲，再分发给目标 | Ars 信标/锚点、无线传输 | ✅ 已实现 |
| **B 直传型** | 边本身直接搬运，按距离损耗 | GT / IC2 线缆、Mekanism 线缆、EnderIO 导管 | ⛔ 预留，不实现 |

**为什么不做模式 B**：GT 与 IC2 的能量网本身是成熟的优化实现（路径查找、包模拟、线损、缓存俱全）。用通用图 + 通用结算替换它只会更慢、更不准，收益为负。

**接 GT / IC2 的正确姿势**是 capability 互操作，而不是接它们的网：

| 资源 | 实现/消费的接口 |
|---|---|
| EU | `IEnergyStorage`（或 GT 自己的 EU capability） |
| 物品 | `IItemHandler` |
| 流体 | `IFluidHandler` |

挂上 capability，对方的线缆与管道自己会来连，路径与损耗都是它的事。

**若将来确实要做模式 B**，需要的最小改动是：
1. 边属性扩四项：`tier`（最高允许电压等级）、`amperage`（安）、`lossPerBlock`（每格每安损）、`lengthInBlocks`（真实路径长度，**由适配器提供**，不能用两端坐标算——电缆是绕路的）；
2. 结算改为逐边进行：`budget = tier × amperage`，抽出的量扣除 `lossPerBlock × amperage × length`；
3. `TransferReport` 增加"损耗量"与"被拒绝端点 + 原因"，让适配器决定是否炸机。

注意第 2 条会打破守恒（线损是真实消失的），必须在报告里单列 `lost`，否则守恒断言会误报。

#### 6.7.2 物品（适配层已实现；多资源缓冲未做）


物品不是标量，真正的难点是**载荷**：附魔书、损坏的工具、带名字的方块，同一个物品 id 是不同的东西。

拟采用的模型：

```java
final class Payload {
    ResourceKey key;    // item:minecraft:iron_ingot
    DataView    data;   // NBT / 组件；空表示素物品
}
```

需要改三处：

1. **网络不再绑定单一资源**：物品仓库必然混装，网络要绑"资源类别"，缓冲从一个 `long` 变成一个小型 `List<Payload>`；
2. **结算按载荷分组**：水位法不变，但在每组 `Payload` 内部分配；
3. **槽位规则留在适配器**："只准进 0–8 号槽"这类规则由 `insert(simulate)` 返回实际可收量来表达。**引擎不理解槽位**——理解了就绑死具体模组。

代价：一个箱子对 20 种物品是 20 个句柄，一次结算 20 次容器查询。因此**适配器必须缓存**，这条要写进适配器契约。

**已实现的部分（v0.1，适配层路线）**：`topolib-mc` 的 `ItemStorageView` 把
`IItemHandler` 包成"只认某一种物品"的 `ResourceStorage`：

- `amount` = 该物品总数；`capacity` = 全部可用槽位容量；`space` = 还能放多少
- `insert` 先补同类未满的槽、再占空槽；`extract` 按槽顺序抽
- 槽位规则由 `IItemHandler.isItemValid` / `getSlotLimit` 自己表达，引擎不理解槽位
- 载荷（NBT）区分交给调用方给出的 `ResourceKey`，适配层不推断（推断要读注册表，
  会把单元测试逼进 Minecraft 的 bootstrap）

**也就是说：一个网络承载一种物品。** 混合物流（同一张网运 20 种物品）需要把
`Network` 的缓冲从 `long` 改成小库存，属于下面的"多资源缓冲"，尚未实现。

实机自测覆盖：容量 128、插入 100、剩余空间 28、掺入其它物品不影响计数、抽出 30。

#### 6.7.3 客户端界面（M3 规格，取自两个附属的真实实现）

**证据**：Ars 的 `SourceEndpointScreen` 与 Botania 的 `ManaDeviceScreen` 都是 **491 行**，
方法级完全同构（`init` / `field` / `applyVisibility` / `populateFromState` / `setIfIdle` /
`containerTick` / `renderBg` / `renderRunPage` / `renderSettingsPage` / `drawBufferBar` /
`pageCount` / `mouseClicked` …），只有 `formatMana` 与 `formatSource` 这类名字不同。
**这 982 行里绝大部分是重复，正是本库要消灭的东西。**

从两个实现里提炼出的六条硬约束：

1. **状态由服务端推，客户端只显示与发请求**。`init` 与 `containerTick` 都发 `RequestState`，
   客户端从不自行推断网络状态。
2. **输入框不能被刷新打断**。`setIfIdle` 只在玩家没聚焦某个输入框时才写值，
   否则打字到一半会被服务端快照覆盖。
3. **两页结构**：运行状态页（缓冲、连接列表、方向）与设置页（数值输入）。
4. **分页**：连接列表会很长，`pageCount(size)` + 点击翻页。
5. **大数字要格式化**：1.2k / 3.4M 这类缩写。
6. **方向要可视化**：箭头 + 颜色区分单双向。

**通用屏规格 `NodeScreenSpec`**（由节点类型声明，不再每种节点写一个 Screen）：

```java
NodeScreenSpec.builder()
    .fields(
        FieldSpec.toggle("enabled", L10n.of("topolib.field.enabled")),
        FieldSpec.integer("rate", L10n.of("topolib.field.rate"), 0, 10000),
        FieldSpec.toggle("selfOnly", L10n.of("topolib.field.self_only")))
    .build();
```

`NodeType` 增加可选字段 `screenSpec()`；没声明就用空规格（只显示运行页）。
通用 Screen 负责布局、分页、输入框生命周期、`setIfIdle`、格式化、方向箭头与发送设置包。

**实现顺序**：先做链接器 + 状态同步包 + 只读运行页（能在游戏里连两个方块、看到连线与缓冲），
设置页随后，光束渲染最后。


- **`ResourceStorage` 签名不因 PACKET 而改变**——PACKET 走另一个适配器接口 `PacketStorage`。

---

## 7. 引擎（`topolib-core`）

### 7.1 两个 SPI

引擎要与世界和存储解耦（I10），因此只依赖两个接口：

```java
public interface WorldAccess {
    boolean isLoaded(NodePos pos);
    NodeHost host(NodePos pos);                  // 无则 null
    TypeId dimensionOf(NodePos pos);
    void notifyClients(NodePos pos);             // 触发方块更新/摘要推送
}

public interface DataStore {
    DataView load(String name);                  // 无则 null
    void save(String name, DataView data);
    void markDirty();
}
```

生产实现放在 `topolib-mc`；测试实现是内存 `Map`。这样**结算管线、扫描、诊断都能在纯 JVM 里跑通**。

### 7.2 网络注册表

```java
public interface NetworkRegistry {
    Network network(NetworkId id);
    Network networkAt(NodePos pos);              // 含外部节点
    Collection<Network> networks();
    NetworkId register(NodePos pos, NodeType type, NodeSettings settings);
    void unregister(NodePos pos);
    ConnectResult connect(NodePos a, NodePos b);
    boolean disconnect(NodePos a, NodePos b);
}
```

### 7.3 Tick 调度

```java
public interface TopoTickManager {
    void schedule(NetworkId id, int intervalTicks);
    void sleep(NetworkId id);      // 无工作时休眠
    void wake(NetworkId id);       // 拓扑/配置/外部信号变化时唤醒
    void requestSettle(NetworkId id);  // 标记脏，tick 末尾统一结算
}
```

参考 AE2 的 `ITickManager`（`sleepDevice` / `wakeDevice` / `TickingRequest(minTickRate, maxTickRate, isSleeping)`，已核实存在）。

规则：

- 拓扑变化**不**直接触发路径重算，而是标脏 + tick 末尾统一重算（AE2 `PathingService.repath()` 的做法，已核实）。
- 空网络休眠。
- 每 tick 总预算可配，超预算则本 tick 停止结算，剩余顺延。

### 7.4 外部节点

现有 `validateLinks` 的注释点出了关键问题：

> Storage blocks are not ours, so no block callback removes them. Every device calls this once per tick, even while disabled, so a broken pool does not leave a stale beam behind.

即 I5。通用化设计：

- 外部节点通过 `ForeignNodeProvider` 识别（"这个位置是不是一个能存某种资源的容器"）。
- 每个外部节点登记**校验周期**（默认 20 tick）。
- 校验仅在区块已加载时进行；未加载视为"暂时有效"（现有 `storageValid` 的处理，保留）。
- 失效即注销并移除其所有边，发出 `NodeRemoved` 事件。

### 7.5 诊断

```java
public final class Diagnostic {
    public final IssueKind kind;
    public final NodePos node;
    public final NetworkId network;
    public final LocalizedText detail;
}

public enum IssueKind {
    ORPHAN_NODE, DANGLING_LINK, SATURATED_BUFFER, BLOCKED_EDGE,
    CYCLE, TIER_MISMATCH, INVALID_CONTAINER, UNLOADED_ENDPOINT, LIMIT_REACHED
}
```

诊断在 core 里生成，通过命令、GUI、事件三处暴露。

---

## 8. 适配边界（`topolib-mc`）

> 这一层是"核心 ↔ Minecraft"的唯一接缝。**每个 MC 世代一份，是全项目里唯一注定要按版本重写的地方。**

### 8.1 这一层要做的事

| 职责 | 实现 |
|---|---|
| 类型转换 | `Converters`（见 4.3） |
| 世界访问 | `WorldAccess` 的 `ServerLevel` 实现 |
| 持久化 | `DataStore` 的 `SavedData` 实现 |
| 节点绑定 | `BlockEntity` ↔ `NodeHost` 的挂接与生命周期 |
| 能力适配 | 可选（`compileOnly` + 隔离类，见 8.6） |
| 外部节点识别 | `ForeignNodeProvider`（例如识别 Botania 魔力池） |

### 8.2 持久化

**依据（见第 18 节）**：

- `.dat` 文件名**没有 modid 保护**，必须自己加前缀；
- `SavedData` 是**惰性**的，第一次 `computeIfAbsent` 才读，不 `setDirty()` 永远不写；
- 跨维度共享必须挂 **overworld**（现有 `SourceNetworkData.get()` 已如此，保留）；
- 两个 mod 用同一 name 会拿到别人的实例并 `ClassCastException`。

```java
public final class TopologySavedData extends SavedData {
    private static final String DATA_NAME = "bandybus_topolib_topology_v1";
    private static final int CURRENT_DATA_VERSION = 1;

    public static TopologySavedData get(ServerLevel any) {
        return any.getServer().overworld().getDataStorage()
                .computeIfAbsent(TopologySavedData::load, TopologySavedData::new, DATA_NAME);
    }
}
```

**Schema：**

```text
dataVersion : int

networks : [ { id:long, name:string?, owner:uuid?, buffer:long, capacity:long, priority:int } ]
nodes    : [ { id:long, type:TypeId, dim:TypeId, pos:long, networkId:long, settings:DataView, filter:DataView } ]
links    : [ { from:long, to:long, auto:bool, enabled:bool,
               capacity:long, rateLimit:long, latency:int, loss:int, priority:int, tier:int } ]

nextNetworkId : long
nextNodeId    : long
```

**迁移规则（I6）**：

- `save()` 永远写 `CURRENT_DATA_VERSION`；
- `load()` 缺失版本按 0 处理，逐版迁移；
- **未知字段保留**（`DataView.keys()` 遍历后原样写回）；
- **降级不硬读**：存档版本 > 代码版本时拒载并保留原文件；
- 迁移后必须 `markDirty()`，否则不写回。

### 8.3 节点绑定

方块实体只在**加载时注册、卸载/拆除时注销**。库不扫描全世界找节点。

```java
/** 由消费者的 BlockEntity 实现。库不要求继承特定基类。 */
public interface NodeHost {
    NodeType type();
    NodePos key();
    ResourceStorage storage();                // 懒创建，可缓存
    NodeSettings settings();
    NodeFilter filter();
    void onNetworkChanged(NetworkSummary summary);
}
```

### 8.4 同步

服务端权威（I4）。客户端只拿**摘要**：

```java
public final class NetworkSummary {
    public final NetworkId id;
    public final String displayName;
    public final long buffer;
    public final long capacity;
    public final List<LinkSummary> links;
    public final int nodeCount;
    public final int version;
}
```

推送策略：按**维度**过滤 → 按**距离**裁剪（只推玩家附近 N 格）→ 按 `version` 做**增量**（版本未变不发）→ 每 N tick 最多一次。

包类型（现有 11 个包收敛为 3 个）：

| 包 | 方向 | 内容 |
|---|---|---|
| `RequestSummary` | C→S | 打开 GUI 时请求 |
| `SummaryUpdate` | S→C | 全量或增量摘要 |
| `SetSettings` | C→S | **参数化**的设置修改（替换现有 4 个专用包） |

现有代码有 `SetSettings` / `SetRate` / `SetRange` / `SetBrazierSettings` / `SetAcceleratorSettings` 五个功能重叠的包，且把具体设备的设置泄漏进了共享网络层。

### 8.5 多世代策略

`topolib-mc` 按 MC 世代分叉，不是按每一个版本分叉：

| 世代 | MC 版本 | 主要差异 |
|---|---|---|
| A | 1.6.4 – 1.12.2 | `WorldSavedData`、`IChatComponent`、旧注册、无 `BlockPos`（1.8 前） |
| B | 1.13.2 – 1.16.5 | `SavedData` 尚未统一、`ITextComponent`、`RegistryObject` |
| C | 1.17.1 – 1.20.4 | `Component`、`SavedData`、`DeferredRegister` |
| D | 1.20.6 – 26.x、NeoForge | 组件化改造、`DataAttachment` |

**开始时只做世代 C 的 1.20.1 Forge。** 其他世代是后续按需增加，不是现在的工作量。

### 8.6 能力适配（可选）

- 一律 `compileOnly` + `ModList.get().isLoaded(...)` 守卫。
- **触碰第三方类的代码必须隔离进独立类**，确认加载后才首次触碰，否则类加载即 `NoClassDefFoundError`。
- 公开 API 只用自家接口（`ResourceStorage`），**不把 `IItemHandler` 写进 core 签名**——1.21/NeoForge 换成 `Capabilities.ItemHandler` 与 `DataAttachment`，写进 core 会全断。

---

## 9. 加载器与客户端

### 9.1 加载器层

| 必须留在这一层 | 原因 |
|---|---|
| 注册（`DeferredRegister` / `Registry.register`） | 各加载器 API 不同 |
| 事件订阅 | 总线模型不同 |
| 网络（`SimpleChannel` / `ServerPlayNetworking`） | 实现不同 |
| Capability / `DataAttachment` | 模型不同 |
| 配置（`ForgeConfigSpec` / Cloth） | 实现不同 |
| 资源与模型加载、Mixin 元数据 | 打包格式不同 |

**1.20.1 的关键约束**：多加载器共享 core 时**必须统一 Mojmap**（Fabric 侧用 `loom.officialMojangMappings()`），否则 yarn 与 mojmap 的源码无法共用。v1 完全没提，是实打实的坑。

### 9.2 链接器（交互以现有实现为准）

逐行核对 `ChannelLinkerItem` 的结果：

| 操作 | 行为 | 代码依据 |
|---|---|---|
| 潜行 + 右键节点 | 选中为源，写入物品 NBT（维度 + 坐标） | L45 只在潜行时接管 `onItemUseFirst` |
| 普通右键另一节点 | 已连接 → **断开**；未连接 → 连接 | L118 先试 `disconnect`，失败才 `connect` |
| 断开时的自动排除 | **只在 STORAGE ↔ ANCHOR 组合**写入排除表 | L121–L126 |
| 右键空气 | 清空选择 | L161 起的 `use()` |
| 跨维度点了旧选择 | 清空提示 | L101–L106 |

失败原因（现有 6 个 + 扩展 2 个）：

| 结果 | 含义 |
|---|---|
| `OK` / `ALREADY` / `CONFLICT` | 成功 / 已连接 / 违反约束 |
| `INVALID_PAIR` / `INVALID_NODE` / `SAME_NODE` | 类型不允许 / 不是节点 / 自连 |
| `FILTERED`（新） | 被过滤器拒绝 |
| `LIMIT_REACHED`（新） | 端点/网络上限 |

**原版行为坑（现有代码已踩过并解决）**：原版在潜行时会跳过物品的 `useOn`，所以方块端必须提供兜底交互入口（`ChannelLinkerItem.handle` 被 endpoint 方块复用）。通用链接器必须把这条写进实现约定。

### 9.3 声明式 GUI

```java
public final class NodeScreenSpec {
    public final List<TabSpec> tabs;
    public final int rateMax;
    public final int rangeMax;
    public final boolean hasAutoScan;
}

public final class FieldSpec {
    public final FieldId id;
    public final LocalizedText label;
    public final FieldKind kind;   // INT_SIGNED / INT_POSITIVE / BOOLEAN / ENUM
    public final int min, max, defaultValue;
}
```

现有 GUI 的实际形态是 **491 行手绘代码、7 个 `EditBox`、2 个页面**。新设计把这些描述成数据：

| 现有控件 | 对应 `FieldSpec` |
|---|---|
| `rateField` | `FieldId.RATE`, `INT_SIGNED` |
| `reachX/Y/ZField` | `FieldId.RANGE_X/Y/Z` |
| `offsetX/Y/ZField` | `FieldId.OFFSET_X/Y/Z` |
| `showRange` 开关 | `ButtonSpec(TOGGLE_SHOW_RANGE)` |
| 启用/停用 | `ButtonSpec(TOGGLE_ENABLED)` |
| 应用 | `ButtonSpec(APPLY)` |

**四页签是目标形态，不是 v0.1 的要求**：状态 / 连接 / 过滤 / 设置。v0.1 只做"设置"与"运行"两页，与现有等价；"连接"页 v0.2，"过滤"页 v0.3。

**边界**：库提供布局、控件、分页、滚动、状态同步；消费者只提供底板贴图、颜色、图标、语言键。GUI 不得直接写数据，统一走 `NodeSettings` setter。

### 9.4 渲染

- 显式边一色、自动边一色，自动边可开关。
- 选中节点描边/高亮。
- 范围框按**实际扫描的 reach/offset** 绘制，不画默认半径。
- 断源、满缓冲、被过滤的边用不同颜色或闪烁。
- 客户端只接收当前维度、玩家附近的摘要（见 8.4），不整图同步。

---

## 10. 扩展点

| 扩展点 | 接口 | 用途 |
|---|---|---|
| 节点类型 | `NodeType` 注册 | 新增任何网络节点 |
| 连接策略 | `ConnectPolicy` | 自定义什么类型能连、朝哪连 |
| 传输规则 | `TransferRule` | 推/拉/存/中继/无线/维持存量 |
| 过滤器 | `NodeFilter` | 类型/方块/标签/维度/owner/自定义 |
| 资源 | `ResourceKey` + `ResourceStorage` | 新增资源**不新增网络类** |
| 网络服务 | `TopoService` 注册表 | 给网络挂自己的服务，网络不做上帝类 |
| GUI 页签 | `TabSpec` 扩展 | 消费者加自己的页面 |
| 诊断项 | `IssueKind` 扩展 | 消费者报告自己的问题类型 |

`TopoService` 参考 AE2 的 `GridServices.register(...)`（已核实是公开 API），但**不绑定任何玩法语义**——AE2 的服务离开 ME 网络无意义，Topolib 的服务接口放在 api，任何 NodeType 都能挂。

---

## 11. 工程、分发与版本

### 11.1 分发形态

| 用途 | 方式 | 后果 |
|---|---|---|
| **库自身发布** | **只发 Maven 坐标**（自建 / Cloudsmith / Maven Central） | 下游编译期可用 |
| **下游打包** | 由**下游各自** `jarJar`，写**版本区间** `[1.0,2.0)` | 玩家不用多装 jar |
| 可选集成（JEI/GT/Mekanism） | `compileOnly` + `isLoaded` 守卫 | 玩家自装，缺失时降级 |
| 强制前置 | `implementation` | **不要用**，玩家少装即 `NoClassDefFoundError` |

三条硬事实：

1. **jarJar 必须写版本区间，不能 pin 死。** 区间无交集时 Forge 在启动阶段直接 `EarlyLoadingException`（日志键 `fml.dependencyloading.conflictingdependencies`），游戏起不来。
2. **GitHub Packages 即使公开也要 PAT 才能拉取**，不能当公开 Maven 源。
3. 多个 mod jarJar 同一库、区间有交集时只加载一份——这正是我们要的。`mods.toml` 用 `[[dependencies.bandybus_topolib]]` + `mandatory=false` + `versionRange` 声明软依赖。

### 11.2 版本矩阵与发布

- **一个 MC 世代一个分支**（CyclopsCore 的 `master-1.20-lts` / `master-1.21-lts` 做法）。分支各自发独立坐标。
- **`topolib-graph` / `api` / `core` 不分分支**——它们是同一个坐标、同一份 jar，覆盖所有版本。
- MC 版本超过 3 个、分支维护成本压不住时再引入 Stonecutter / Preprocessor。**现在不引入**：Forge 1.20.1（ForgeGradle 6）与 NeoForge 1.21.1（ModDevGradle）的工具链差异会让单分支方案很痛。
- **SemVer**：`MAJOR` = 破坏性变更；`MINOR` = 新增能力；`PATCH` = 修复。`0.x` 允许 minor 破坏但要写迁移说明。
- **License**：Apache-2.0。
- **CI**：① graph/api/core 单测；② 静态检查 I7/I8/I9/I10（不得含 `net.minecraft` / 加载器 import）；③ 每个加载器模块各跑一次 `gradlew build`。

### 11.3 Java 版本

| 模块 | `--release` | 理由 |
|---|---|---|
| `topolib-graph` / `api` / `core` | **8** | 覆盖 1.7.10 → 26.x 全部 MC 版本 |
| `topolib-mc` / 各加载器 | 跟随所服务的 MC 版本 | 1.20.1 用 17 |

**代价（要说清楚）**：核心三层不能用 `record` / `sealed` / `var` / 文本块 / `List.of`，值类型要手写 `equals`/`hashCode`/`toString`，大约多 10%–15% 行数。换来的是核心一份通吃全部版本。

---

## 12. 测试策略

> v1 只有一个 `topolib-test` 模块，没有测试方法。本版把测试当一等公民——**graph / api / core 都不含 Minecraft 代码，可以在纯 JVM 里毫秒级验证**，这是整个项目最便宜的信心来源。

### 12.1 三层测试

| 层 | 测试类型 | 环境 | 覆盖 |
|---|---|---|---|
| graph / api / core | JUnit 5 + 性质测试 | 纯 JVM | 连通性、分配、空间索引、结算、序列化 |
| `topolib-mc` | JUnit（部分）+ 内存 `WorldAccess` | 纯 JVM | 转换器、存档编解码 |
| 加载器 + client | GameTest / 手动冒烟 | 真实游戏 | 注册、同步、GUI、渲染 |

### 12.2 Oracle 对拍

每个动态结构配一个"慢但显然正确"的实现：

| 被测 | Oracle | 断言 |
|---|---|---|
| 增量连通性 | 每步全量 BFS | 分量划分完全相同 |
| 空间索引范围查询 | `O(n²)` 暴力距离过滤 | 结果集合相同 |
| 水位法分配 | 贪心平均分配 | `Σ分配 ≤ 可用量` 且未饱和端点份额相差 ≤ 1 |

随机生成 1000 组操作序列，固定 seed，逐组比对。

### 12.3 性质测试

- **守恒（I1）**：随机供给/需求/容量，断言 `Σ输出 ≤ Σ输入 + 缓冲差`。
- **确定性（I2）**：同 seed 跑两遍，序列化结果字节相同。
- **身份稳定（I3）**：改名前后断连/重连行为一致。
- **数据保留（I6）**：未知字段写入→读出→写回，字节不变。
- **边界**：零节点、单节点、自环、多重边、容量 0、`Long.MAX_VALUE` 溢出。

### 12.4 集成测试（`topolib-test`）

五种节点（source / sink / relay / tx / rx），验证：未装任何附属时库能独立加载、不注册方块物品、不报错；连接/断开/自动扫描/排除；存档重载后状态不丢。

### 12.5 性能门槛

| 场景 | 规模 | 门槛 |
|---|---|---|
| 加边 | 10,000 节点 | `p99 < 50 µs` |
| 删边（非桥） | 10,000 节点 | `p99 < 50 µs` |
| 删边（桥） | 10,000 节点 | `p99 < 2 ms` |
| 范围查询 | 10,000 节点 | `p99 < 100 µs` |
| 单网络结算 | 1,000 端点 | `p99 < 1 ms` |

---

## 13. 迁移路线

### 13.1 为什么 v0.1 只接 Ars

| 消费者 | 发布状态 | 存档兼容负担 |
|---|---|---|
| **Ars Nouveau 附属** | **未发布**（GitHub 上无此仓库） | **零** |
| Botania 附属 | 已发 6 个版本 | 旧存档连接数据必须迁移 |
| Mekanism 附属 | 已发 8 个版本 | 同上（且它是"接管式"机器，网络很薄） |

先接到**没有存档包袱**的 Ars 上，是最省的验证路径。Botania 放 v0.2 并配迁移器。

### 13.2 现有代码 → 库的映射

| 现有（Ars 1.20.1） | 行数 | 去向 |
|---|---|---|
| `grid/SourceNetworkData` | 860 | 图结构 → `graph`；网络/缓冲/身份 → `core`；`SavedData` → `mc` |
| `SourceNetworkData.planEdges` | 27 | → api 的 `ConnectPolicy`（声明式） |
| `SourceNodeKind` 枚举 | 7 | → 消费者侧注册的 `NodeType` |
| `network/ModNetwork` | 565 | → 收敛为 3 个参数化包（8.4） |
| `client/screen/SourceEndpointScreen` | 491 | → `topolib-client` 通用 Screen + `NodeScreenSpec` |
| `client/SourceLinkRenderer` | 277 | → `topolib-client` 通用渲染 |
| `item/ChannelLinkerItem` | 215 | → `topolib-client` 通用链接器（交互见 9.2） |
| `device/SourceDeviceSettings` | 149 | → api 的 `NodeSettings` |
| `block/entity/SourceWellTile` / `SourceBeaconTile` / `SourceAnchorTile` | 各 200–270 | → 实现 `NodeHost`，逻辑迁到 `TransferRule` |
| `util/SourceTileHelper` | — | → `ForeignNodeProvider` |

**Ars 侧最终剩下的代码**：节点类型注册、贴图/模型/语言、`TransferRule` 具体实现、`ResourceStorage` 适配器。现有 `src/main/java` 实测约 6,100 行（52 个文件），预计降到 2,000 行以内。

### 13.3 存档迁移（v0.2 · Botania）

Botania 的 `grid/ManaNetworkData` 与 Ars 版 89% 相同（819 行 vs 860 行，方法名 51/51 相同），替换路径一致。

**迁移器映射：**

```text
旧档：infwhat_botania_mana_network   (Nodes / Edges / Buffers[name→mana])
新档：bandybus_topolib_topology_v1   (networks / nodes / links)
```

- 旧 `names: Map<NodeKey,String>` → 新 `NetworkId`：按名字分组，每组分配一个 id（确定性：按名字字典序）；
- 旧 `buffers: Map<String,Long>` → 新 `Network.buffer`；
- 旧 `outgoing`/`incoming` 两张表 → 新有向边；
- 旧 `auto` 标记 → 新 `EdgeAttrs.auto`；
- 迁移后写 `dataVersion = 1`，并保留旧 tag 一次（写在同文件的 `legacy` 子 tag 里），防止迁移错误不可逆。

**规则：降级不覆盖。** 代码版本低于存档版本时拒载并保留原文件。

---

## 14. 里程碑与验收

| 里程碑 | 内容 | 验收标准 | 估时 |
|---|---|---|---|
| **M0** | `topolib-graph`：图、连通性、空间索引、水位法分配、快照 | 单测 + oracle 对拍全绿；JMH 达 12.5 门槛；CI 检查零依赖 | 2 周 |
| **M1** | `topolib-api` + `topolib-core`：自有类型、NodeType/ConnectPolicy、注册表、结算管线、扫描、诊断；`WorldAccess`/`DataStore` 用内存实现 | 纯 JVM 跑通"两个节点连接 → 结算 → 断开"；存档编解码往返一致 | 3 周 |
| **M2** | `topolib-mc` + `topolib-forge`：转换器、`SavedData`、三个包、注册 | `topolib-test` 五种节点能连/断/扫描；存档重载不丢 | 3 周 |
| **M3** | `topolib-client`：通用 Screen、链接器、光束 | 测试 mod 里能开 GUI、连/断、看到光束；服务端校验生效 | 3 周 |
| **M4** | **Ars 接入**：按 13.2 逐项替换 | Ars M1 功能 8/8 不回退；实机冒烟通过 | 3 周 |
| **M5** | Botania 接入 + 存档迁移器 | 旧档迁移后连接/缓冲不丢；1.18.2 / 1.20.1×2 三个工程替换 | 3 周 |
| **M6** | v0.2 能力：多端口、边级/网络级过滤、事件 API、诊断页、`/topolib` 命令 | 每项独立验收 | 待评估 |
| **M7** | v0.3：PACKET 模式、多资源、路由策略、图 GUI | 待评估 | 待评估 |

**v1.0 判定**：M0–M5 全部通过，API 经两个真实消费者验证过一个周期，才对外冻结。

**并行约束**：M0 与 M1 可并行（M1 依赖 graph 接口而非实现）；M2 必须等 M1；M4 必须等 M2+M3。

---

## 15. 风险登记

| # | 风险 | 影响 | 缓解 |
|---|---|---|---|
| 1 | **过度抽象**：为未知消费者设计接口 | API 臃肿、拖延 | 每个接口先有 1 个真实消费者；`topolib-test` 当第二消费者压接口 |
| 2 | **自有类型转换成本失控** | 消费者每处都要写转换样板 | 转换器集中在一处；提供 `NodeHost` 默认实现减少样板；把"转换只出现在边界"写进约定 |
| 3 | **通用 GUI 变成"万能表单"** | 难看、难用 | `NodeScreenSpec` 只开放有限字段类型；允许消费者加自定义页签逃生舱 |
| 4 | **性能塌方**：全图扫描 | 服务器卡顿 | 批量变更 + 脏标记 + tick 预算；JMH 门槛进 CI |
| 5 | **加载器渗透**：core 混进 Forge 类 | NeoForge 支援重写 | CI 静态检查 import（I7/I9/I10） |
| 6 | **存档迁移出错** | 玩家网络数据丢失 | 迁移前保留 `legacy` 子 tag；降级不覆盖；迁移器有单测 |
| 7 | **ABI 不稳定**：0.x 频繁破坏 | 消费者返工 | 0.x 下消费者锁 `[0.N,0.N+1)`；标注 `@Internal` |
| 8 | **外部容器识别误判** | 错误断开玩家链接 | 校验周期放宽；失效前二次确认 |
| 9 | **jarJar 版本冲突** | 下游装一起崩服 | 只用版本区间；发布说明写清兼容范围 |
| 10 | **Java 8 语法限制降低可读性** | 核心代码冗长 | 接受；值类型可用代码生成或统一模板；不为此放弃跨版本 |
| 11 | **单人维护带宽** | 项目烂尾 | 严格分期；M0–M3 不追求功能完整；每期可独立交付 |

---

## 16. 与 v1 的差异对照

| # | v1 | 本版 | 理由 |
|---|---|---|---|
| 1 | api 不得含 MC 类（§15），但 §14 实际用了 `Component`/`BlockState` | **api 严格零 MC 依赖**，用自有类型 + `topolib-mc` 转换器 | 自相矛盾必须消除；且这是跨版本的前提 |
| 2 | 5 模块，图算法与 `SavedData` 混在 core | **7 模块**：graph / api / core / mc / 加载器 / client / test | 核心三层零 MC，才能一份通吃 |
| 3 | v0.1 范围三处不一致 | **里程碑表统一定义**，M0–M5 为 v1.0 | 可估算、可验收 |
| 4 | `ResourceStorage` 用 `long` 但 §19 否定 | **连续流 `long`；PACKET 用独立 `PacketStorage`** | 与真实实现一致；语义扩展不进核心签名 |
| 5 | 链接器：潜行右键断开 | **普通右键断开；自动排除只对 STORAGE↔ANCHOR** | 与实测代码一致 |
| 6 | 过滤只有单节点签名 | **`canConnect(a,b)` + `accepts(key)`** | 连接是成对的 |
| 7 | 未识别"身份 = 名字" | **`NetworkId` 与 `displayName` 分离** | 改名不牵动缓冲；合并/拆分确定化 |
| 8 | 未识别非确定性 | **禁止 RNG/时钟；平票按 `min(id)`** | 可测试、可复现 |
| 9 | §21 调研含不成立断言 | **按源码核实后重写** | RS2 无控制器要求、缓存不在 `INetwork`；Pipe Graph 无源码 |
| 10 | 无存档迁移 / 分发 / 测试 / 工期 / License | **各补一节** | 可直接开工 |
| 11 | 三支点"拒绝每资源一套网络类" | **保留**，且有 Mekanism 源码佐证 | `EnergyNetwork/FluidNetwork/ChemicalNetwork/HeatNetwork` 确实各一套 |
| 12 | 三支点"服务化 + 休眠 + 批处理" | **保留**，补上 `PathingService.repath()` 延迟重算的证据 | AE2 已核实 |
| 13 | 三支点"规则/过滤/诊断/频道都是一等 API" | **保留**，频道推迟到 v0.3 | 当前两个消费者无频道需求 |
| 14 | 未讨论 Java 版本 | **核心 `--release 8`** | 覆盖 1.7.10 → 26.x 的关键前提 |

---

## 17. 代码层面的实证依据（本机实测）

本文档若干决定来自对现有两个附属的直接测量：

| 事实 | 数值 | 用途 |
|---|---|---|
| Ars `SourceNetworkData` | **860 行** | 拆分工作量基线 |
| 其中 MC 类型使用 | `BlockPos` 37、`ServerLevel` 30、`Level` 81、`CompoundTag` 15 | 证明"api 含 MC 类"会把版本钉死（第 4 节） |
| `planEdges` 硬编码表 | 9 个类型组合 | 证明声明式模型等价（6.2） |
| `connect()` 内 `rebuild()` | 2–3 次 | 证明需要 `beginBatch/endBatch`（5.1） |
| 非确定性来源 | `pickMost` / `pickLargest` / `freshName` 用 `ThreadLocalRandom` | 证明需要 I2（5.6） |
| 缓冲索引方式 | `Map<String, Long>`，按显示名 | 证明需要 `NetworkId`（6.3） |
| 存档无 `dataVersion` | 无 | 证明需要 I6（8.2） |
| 现有 GUI | 491 行、7 个 `EditBox`、2 页 | 证明声明式 GUI 的收益（9.3） |
| 现有网络包 | 11 个，含 5 个重叠的设置包 | 证明需要收敛（8.4） |
| 链接器 | 215 行、6 个结果码 | 9.2 的交互表来自逐行核对 |
| Botania 网格版本分布 | 6 工程 5 变体；1.18.2 与 1.20.1×2 几乎相同；1.12.2↔1.16.5 差约 1,000 行 | 证明老代不该强行统一（13.3） |
| Ars 源码规模 | `src/main/java` 约 6,100 行 / 52 文件 | 迁移后预估（13.2） |

### 17.1 `Topology` 门面拆分（2026-12-02）

公开 API 保持不变，实现按职责拆成同包 package-private 协作类：

| 类 | 行数 | 职责 |
|---|---:|---|
| `Topology` | 1699 | 公开门面：注册/连接/查询/诊断/事件/批处理入口 |
| `TopologyPersistence` | 661 | NBT 编码、未知字段/孤儿节点保留、版本校验 |
| `TopologySettlement` | 961 | 结算、拉/推、水位分配、损耗与守恒 |
| `TopologyScanner` | 184 | 范围扫描、自动边回收、排除表 |

拆分前 `Topology.java` 3079 行；公开方法声明 52 条，拆分前后不变。
`Topology` 不再直接持有持久化根/孤儿集合，也不直接实现结算与扫描循环。

---

## 18. 参考来源

### 18.1 前辈架构（已按源码核实）

| 来源 | 核实结论 |
|---|---|
| [AE2 `Grid.java`](https://raw.githubusercontent.com/AppliedEnergistics/Applied-Energistics-2/main/src/main/java/appeng/me/Grid.java) | Grid 由 `GridNode` 自动组建/解散，构造器 `private Grid(GridNode center)` |
| [AE2 `GridServices`](https://appliedenergistics.org/javadoc/appeng/api/networking/GridServices.html) | 服务注册是公开 API，附属可注册自己的服务 |
| [AE2 `PathingService.java`](https://raw.githubusercontent.com/AppliedEnergistics/Applied-Energistics-2/main/src/main/java/appeng/me/service/PathingService.java) | `repath()` 延迟到 server end tick 统一重算 |
| [Mekanism `EnergyNetwork.java`](https://raw.githubusercontent.com/mekanism/Mekanism/26.3/src/main/java/mekanism/common/content/network/EnergyNetwork.java) | 每种资源一个 Network 子类；`tickEmit` 走模拟→分配→提交 |
| [Mekanism `Target.java`](https://raw.githubusercontent.com/mekanism/Mekanism/26.3/src/main/java/mekanism/common/lib/distribution/Target.java) | `sendPossible` → `shiftNeeded` → `sendRemainingSplit` |
| [RS2 `NetworkBuilderImpl.java`](https://raw.githubusercontent.com/refinedmods/refinedstorage2/develop/refinedstorage-network/src/main/java/com/refinedmods/refinedstorage/api/network/impl/NetworkBuilderImpl.java) | **不检查控制器**——"必须有控制器"是玩法策略，不是拓扑不变量 |
| [XNet `ChannelInfo.java`](https://raw.githubusercontent.com/McJtyMods/XNet/26.3_neo/src/main/java/mcjty/xnet/modules/controller/ChannelInfo.java) | `MAX_CHANNELS = 8`，频道有类型 |
| [XNet `NetCableBlock.java`](https://raw.githubusercontent.com/McJtyMods/XNet/26.3_neo/src/main/java/mcjty/xnet/modules/cables/blocks/NetCableBlock.java) | 线缆无 TileEntity，拓扑可完全外置于方块实体 |
| [LaserIO cards](https://github.com/Direwolf20-MC/LaserIO/tree/main/src/main/java/com/direwolf20/laserio/common/items/cards) | 卡片决定资源类型，Insert/Extract/Stock/Sensor 四种模式 |
| [Nodeworks `WirelessBroadcastRegistry.kt`](https://raw.githubusercontent.com/damienfamed75/nodeworks/main/common/src/main/kotlin/damien/nodeworks/network/WirelessBroadcastRegistry.kt) | 跨维度以 `(dimension, pos)` 配对；MIT |

**未能核实、因此不作为设计依据**：Pipe Graph 三条（无公开源码）、XNet 的 32 频道上限、LaserIO 的 16 色频道、RS2 的 `markDirty` 局部重建。

### 18.2 分层模型（WorldEdit 的实证）

| 来源 | 结论 |
|---|---|
| [WorldEdit API 概览](https://worldedit.enginehub.org/en/latest/api/) | 提供平台无关的接口与类 |
| [WorldEdit Adapters](https://worldedit.enginehub.org/en/7.2.20/api/concepts/adapters/) | core 不使用任何平台的 API 类型，平台库只提供 adapter |
| [`Platform` 接口（worldedit-core 7.4.6）](https://docs.enginehub.org/javadoc/com.sk89q.worldedit/worldedit-core/release/com/sk89q/worldedit/extension/platform/Platform.html) | 平台抽象的实际形态 |

**注意**：即使如此，WorldEdit 仍然**一个 MC 版本一个构建**。它做到的是"一份 core 源码 + 每版本 adapter"，不是"一个 jar 通吃"。Topolib 的目标与此一致。

### 18.3 图与算法

- [Guava `GraphsExplained`](https://github.com/google/guava/wiki/GraphsExplained)：`Graph` / `ValueGraph` / `Network` 三层表示；算法只收 `SuccessorsFunction`
- [JGraphT User Overview](https://jgrapht.org/guide/UserOverview)：`GraphTypeBuilder`、`GraphSpecificsStrategy`、算法集中在 `org.jgrapht.alg.interfaces`
- [Dynamic connectivity（Wikipedia）](https://en.wikipedia.org/wiki/Dynamic_connectivity)：并查集只支持增量；HLT 全动态 `O(log²n)`；工程折中是"生成森林 + 小侧 BFS"
- [Max-min fairness](https://en.wikipedia.org/wiki/Max-min_fairness)：水位法分配的依据
- [Deficit round robin](https://en.wikipedia.org/wiki/Deficit_round_robin)：曾考虑但未采用，原因见 5.4
- [Teschner et al., 2003](https://cgl.ethz.ch/Downloads/Publications/Papers/2003/Tes03/Tes03.pdf)：空间哈希网格的实践依据

### 18.4 Minecraft 工程

- [Jar-in-Jar（ForgeGradle 6）](https://docs.minecraftforge.net/en/fg-6.x/dependencies/jarinjar)：`jarJar(...)`、版本区间、`metadata.json`
- [`JarInJarDependencyLocator`（1.20.x）](https://github.com/MinecraftForge/MinecraftForge/blob/1.20.x/fmlloader/src/main/java/net/minecraftforge/fml/loading/moddiscovery/JarInJarDependencyLocator.java)：运行时协商与 `jij:` 挂载
- [Saved Data（Forge 1.20.1）](https://docs.minecraftforge.net/en/1.20.1/datastorage/saveddata/)：`computeIfAbsent(load, create, name)`、`setDirty()`、overworld 共享
- [The Capability System（Forge 1.20.1）](https://docs.minecraftforge.net/en/1.20.1/datastorage/capabilities/)：`RegisterCapabilitiesEvent`、`ForgeCapabilities`、`LazyOptional`
- [CyclopsCore](https://github.com/CyclopsMC/CyclopsCore)：`loader-common` / `loader-forge` / `loader-fabric` / `loader-neoforge` 的模块划分
- [Stonecutter 多加载器指南](https://stonecutter.kikugie.dev/wiki/v2/guides/tips/multiloader)：何时才需要单分支多版本

---

## 19. 待裁决

1. **是否在 M1 就引入"第三消费者"作为接口压力测试。** 当前只有 Botania 与 Ars，且两者 89% 相同——反推的接口可能只服务"魔源/Mana"这一类。建议用 `topolib-test` 造一个和两者都不像的节点（多口中继或包裹式传输）压接口，成本约 3 天。
2. **频道（channel）能力进不进 v0.2。** XNet 的频道模型（类型 + 命名 + 发布）对"一个网络传多种东西"有价值，但当前两个消费者都是单资源。建议推迟到第三个消费者出现时评估。
3. **`topolib-mc` 的世代优先级。** 当前只规划世代 C（1.17.1–1.20.4）。若要覆盖 1.12.2 或 1.7.10，需要额外的世代适配器——要不要在 M5 之后排进来？

---

*文档版本：v2.1 · 2026-11-27*
