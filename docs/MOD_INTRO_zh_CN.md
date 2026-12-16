# BandyBus's Topolib

BandyBus's Topolib 是一个面向 Minecraft Java 版模组开发者的节点拓扑库。它本身不添加方块、生物、配方或玩法，而是为科技、魔法、物流类模组提供“节点、连接、网络、资源流动”这一层通用基础设施。

与把网络逻辑直接写进某个机器方块不同，Topolib 把网络拆成独立的图模型、API 和运行时引擎。附属模组只需要声明“哪种方块是节点”“这个节点提供或接受什么资源”，就能复用统一的连接判定、网络结算、速率与范围设置、过滤、权限、存档和诊断能力。

当前版本为 0.2.0-beta.3，仍处于 beta 阶段；公共 API 在 0.2.0 系列内保持冻结。本项目面向 Minecraft Java 版，不支持基岩版。

## 设计目标

- 核心与 Minecraft 解耦：graph / api / core 不依赖 Minecraft，版本差异留在适配层；
- 服务端权威：连接、过滤、权限和资源结算都在服务端执行；
- 存档安全：读取损坏或半载入的拓扑时禁止自动覆盖原文件；
- 可观察：节点状态、连接、缓冲和结算结果都能通过命令或界面检查；
- 多版本复用：同一套引擎通过 Forge / Fabric / NeoForge 适配器接入不同 Minecraft 版本。

## 特性

- 节点、连接、网络和连通性维护；
- 按节点缓冲进行资源结算，使用实际抽取量守恒；
- 支持传输速率、范围、偏移、启用状态和网络容量限制；
- 支持按类型、资源、维度、Owner 的允许/拒绝过滤；
- 服务端权限判定：无主节点公共可用，有主节点仅 Owner 或 OP 可改；
- 链接器、节点界面和 `/topolib` 诊断命令；
- 存档损坏保护：读档失败后禁止自动保存和关闭保存；
- 自动发现：区块加载、方块放置、方块拆除事件驱动节点集合（已迁移的适配器）。

## 模块介绍

### Graph

纯图结构层，负责节点与边的表示、邻接关系、连通分量等基础操作。它不包含 Minecraft 类型，也不关心资源如何传输，方便单独测试和复用。

### API

对外契约层，主要包括：

- NodeType / NodePos / TypeId：节点类型与坐标；
- ResourceKey / ResourceStorage：资源标识与容器读写；
- NodeSettings：速率、范围、偏移、启用状态、缓冲容量；
- NodeFilterSpec：类型、资源、维度、Owner 过滤；
- LinkRule：允许连接到哪些类型、朝哪个方向；
- 拓扑事件：节点注册/注销、连接/断开、网络变化。

### Core

拓扑引擎本体，负责：

- 注册、注销、连接、断开；
- 扫描和自动边维护；
- 网络成员关系与连通性；
- 按节点的缓冲结算；
- 实际抽取量守恒与 TransferReport；
- 存档树的读写接口。

核心只通过 DataStore / DataView / WorldAccess 与外部交互，因此同一套逻辑可以复用于多个 Minecraft 版本。

### Minecraft 适配层

topolib-mc-* 负责 Minecraft 值类型转换、存档实现和服务端世界访问；各加载器模块再负责：

- Forge / NeoForge：DeferredRegister、事件总线、SimpleChannel / payload、菜单与界面；
- Fabric：Fabric API 事件、legacy channel 或 payload、客户端 Screen；
- 节点绑定：方块/方块实体 → TypeId；
- 链接器物品、发现逻辑、命令和自测入口。

## 快速开始

以下示例以带 NodeRegistration 的 Forge/NeoForge 适配层为例；不同版本的类名和注册入口可能不同，以对应版本的 USAGE.md 为准。

### 1. 声明节点类型

```java
public static final TypeId JAR = TypeId.of("mymod", "mana_jar");
public static final TypeId CABLE = TypeId.of("mymod", "mana_cable");
public static final ResourceKey MANA = ResourceKey.of("mymod", "mana");

NodeRegistration.of(JAR)
        .resource(MANA)
        .linkRule(LinkRule.inbound(CABLE))
        .bindBlockEntity(ManaJarTile.class)
        .register();

NodeRegistration.of(CABLE)
        .linkRule(LinkRule.both(CABLE))
        .linkRule(LinkRule.inbound(JAR))
        .bindBlockEntity(ManaCableTile.class)
        .register();
```

### 2. 节点注册与方块绑定

注册 `NodeType` 只声明“世界上存在这种节点”，不会自动把某个方块变成节点。还需要声明方块或方块实体的绑定规则：

- `bindBlockEntity(Class)`：方块实体类型匹配，例如 `ManaJarTile.class`
- `bindBlock(Block)`：普通方块匹配，用于没有方块实体的节点
- `bindResolver(...)`：自定义判定，例如按接口、注册名或容器内容匹配

绑定后，发现层会在区块加载、方块放置、方块拆除时维护节点集合。方块不需要继承 Topolib 的类；但跨模组绑定时要给可选模组做存在性判断，避免直接加载缺失的类。

一个位置最终通常只解析成一个节点类型；多个绑定命中同一个方块时，由解析顺序决定，不存在自动的冲突仲裁。Forge 1.7.10 目前只有手动 `topology.register`，尚未迁移发现/绑定层。

### 3. 声明资源容器

```java
public final class ManaJarStorage implements ResourceStorage {
    private final ManaJarTile tile;

    @Override public ResourceKey key() { return MANA; }
    @Override public long amount() { return tile.getMana(); }
    @Override public long capacity() { return tile.getCapacity(); }
    @Override public long space() { return capacity() - amount(); }

    @Override
    public long insert(long requested, boolean simulate) {
        long accepted = Math.min(requested, space());
        if (!simulate) tile.setMana(tile.getMana() + accepted);
        return accepted;
    }

    @Override
    public long extract(long requested, boolean simulate) {
        long taken = Math.min(requested, amount());
        if (!simulate) tile.setMana(tile.getMana() - taken);
        return taken;
    }

    @Override public boolean valid() { return true; }
    @Override public boolean creative() { return false; }
    @Override public LocalizedText label() { return LocalizedText.literal("Mana Jar"); }
}
```

注册解析器：

```java
TopolibApi.addStorageResolver((level, pos) ->
        level.getBlockEntity(pos) instanceof ManaJarTile tile
                ? new ManaJarStorage(tile) : null);
```

### 4. 建立连接并结算

```java
Topology topology = TopolibServer.topology(server);

NodePos jar = TopolibServer.posOf(level, jarPos);
NodePos cable = TopolibServer.posOf(level, cablePos);

topology.register(jar, TopolibApi.nodeTypes().require(JAR), player.getUUID());
topology.register(cable, TopolibApi.nodeTypes().require(CABLE), player.getUUID());

topology.connect(cable, jar);

TransferReport report = topology.settle();
long moved = report.moved();
long lost = report.lost();
```

连接是否允许由双方 LinkRule 合并决定；资源 Key 不一致、规则不允许、强源冲突等情况会返回具体 ConnectResult。

### 5. 界面与诊断

- `/topolib status`：查看节点数、网络数；
- `/topolib test`：在玩家位置创建测试节点；
- 节点界面：查看类型、网络、缓冲、连接数，并设置过滤；
- 链接器：右键节点 A，再右键节点 B，建立/断开连接。

## 支持版本

本项目规划支持的 Minecraft 版本范围为 1.6.4 至 26.3；各版本当前完成度见下表。


| Minecraft | Forge | Fabric | NeoForge |
|---|---|---|---|
| 1.7.10 | 🟡 服务端线 | — | — |
| 1.12.2 | ✅ | — | — |
| 1.16.5 | ✅ | ⬜ | — |
| 1.18.2 | ✅ | ✅ | — |
| 1.19.2 | ✅ | ✅ | — |
| 1.20.1 | ✅ | ✅ | ⬜ |
| 1.21.1 | ⬜ | ✅ | ✅ |
| 1.6.4 | ⬜ 旧工具链待修 | — | — |

图例：

- ✅：构建、服务端自测和至少一次真实客户端/网络验证通过；
- 🟡：只有服务端线，表现层未迁移；
- ⬜：尚未完成。

## 依赖安装

当前 Topolib 仍以 GitHub Release 的适配器 jar 为主要分发方式，尚未发布稳定的 Maven 坐标。

开发时可以把对应版本的 jar 放入 libs 目录，或在本地 Maven 中安装后引用。具体依赖坐标和接入代码以对应版本的 USAGE.md / API.md 为准。

## 环境要求

- Minecraft：见上方支持版本表；
- Java：Forge 1.7.10 / 1.12.2 / 1.16.5 使用 Java 8；Forge 1.18.2 / 1.19.2 / 1.20.1 使用 Java 17；Fabric 1.18.2 / 1.19.2 / 1.20.1 使用 Java 17，Fabric 1.21.1 使用 Java 21；NeoForge 1.21.1 使用 Java 21；
- 加载器：对应版本的 Forge、Fabric Loader + Fabric API，或 NeoForge。

## 许可证

本项目采用 Apache License 2.0。

## 链接

- 仓库：https://github.com/chencheng2488-del/Bandybus-Topolib
- 发布页：https://github.com/chencheng2488-del/Bandybus-Topolib/releases
- 版本矩阵：VERSION_MATRIX.md
- 接入文档：USAGE.md / API.md / EVENTS.md
- 服务端自测：SELFTEST.md
