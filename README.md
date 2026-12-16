# BandyBus's Topolib

![Topolib cover](./docs/cover.png)

> 通用节点拓扑引擎 · 一个**库模组**，不是一个内容模组

**它不添加独立玩法内容。** 它为别的模组提供“网络”这件东西的基础设施：节点、连接、连通性、资源流动，以及让这些东西看得见、查得清的界面与诊断。部分适配器会注册一个调试用链接器；以对应版本的 `./docs/guides/ADAPTERS.md` / `./docs/status/SELFTEST.md` 为准。

> **文档索引：[docs/README.md](./docs/README.md)**；**贡献指南：[CONTRIBUTING.md](./CONTRIBUTING.md)。**  **要给自己的模组接这个库？先读 [USAGE.md](./docs/guides/USAGE.md)。**
> **公共 API 范围与冻结策略？看 [API.md](./docs/guides/API.md)。**
> **多版本适配器怎么排？看 [ADAPTERS.md](./docs/guides/ADAPTERS.md)。**
> **要监听节点/连接/网络/结算？看 [EVENTS.md](./docs/guides/EVENTS.md)。**
> **游戏内自测怎么跑？看 [SELFTEST.md](./docs/status/SELFTEST.md)。**
> **正式版还差什么？看 [PORTING.md](./docs/guides/PORTING.md)。**
> **接下来具体做什么？看 [ADAPTERS.md](./docs/guides/ADAPTERS.md) 的版本矩阵。**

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

单独安装本模组通常**没有独立玩法**。它的用途是被其他模组依赖；部分适配器会额外提供调试用链接器和 `/topolib` 命令。

已实现版本可能提供这些可见能力：

| 可见部分 | 说明 |
|---|---|
| **节点界面** | 状态、网络、缓冲、连接和过滤设置 |
| **链接器** | 右键节点 A，再右键节点 B，连接或断开 |
| **命令** | `/topolib status`、`/topolib test` |
| **诊断** | 节点数、网络数，以及各适配器已实现的检查项 |

界面、网络包和链接器的完整度按版本不同；以 [VERSION_MATRIX.md](./docs/status/VERSION_MATRIX.md) 和 [SELFTEST.md](./docs/status/SELFTEST.md) 为准。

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

## 节点与方块绑定

注册 `NodeType` 只声明“世界上存在这种节点”，并不会自动把某个方块变成节点。还需要声明方块/方块实体到 `TypeId` 的绑定规则：

```java
NodeRegistration.of(MANA_JAR)
        .resource(MANA)
        .linkRule(LinkRule.inbound(MANA_CABLE))
        .bindBlockEntity(ManaJarTile.class)
        .register();
```

也支持：

- `bindBlock(Block)`：没有方块实体的方块
- `bindResolver(...)`：自定义判定，例如按注册名或接口匹配

绑定后，发现层会在区块加载、方块放置、方块拆除时维护节点集合；方块本身不需要继承 Topolib 的类。跨模组绑定时要给可选模组做存在性判断，避免直接加载缺失的类。

Forge 1.7.10 已完成发现、链接器物品、GUI、`SimpleNetworkWrapper` 网络和真实客户端过滤回包。
Forge 1.6.4 已完成客户端 GUI/网络/链接器/过滤器/方向/持久化（真实客户端）；
Forge 1.21.1 已补齐完整 GUI/网络/Stack/过滤/链接器。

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

设计与算法选型见 [DESIGN.md](./docs/guides/DESIGN.md)。

---

## 开发状态

**1.0.0（已发布，23 个适配器 jar）。**

- 完整线：Forge 1.7.10 / 1.12.2 / 1.16.5 / 1.18.2 / 1.19.2 / 1.20.1 / 1.21.1；Fabric 1.16.5 / 1.18.2 / 1.19.2 / 1.20.1 / 1.21.1；NeoForge 1.20.1 / 1.20.4 / 1.20.6 / 1.21.1 / 1.21.4 / 1.21.8 / 1.21.11 / 26.1.2 / 26.2 / 26.3
- rc.2 已完成：GUI/Stack 方向 16/16、持久化 22/22（真实停服重启）；证据 `./docs/evidence/RC2_EVIDENCE.md`、`./docs/evidence/RC2_PERSISTENCE.md`
- Forge 1.21.1：完整线（GUI/网络/Stack/过滤/链接器，真实客户端回包 + 截图）；物品/容器可用；**标准流体不可用**（平台无 `IFluidHandler`/`FluidStack`/`FluidTank`，明确 N/A，不是未发现的问题）
- Forge 1.6.4：工具链/服务端/命令/存档/发现/GUI/网络/链接器/过滤器/方向/持久化均已完成（真实客户端）
- 多资源网络：未实现（一网一资源）

Forge 1.18.2 / 1.19.2 / 1.7.10 / 1.6.4 / 1.21.1 已经补齐 GUI/网络并完成真实客户端回包；1.6.4 还包含 Stack 方向、完整 NBT 持久化和链接器贴图/语言。1.0.0 已发布 23 个适配器 jar。具体状态以 [VERSION_MATRIX.md](./docs/status/VERSION_MATRIX.md) 为准。

结算使用**严格节点本地缓冲 + 边**模型（容器是外部端点，网络缓冲只用于无线）。

| 部分 | 状态 |
|---|---|
| 图内核 / 结算 / 扫描 / 诊断 / 持久化 | 已实现，核心测试覆盖 |
| Forge 1.12.2 | 完整：独立工程、GUI/网络、Botania 真实容器消费者 |
| Forge 1.16.5 | 完整代码 + 真实客户端回包 |
| Forge 1.18.2 / 1.19.2 | 完整代码 + 真实客户端 GUI/SetFilter 回包 |
| Forge 1.20.1 | 参考实现：注册、发现、存档、链接器、GUI、命令、配置、Ars 消费者 |
| Fabric 1.18.2 / 1.19.2 / 1.20.1 / 1.21.1 | 完整线；真实客户端回包已验证 |
| NeoForge 1.20.1 | 复用 Forge 1.20.1 层；服务端/存档/重载自测 + 真实客户端 GUI/命令打开；过滤回包未验收 |
| NeoForge 1.20.4 | 服务端、发现、链接器、GUI、过滤回包；真实客户端验证通过 |
| NeoForge 1.20.6 | 服务端、发现、链接器、GUI、过滤回包；真实客户端 + 引导自动跳过 |
| NeoForge 1.21.4 | 服务端、发现、链接器、GUI、过滤回包；真实客户端验证通过 |
| NeoForge 1.21.8 | 服务端、发现、链接器、GUI、过滤回包；真实客户端验证通过 |
| NeoForge 1.21.11 | Identifier + Codec SavedData、命令 + 发现（合成放置）通过；真实玩家/GUI/网络未验收 |
| NeoForge 26.1.2 | 命令 + 发现（合成放置）通过；真实玩家/GUI/网络未验收 |
| NeoForge 26.2 | 命令 + 发现（合成放置）通过；真实玩家/GUI/网络未验收 |
| NeoForge 26.3 | 命令 + 发现（合成放置）通过；真实玩家/GUI/网络未验收 |
| NeoForge 1.21.1 | 完整代码 + 真实客户端回包；消费者待接 |
| Forge 1.7.10 | 服务端、发现、链接器物品、GUI、网络、真实客户端过滤回包 |
| Forge 1.6.4 | 完整：GUI/网络/链接器/过滤器/方向/持久化，真实客户端验收 |
| Forge 1.21.1 | 物品/容器 + 拓扑基础；真实 jar 服务端 `[STACKTEST1211] moved=3 sink=3`；标准流体 N/A（Forge 1.21.1 无 `IFluidHandler` 等 API） |
| 多资源网络 | 未实现（一网一资源） |

接入手册：[USAGE.md](./docs/guides/USAGE.md)；版本清单：[VERSION_MATRIX.md](./docs/status/VERSION_MATRIX.md)；多版本/加载器：[PORTING.md](./docs/guides/PORTING.md) + [ADAPTERS.md](./docs/guides/ADAPTERS.md)；公共 API：[API.md](./docs/guides/API.md)；事件：[EVENTS.md](./docs/guides/EVENTS.md)；性能：[BENCHMARKS.md](./docs/guides/BENCHMARKS.md)；设计：[DESIGN.md](./docs/guides/DESIGN.md)；百科介绍：[docs/MOD_INTRO_zh_CN.md](./docs/MOD_INTRO_zh_CN.md)。

---

## 依赖方式（开发者）

JitPack 已发布：tag **`v1.0.4-fix`**，26 个模块（graph/api/core + 23 个适配器）。

```groovy
repositories { maven { url 'https://jitpack.io' } }
dependencies {
    modImplementation 'com.github.chencheng2488-del.Bandybus-Topolib:topolib-forge-1.20.1:v1.0.4-fix'
    implementation 'com.github.chencheng2488-del.Bandybus-Topolib:topolib-api:v1.0.4-fix'
}
```

完整坐标见 [docs/guides/JITPACK.md](docs/guides/JITPACK.md)。玩家仍推荐 GitHub Release / Modrinth 的成品 jar。

```text
GitHub Release:
https://github.com/chencheng2488-del/Bandybus-Topolib/releases

源码构建（以 Forge 1.20.1 为例）:
./gradlew :topolib-forge-1.20.1:build
```

开发期可以把对应版本的 jar 放入 `libs/`：

```groovy
dependencies {
    // 仅编译可见；运行期由玩家/整合包安装 Topolib
    compileOnly files("libs/BandyBus_Topolib_1.20.1-Forge-0.2.0-beta.4.jar")
}
```

在 `mods.toml` 里声明为**软依赖**：

```toml
[[dependencies.yourmodid]]
    modId = "bandybus_topolib"
    mandatory = false
    versionRange = "[0.2.0,0.3.0)"
    ordering = "AFTER"
    side = "BOTH"
```

> 各版本适配器是自包含 jar：`graph/api/core/mc` 的 class 已经并进适配器 jar，不需要单独依赖 `topolib-api`。1.0.0 已发布，资产以 GitHub Release 为准。

---

## 兼容矩阵

| 加载器 | 已完整支持 | 部分支持 | 未完成 |
|---|---|---|---|
| Forge | 1.6.4、1.7.10、1.12.2、1.16.5、1.18.2、1.19.2、1.20.1、1.21.1 | — | — |
| Fabric | 1.16.5、1.18.2、1.19.2、1.20.1、1.21.1 | — | — |
| NeoForge | 1.20.1、1.20.4、1.20.6、1.21.1、1.21.4、1.21.8、1.21.11、26.1.2、26.2、26.3 | — | — |

- ✅「完整支持」：构建、服务端自测和真实客户端/网络验证通过；
- 🟡「部分支持」：只有服务端线，GUI/网络/链接器未迁移；
- 详细证据、已知缺口和逐版本状态见 [VERSION_MATRIX.md](./docs/status/VERSION_MATRIX.md)。

核心三层（graph / api / core）本身是 Java 8 字节码；限制在**适配层**——每个 MC 世代需要一份 `topolib-mc`。上表只列当前实际存在的适配器，不代表远期能力承诺。

---

## 许可

[Apache License 2.0](./LICENSE)

---

## English

**BandyBus's Topolib** is a general-purpose node topology engine for Minecraft mods. It is a **library**, not a content mod — it adds no independent gameplay (some adapters register a debug linker only).

It provides what every "network" in a mod needs underneath: nodes and links, incremental connectivity, fair resource distribution, filtering, auto-discovery, a generic UI, and diagnostics that answer *"which part of my network is broken or saturated"* rather than just *"can it transfer"*.

The core is split into four layers, and the first three contain **no Minecraft code at all** — pure Java 8, zero dependencies:

- `topolib-graph` — graph representation, incremental connectivity, spatial index, fair allocation
- `topolib-api` — roles, connect policies, filters, resource abstraction, own value types
- `topolib-core` — registry, settlement pipeline, auto-scan, diagnostics, tick scheduling
- `topolib-mc` + loaders + client — type conversion, persistence, sync, registration, UI, rendering

This makes the engine testable without launching the game, and keeps a single copy of the core across all Minecraft versions — only the adapter layer forks per generation.

**Status: rc.2 work line (rc.1 published 2026-12-05), public API frozen.** rc.2 adds GUI/Stack direction for 16 versions and real-restart persistence for all 22 adapters (`./docs/evidence/RC2_EVIDENCE.md`, `./docs/evidence/RC2_PERSISTENCE.md`). Current source has full lines for Forge 1.7.10 / 1.12.2 / 1.16.5 / 1.18.2 / 1.19.2 / 1.20.1 / 1.21.1, Fabric 1.16.5 / 1.18.2 / 1.19.2 / 1.20.1 / 1.21.1 and NeoForge 1.20.1 / 1.20.4 / 1.20.6 / 1.21.1 / 1.21.4 / 1.21.8 / 1.21.11 / 26.1.2 / 26.2 / 26.3. Forge 1.6.4 now has a real client GUI/network/linker/filter UI. Forge 1.21.1 supports GUI/network/stack/filter/linker; standard fluids are N/A because Forge 1.21.1 has no `IFluidHandler`/`FluidStack`/`FluidTank` API. The current GitHub release may lag the source. See [VERSION_MATRIX.md](./docs/status/VERSION_MATRIX.md) for exact evidence.

Licensed under Apache License 2.0.
