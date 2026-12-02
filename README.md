# BandyBus's Topolib

![Topolib cover](docs/topolib-cover.png)

> 通用节点拓扑引擎 · 一个**库模组**，不是一个内容模组

**它不添加方块、物品、配方、生物或玩法。** 它为别的模组提供"网络"这件东西的基础设施：节点、连接、连通性、资源流动，以及让这些东西看得见、查得清的界面与诊断。

> **要给自己的模组接这个库？先读 [USAGE.md](USAGE.md)。**
> **公共 API 范围与冻结策略？看 [API.md](API.md)。**
> **多版本适配器怎么排？看 [ADAPTERS.md](ADAPTERS.md)。**
> **要监听节点/连接/网络/结算？看 [EVENTS.md](EVENTS.md)。**
> **游戏内自测怎么跑？看 [SELFTEST.md](SELFTEST.md)。**
> **正式版还差什么？看 [PORTING.md](PORTING.md)。**
> **接下来具体做什么？看 [ADAPTERS.md](ADAPTERS.md) 的版本矩阵。**

---

## 它解决什么问题

模组里凡是出现"网络"的地方——一根电缆接上另一根、一个魔力池给三个信标供能、一个终端要和八个仓库通信——背后都是同一类问题：

- 哪些点连在一起？连成的整体（网络）怎么识别、怎么合并、怎么拆分？
- 资源怎么从多个源公平地分给多个汇，且中途不凭空多出、也不丢失？
- 玩家怎么看得见连线？怎么做过滤、限速、限额？
- 出问题时怎么知道"哪一段堵了、哪个端点断了"？

大多数模组的做法是各自写一遍，而且写完就没法复用。Topolib 把这部分抽成一个可依赖的实现。

---

## 玩家视角

单独安装本模组时，玩家**看不到任何内容**。它的用途是被其他模组依赖。

但它并不是完全隐形的——消费者模组能启用它提供的这些可见能力：

| 可见部分 | 说明 |
|---|---|
| **网络连线** | 显式连接一种颜色、自动扫描出的连接另一种颜色 |
| **范围框** | 按真实的 reach / offset 绘制，不是画一个固定半径 |
| **通用界面** | 状态 / 连接 / 过滤 / 设置页，消费者只提供底图与文案 |
| **命令** | `/topolib inspect`、`network list`、`validate`、`stats` |
| **诊断** | 孤立节点、断掉的端点、满缓冲、堵塞边、环路、等级不匹配 |

对公共服务器管理员尤其有用：它回答的是"我这堆网络哪里坏了、哪里堵了"，而不只是"能不能传"。

---

## 开发者视角：能拿它盖什么

| 能力 | 适用场景 | 状态 |
|---|---|---|
| **连续流资源网络** | 魔源、Mana、FE / EU、蒸汽、流体管网 | 首个版本 |
| **包裹式物流** | 物品路由、按槽位堆叠、NBT 匹配 | 规划中 |
| **信号 / 频道网络** | 红石逻辑网、数据终端、传感器网络 | 规划中 |
| **纯图算法**（不涉及网络玩法） | 配方依赖图、进度解锁树、结构连通性 | 已可独立使用 |

### 什么场景**不该**用它

这类问题它帮不上忙，硬上反而更麻烦：

| 不该用 | 原因 |
|---|---|
| 只有两个点、拓扑永远不变 | 直接写两行代码比接库快得多 |
| 需要实体物理（传送带、矿车） | 那是实体运动，不是拓扑 |
| 需要世界编辑（批量改方块） | 明确非目标 |
| 单网络、固定连接、无自动发现 | 用不上动态连通性与合并/拆分 |

**它的价值上限等于网络的复杂度。** 网络越动态——自动发现、随时合并拆分、多端共享、跨维度——它越值钱；网络越静态，它越是负担。

---

## 技术形状

分成四层，**前三层不含一行 Minecraft 代码**：

| 层 | 依赖 | 说明 |
|---|---|---|
| `topolib-graph` | 零依赖纯 Java | 图表示、增量连通性、空间索引、公平分配 |
| `topolib-api` | 零依赖纯 Java | 角色、连接策略、过滤、资源抽象、自有值类型 |
| `topolib-core` | 零依赖纯 Java | 注册表、结算管线、自动扫描、诊断、Tick 调度 |
| `topolib-mc` + 加载器 + client | Minecraft | 类型转换、存档、同步、注册、界面、渲染 |

这样分带来三个可验证的好处：

1. **引擎能脱离游戏跑单元测试** —— 毫秒级验证，不需要启动 Minecraft。
2. **核心一份代码覆盖全部 Minecraft 版本** —— 只有适配层按世代分叉。
3. **换加载器不用重写业务** —— NeoForge / Fabric 只需新的适配层。

设计与算法选型见 [DESIGN.md](DESIGN.md)。

---

## 开发状态

**0.2.0-beta.3，实验阶段。** 核心、Forge 1.20.1、Fabric 1.20.1 和 NeoForge 1.21.1 已可用；
Forge 1.12.2 有真实 Botania 容器消费者；Forge 1.16.5/1.18.2/1.19.2 与 Fabric 1.21.1 已有服务端线。
结算使用**严格节点本地缓冲 + 边**模型（容器是外部端点，网络缓冲只用于无线）。

| 部分 | 状态 |
|---|---|
| 图内核 / 结算 / 扫描 / 诊断 / 持久化 | 已实现，核心测试覆盖 |
| Forge 1.20.1 | 完整：注册、发现、存档、链接器、GUI、命令、配置、Ars 消费者 |
| Forge 1.12.2 | 完整：独立工程、GUI/网络、Botania 真实容器消费者 |
| Forge 1.16.5 | 完整代码；服务端自测 + 真实客户端 /topolib test / SetFilter 回包已验证 |
| Forge 1.18.2 / 1.19.2 | 服务端/存档/命令/自测；发现/GUI/网络未迁移 |
| NeoForge 1.21.1 | 完整代码 + 真实客户端回包；消费者待接 |
| Fabric 1.20.1 | 完整代码 + 真实客户端回包 |
| Fabric 1.21.1 | 服务端/存档/发现/命令/链接器/payload/GUI；真实客户端回包已验证 |
| 1.7.10 / 1.6.4 / 26.x | 未开始 |
| 多资源网络 | 未实现（一网一资源） |

接入手册：[USAGE.md](USAGE.md)；版本清单：[VERSION_MATRIX.md](VERSION_MATRIX.md)；多版本/加载器：[PORTING.md](PORTING.md) + [ADAPTERS.md](ADAPTERS.md)；公共 API：[API.md](API.md)；事件：[EVENTS.md](EVENTS.md)；性能：[BENCHMARKS.md](BENCHMARKS.md)；设计：[DESIGN.md](DESIGN.md)。

---

## 依赖方式（开发者）

**JitPack**（按 tag 构建，公开可用）：

```groovy
repositories {
    maven { url = "https://jitpack.io" }
}

dependencies {
    // 仅编译可见；运行期由玩家安装 topolib-forge jar
    compileOnly "com.github.chencheng2488-del:Bandybus-Topolib:v0.2.0-beta.3"
}
```

**mavenLocal**（本地调试 / 自己打 jarJar 时）：

```bash
./gradlew :topolib-forge:publishToMavenLocal
```

```groovy
dependencies {
    compileOnly "com.bandybus.topolib:topolib-forge:0.1.0"
}
```

> 目前只发布自包含的 `topolib-forge`：graph/api/core/mc 的 class 已经并进这个 jar，
> 不需要单独依赖 `topolib-api`。alpha 阶段请让玩家直接安装 jar；
> `jarJar` 的版本区间等 0.1.0 稳定发布后再启用。

在 `mods.toml` 里声明为**软依赖**：

```toml
[[dependencies.yourmodid]]
    modId = "bandybus_topolib"
    mandatory = false
    versionRange = "[<version>,<next-major>)"
    ordering = "AFTER"
    side = "BOTH"
```

---

## 兼容矩阵

| Minecraft | 加载器 | 状态 |
|---|---|---|
| 1.12.2 | Forge | ✅ 可用；Botania 消费者已验证 |
| 1.16.5 | Forge | ✅ 服务端/自测/真实客户端 GUI + SetFilter 回包已验证 |
| 1.18.2 | Forge | 🟡 服务端/存档/命令/自测；表现层未做 |
| 1.19.2 | Forge | 🟡 服务端/存档/命令/自测；表现层未做 |
| 1.20.1 | Forge | ✅ 参考实现；Ars 消费者已验证 |
| 1.20.1 | Fabric | ✅ 真实客户端回包已验证 |
| 1.21.1 | NeoForge | ✅ 真实客户端回包已验证；消费者待接 |
| 1.21.1 | Fabric | ✅ 真实客户端回包已验证 |
| 1.19.2 | Fabric | ✅ 服务端/存档/命令 + 真实客户端 GUI/网络回包 |
| 1.18.2 | Fabric | ✅ 服务端/存档/命令 + 真实客户端 GUI/网络回包 |
| 1.7.10 / 1.6.4 | Forge | ⬜ 未开始 |
| 26.x | NeoForge/Fabric | ⬜ 待确认 |

核心三层（graph / api / core）本身是 Java 8 字节码，可覆盖从 1.7.10 到最新版本；限制在**适配层**——每个 MC 世代需要一份 `topolib-mc`。上表只列当前实际存在的适配器，不代表远期能力承诺。

---

## 许可

[Apache License 2.0](LICENSE)

---

## English

**BandyBus's Topolib** is a general-purpose node topology engine for Minecraft mods. It is a **library**, not a content mod — it adds no blocks, items, recipes or gameplay.

It provides what every "network" in a mod needs underneath: nodes and links, incremental connectivity, fair resource distribution, filtering, auto-discovery, a generic UI, and diagnostics that answer *"which part of my network is broken or saturated"* rather than just *"can it transfer"*.

The core is split into four layers, and the first three contain **no Minecraft code at all** — pure Java 8, zero dependencies:

- `topolib-graph` — graph representation, incremental connectivity, spatial index, fair allocation
- `topolib-api` — roles, connect policies, filters, resource abstraction, own value types
- `topolib-core` — registry, settlement pipeline, auto-scan, diagnostics, tick scheduling
- `topolib-mc` + loaders + client — type conversion, persistence, sync, registration, UI, rendering

This makes the engine testable without launching the game, and keeps a single copy of the core across all Minecraft versions — only the adapter layer forks per generation.

**Status: 0.2.0-beta.3, public API frozen (2026-11-29).** Core, Forge 1.20.1, Fabric 1.20.1, Fabric 1.21.1, Forge 1.19.2, Forge 1.18.2, Forge 1.16.5, Forge 1.12.2 and NeoForge 1.21.1 adapters exist. The first real consumer (an Ars Nouveau add-on) runs the full node → link → transfer → scan → save → GUI path. Per-node-buffer settlement is implemented (see [ADAPTERS.md](ADAPTERS.md) for the current matrix). See [USAGE.md](USAGE.md) for the integration guide, [API.md](API.md) for the frozen API, and [DESIGN.md](DESIGN.md) for the design.

Licensed under Apache License 2.0.
