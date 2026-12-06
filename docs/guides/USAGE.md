# Topolib 使用指南（消费者模组开发者）

> 适用：Minecraft **1.20.1 + Forge 47.x**，Topolib `0.2.0-beta.1`。
> 多版本、NeoForge、Fabric 的接入方式见 [ADAPTERS.md](./ADAPTERS.md) 与 [PORTING.md](./PORTING.md)。
> 设计与算法选型见 [DESIGN.md](./DESIGN.md)。

---

## 0. 先搞清楚你在接什么

Topolib 提供的是"网络"这件东西的四层基础设施：

| 层 | 你得到什么 |
|---|---|
| **图** | 节点、边、连通分量（网络）的增量维护；合并/拆分自动处理 |
| **结算** | 每 tick 一次"收集 → 分发"，公平分配、限速、限容、损耗、守恒 |
| **发现** | 区块加载/放置/拆除时自动登记节点与容器；自动扫描建边 |
| **表现** | 通用界面、链接器物品、光束渲染、诊断命令、存档 |

你**不**需要写：图、连通性、合并拆分、缓冲区、存档格式、界面框架、同步包。
你需要写：节点类型（规则/别名/资源 Key）、方块与方块实体的绑定、资源容器适配器、以及你自己方块的行为。

---

## 1. 概念（五分钟）

```
Node（节点）      图里的点：一个注册过的方块实体实例（罐子、信标、线缆、机器）
Edge（边）        图里的线：两个节点之间的一条有向连接（玩家用链接器建的，或自动扫描建的）
Network（网络）   由边连成的一个连通分量；网络层级的东西（名字、owner、共享缓冲）挂在它上面
Storage（容器）   世界里的资源读写能力，由你实现 ResourceStorage 提供
```

一次结算分两相：

1. **收集**：会"拉"的节点（`SINK_PULL` / `WIRELESS_TX` / `RELAY`）从**入边邻居**的容器里抽资源；
2. **分发**：会"推"的节点（`SOURCE_PUSH` / `WIRELESS_RX` / `RELAY`）把资源推给**出边邻居**。

> ✅ **当前缓冲模型（严格"节点本地缓冲 + 边"）**：每个节点只有**自己的内部缓冲**
> （`NodeSettings.bufferCapacity`，默认 10000）。容器（罐子/池）不是节点缓冲，只是**外部端点**：
>
> - **收集**：从入边邻居的**容器**抽进自己的缓冲；
> - **分发**：从**自己的缓冲**推给入边邻居的**容器**；
> - 同一条边一 tick 只走一个方向（对端能拉且本端有容器时由对端拉，否则由本端推）；
> - **网络缓冲只用于无线通道**（`WIRELESS_TX` 写、`WIRELESS_RX` 读）；
> - 创造源只能被启用的收集端沿边抽，关掉收集端即不产出。
>
> `TransferReport.moved()` 只统计"真正进入外部容器"的量；拉进节点缓冲不算交付。
> 缓冲归属、容量、存档都在节点自己的条目里。

### 1.1 网络成立与"本体"

一个连通分量（只算**启用**的节点）要成立为网络，必须同时满足：

1. 至少 2 个已登记节点；
2. 至少 1 个**启用**且"可当本体"的节点。

否则 `networkAt` 返回 `null`（孤立节点、只有锚点/容器的分量都没有网络）。
断开连接后立即重算，不会残留网络标记。

"本体"决定网络的 owner 与默认名。每个类型有一个分数，由**有效角色**加权求和，
再加上类型上声明的 `coreScore` 调整值；`notCore()` 可强制排除。

| 角色 | 权重 |
|---|---|
| `CREATIVE` | +1000 |
| `CONTROLLER` | +700 |
| `OFFER` | +300 |
| `ACCEPT` | +200 |
| `WIRELESS_TX` | +60 |
| `WIRELESS_RX` | −260 |
| `RELAY` | +80 |
| `STORE` / `SCANNER` | 0 |

| 总分 | 档 |
|---|---|
| ≥ 1000 | 强源 |
| ≥ 300 | 相对强源 |
| ≥ 100 | 收集端 |
| < 100 | 不可当本体 |

排序：分数高者优先；同分按位置字典序（维度 → X → Y → Z → 类型 id）。
关闭的节点不参与选举；本体关闭时自动降级到下一名；没有可当本体的节点时网络解散。
新本体加入时迁移 owner 与默认名，`NetworkId` 不变（玩家手动改过的显示名保留）。

---

## 2. 依赖

1.20.1 Forge 可通过 JitPack 根坐标依赖：

```groovy
repositories {
    maven { url = 'https://jitpack.io' }
}

dependencies {
    implementation 'com.github.chencheng2488-del:Bandybus-Topolib:v0.2.0-beta.1'
}
```

也可以把 Release 附件手动放进 `libs/`：

```groovy
implementation files('libs/BandyBus_Topolib_1.20.1-Forge-0.2.0-beta.1.jar')
```

`mods.toml` 声明软依赖：

```toml
[[dependencies.yourmodid]]
    modId = "bandybus_topolib"
    mandatory = false
    versionRange = "[0.2.0-beta.1,)"
    ordering = "AFTER"
    side = "BOTH"
```

玩家侧需要安装对应 `BandyBus_Topolib_<MC>-<Loader>-<Version>.jar`。
1.12.2 与 1.21.1 的产物/分发状态见 [ADAPTERS.md](./ADAPTERS.md)。

---

## 3. 最小接入：五步

### 3.1 注册节点类型

一条链说完"它是什么规则、叫什么、对应哪个方块"：

```java
public static final TypeId JAR   = TypeId.of("mymod", "mana_jar");
public static final TypeId CABLE = TypeId.of("mymod", "mana_cable");
public static final ResourceKey MANA = ResourceKey.of("mymod", "mana");

static void registerNodes() {
    NodeRegistration.of(JAR)
            .alias("魔力罐")
            .rule(NodeRules.STORAGE)                 // 被动存储
            .resource(MANA)                          // 任意 namespace:path，库不解释语义
            .linkRule(LinkRule.inbound(CABLE))       // 只接受线缆连进来
            .bindBlockEntity(ManaJarTile.class)      // 和真方块绑定
            .register();

    NodeRegistration.of(CABLE)
            .alias("魔力线缆")
            .rule(NodeRules.RELAY)                   // 收到即转发
            .resource(MANA)
            .linkRule(LinkRule.both(CABLE))
            .linkRule(LinkRule.inbound(JAR))
            .bindBlockEntity(ManaCableTile.class)
            .register();
}
```

在**模组构造阶段**调用（服务器启动前）。`TypeId` 重复注册会抛异常。

可用的注册方法：

| 方法 | 作用 |
|---|---|
| `alias(String)` / `displayName(LocalizedText)` | 界面、命令、日志里的显示名 |
| `rule(NodeRule...)` | 预制规则或自定义规则（见 §4） |
| `linkRule(LinkRule...)` | 允许连谁、朝哪个方向连（见 §5） |
| `resource(ResourceKey)` | 该节点承载的资源；没有容器的节点靠它声明身份 |
| `settings(NodeSettings)` | 类型默认设置（速率/范围/显示范围/开关/缓冲容量） |
| `filter(NodeFilter)` | 类型默认连接过滤器（组合器见 `Filters`） |
| `screen(NodeScreenSpec)` | 声明式界面字段与皮肤（见 §8） |
| `bindBlock` / `bindBlockEntity` / `bindResolver` | 绑定到方块、方块实体类，或自定义判定 |

### 3.2 绑定方块实体

`bindBlockEntity(XxxTile.class)` 是最常用的方式：库在区块加载、方块放置、拆除时自动登记/注销。

也可以自定义判定（`bindResolver((level, pos) -> ...)`），例如"任何实现 `ISourceTile` 的方块都算容器"。
**注意**：解析器在服务端主线程、区块加载完成后被调用；不要在里头强制加载区块或做长耗时操作。

### 3.3 提供资源容器

库不知道你的资源怎么存，所以需要你实现 `ResourceStorage`：

```java
public final class ManaJarStorage implements ResourceStorage {
    private final ManaJarTile tile;

    @Override public ResourceKey key() { return MOD.MANA; }
    @Override public long amount() { return tile.getMana(); }
    @Override public long capacity() { return tile.getCapacity(); }
    @Override public long space() { return capacity() - amount(); }

    @Override public long insert(long amount, boolean simulate) {
        long accepted = Math.min(amount, space());
        if (!simulate) tile.addMana((int) accepted);
        return accepted;
    }

    @Override public long extract(long amount, boolean simulate) {
        long taken = Math.min(amount, amount());
        if (!simulate) tile.removeMana((int) taken);
        return taken;
    }

    @Override public boolean valid() { return tile != null && !tile.isRemoved(); }
    @Override public boolean creative() { return false; }   // 无限源/无限汇时返回 true
}
```

**模拟契约（必须遵守）**：`simulate=true` 返回 N，意味着同一 tick 内紧接着 `insert(N,false)` 一定成功。
引擎先模拟再提交来保证守恒；做不到就必须返回保守值。

然后把"位置 → 容器"的判定注册给库（可以注册多个，按注册顺序询问）：

```java
TopolibApi.addStorageResolver((level, pos) ->
        level.getBlockEntity(pos) instanceof ManaJarTile tile
                ? new ManaJarStorage(tile) : null);
```

`creative() == true` 的容器是**无限源**。默认**允许**多个无限源进同一张网（吞吐相加）；
开启 `uniqueStrongSource`（默认关闭）后才强制“一个网络最多一个”，并区分：
- 往已有网络里塞第二个 → `STRONG_SOURCE_LIMIT`；
- 合并两个各自已有强源的网络 → `STRONG_SOURCE_MERGE`。
`allowCreativeStorage=false` 时它们整体不参与。

### 3.4 把引擎参数喂给库

库有自己的 Forge 配置（见 §9），但消费者通常想用自己的配置：

```java
TopolibApi.engineSettings(() -> new TopologySettings(
        1_000,          // defaultTransferRate：节点默认每 tick 上限；0 = 不限
        10_000L,        // networkCapacity：网络共享缓冲容量
        0,              // maxNodesPerNetwork：0 = 不限
        0,              // maxNodesPerPlayer：0 = 不限
        true,           // allowCreativeStorage
        true,           // enabled：总开关
        EdgeAttrs.DEFAULT));  // 新建边的默认属性（容量/损耗/enabled 等）
```

**求值时机**：服务端启动时（`ServerStartedEvent`）。所以这个 supplier 里可以安全读你的 Forge 配置。
不设置时用库自己的 `TopolibConfig`。

### 3.5 让方块能开关/调参

节点的设置存在库里（`NodeSettings`），你的方块负责把玩家改的东西同步进去。
最小做法是在方块实体的服务端 tick 里：

```java
public static void serverTick(Level level, BlockPos pos, BlockState state, MyCableTile tile) {
    if (!(level instanceof ServerLevel serverLevel)) return;

    NodeSettings settings = NodeSettings.DEFAULT
            .withRate(tile.rate())                       // 每 tick 上限
            .withEnabled(state.getValue(BlockStateProperties.ENABLED))
            .withBufferCapacity(tile.bufferCapacity());  // 节点本地缓冲容量（结算真正使用）

    Topology topology = TopolibServer.topology(serverLevel.getServer());
    topology.updateSettings(TopolibServer.posOf(serverLevel, pos), settings);
}
```

> 查询侧同理：`TopolibServer.topology(server)` 给 `Topology`，`TopolibServer.posOf(level, pos)` 给 `NodePos`。
> `TopolibServer.isReady(server)` 为 false 时（服务器还没起来）不要调用。

设置字段：

| 字段 | 含义 |
|---|---|
| `rate` | 每 tick 上限（`UNSET` 用类型默认；`0` 表示 0，不是不限） |
| `rangeX/Y/Z`、`offsetX/Y/Z` | 自动扫描盒（`AUTO_SCAN` 用） |
| `showRange` | 客户端是否画范围框 |
| `enabled` | 节点开关；关掉后**不参与任何相**（自己不动，别人也抽不走/塞不进） |
| `bufferCapacity` | 节点本地缓冲容量；`UNSET`=10000，`0`=不缓冲，`Integer.MAX_VALUE`=不限 |

---

## 4. 规则

### 4.1 预制规则（引擎认识）

| 规则 | 收集相 | 分发相 | 典型用途 |
|---|---|---|---|
| `SINK_PULL` | 从入边邻居的**容器**抽进**自己的缓冲** | — | 信标、输入总线 |
| `SOURCE_PUSH` | — | 把自己的缓冲推给入边邻居的**容器** | 锚点、输出总线 |
| `RELAY` | 抽 | 推 | 线缆、中继 |
| `WIRELESS_TX` | 把自己的缓冲写进网络通道 | — | 无线发送端 |
| `WIRELESS_RX` | — | 从网络通道取进自己的缓冲，再推 | 无线接收端 |
| `AUTO_SCAN` | — | 按范围/偏移自动建边 | 自动连接端点 |
| `STORAGE` | — | — | 罐子、池、纯容器 |
| `CREATIVE` | 被启用的收集端沿边抽（无中生有） | — | 创造/测试源 |

### 4.2 自定义规则

```java
NodeRule even = NodeRules.pull("mymod:even", ctx -> {
    long total = 0L;
    for (StorageRef ref : ctx.suppliers()) {
        long want = Math.min(ctx.budget() - total, ctx.bufferSpace() - total);
        if (want <= 0L) break;
        long got = ref.storage().extract(want, false);
        if (got > 0L) {
            total += ctx.deposit(got);
        }
    }
    return total;
});
```

上下文是**受限**的，只能通过它改**节点自己的缓冲**：

- `PullContext`：`suppliers()`、`budget()`、`bufferSpace()`、`bufferAmount()`、`deposit(amount)`
- `PushContext`：`targets()`、`budget()`、`bufferAmount()`、`withdraw(amount)`、`lost(amount)`

**自定义规则会替代该相的预制行为**，不会两边同时跑（否则同一份资源会被搬两遍）。

---

## 5. 连接

- 连接由 `LinkRule` 决定：`inbound(类型)`、`outbound(类型)`、`both(类型)`；双方规则合并后决定方向，双向就生成两条有向边；
- 没有规则允许的类型对 → `ConnectResult.INVALID_PAIR`；
- 资源 Key 不一致 → `RESOURCE_MISMATCH`（没有容器的节点用 `resource(...)` 声明的 Key）；
- 默认允许多个无限源；只有开启 `uniqueStrongSource` 时才拒绝：
  `STRONG_SOURCE_LIMIT`（第二个强源）或 `STRONG_SOURCE_MERGE`（合并两个已有强源的网络）；
- 自动扫描建的边带 `auto` 标记；玩家手动断开自动边会写进排除表，扫描不会马上连回来
  （`excludeAuto` / `clearExcluded` / `excludedOf`）；
- **网络成立条件**见 §1.1：孤立节点、只有锚点/容器的分量没有网络；
- 关闭的节点**从连通性里摘掉**：两侧不再属于同一个网络（连线数据保留，重新打开即恢复）；
  它不参与任何相、不能被抽/被塞、不参与本体选举。

玩家侧交互由库提供：

- **链接器**：`bandybus_topolib:linker`，右键两个节点建边/断边；
- **空手右键**已注册节点：自动打开通用界面（你的方块不要吞掉空手右键，否则界面开不出来）；
- 自动扫描由声明了 `AUTO_SCAN` 的节点主动发起。

---

## 6. 边属性

```java
EdgeAttrs attrs = new EdgeAttrs(
        capacity,        // 单 tick 容量上限，0 = 不限
        rateLimit,       // 单 tick 速率上限，0 = 不限
        latencyTicks,    // 预留：当前不参与结算
        lossBasisPoints, // 万分之一为单位的损耗（100 = 1%）
        priority,        // 预留
        tier,            // 预留
        auto,            // 是否自动建的边
        enabled);        // 关掉这条边 = 不通，但节点还在网络里

topology.setEdgeAttrs(from, to, attrs);
```

损耗记在**真正交付给对端**的那一步；收集阶段不计损耗（同一条边两段都走，会重复扣）。

---

## 7. 结算与报告

每个服务端 tick 末尾结算一次：

```java
TransferReport report = topology.settle();
long moved   = report.moved();    // 实际进入端点容器的量
long lost    = report.lost();     // 线损等真实消失的量
long created = report.created();  // 创造源"无中生有"的量（守恒对它不适用）
```

守恒等式（单网络、单 tick）：

```
实际输入 = moved + lost + 节点缓冲增量 + 网络缓冲增量
```

`created` 必须单列——否则会把它误判成"丢资源"。

**残留缓冲排水**：没有网络的分量（输入被关掉、本体解散之后）不参与收集，
但节点缓冲里已经收到的资源仍会推给相邻容器，避免关掉输入后资源永久卡在节点里。

---

## 8. 界面与交互

### 声明式界面（推荐）

```java
NodeScreenSpec spec = NodeScreenSpec.builder()
        .field(FieldSpec.integer("rate", LocalizedText.translatable("gui.mymod.rate"), 0, 100_000))
        .field(FieldSpec.toggle("enabled", LocalizedText.translatable("gui.mymod.enabled")))
        .field(FieldSpec.integerTriple("range", LocalizedText.translatable("gui.mymod.range"), 0, 16))
        .skin(ScreenSkin.builder()
                .background(TypeId.of("mymod", "textures/gui/panel.png"))
                .build())
        .build();

NodeRegistration.of(...).screen(spec).register();
```

通用界面按声明渲染：**运行状态页 + 设置页 + 过滤页**；字段类型目前只有开关、整数、X/Y/Z 三连。
运行页展示缓冲、连接列表、方向、AUTO 标记。

### 过滤页

顶栏「过滤」进入每节点过滤规则页。四个类别各有一对“允许/禁止”输入框：

- **类型**：`namespace:path`，如 `ars_nouveau:source_jar`；
- **资源**：`namespace:path`，如 `infwhat_ars:source`；
- **维度**：`minecraft:overworld`；
- **Owner**：UUID。

同一行用英文逗号分隔；留空表示该类不限制。禁止优先于允许。
点击底部「应用」后服务端解析并保存；非法 ID 会被拒绝（回执 `filter_invalid`），
不会把坏规则写进存档。规则只影响后续连接，不会主动断开已连上的边。

### 自己写界面

不想要通用界面就自己写 Screen；数据通过服务端的 `Topology` 查询后自行同步。
通用界面的菜单类型是 `bandybus_topolib:endpoint`，容器只携带位置、不做逻辑。

### 渲染

光束与范围框由库的客户端渲染器负责，数据来自方块实体打包给客户端的连线位置。
你只需要保证节点被登记、连线变化时让方块实体 `setChanged()` + `blockUpdate`。

---

## 9. 存档、生命周期与线程

- 拓扑**全局一份** `SavedData`，名字 `bandybus_topolib_topology_v1`（主世界维度）；
- 每 `saveIntervalTicks`（默认 200）存一次，服务端停止时再存一次；启动时读档；
- 节点缓冲区也随节点条目保存（`nodeBuffer` 字段）；
- **区块加载**只记账，下一 tick 才解析/登记（避免在 `ChunkEvent.Load` 回调里强制加载区块导致服务端线程自锁）；
- 所有结算、扫描、存档、解析器调用都在**服务端主线程**；实现不需要加锁，也不要阻塞。

---

## 10. 命令（需要 OP / 权限 2）

| 命令 | 参数 | 作用 |
|---|---|---|
| `/topolib inspect` | `<pos>` | 该位置的节点类型、设置、网络、缓冲、连接 |
| `/topolib validate` | — | 全图诊断：孤立节点、失效容器、堵塞边、满缓冲、强源重复 |
| `/topolib stats` | — | 节点/网络/边数量与容量使用 |
| `/topolib network list` | — | 网络列表（ID、名字、owner、节点数、缓冲） |
| `/topolib network rename` | `<pos> <name>` | 改名（只改显示名，不动缓冲/身份） |
| `/topolib exclude list` | `<pos>` | 查看该节点的自动扫描排除表 |
| `/topolib exclude clear` | `<pos>` | 清空排除表（扫描会重新连） |
| `/topolib edge` | `<from> <to> <capacity> <loss>` | 改单条边的容量与损耗（万分之一） |
| `/topolib set` | `<pos> <key> <value>` | 改节点设置字段 |
| `/topolib setrate` | `<pos> <rate>` | 改节点速率 |

---

## 11. 库配置（不设置 engineSettings 时生效）

| 键 | 默认 | 说明 |
|---|---|---|
| `engine.enabled` | `true` | 总开关 |
| `networkCapacity` | `10000` | 网络共享缓冲容量 |
| `defaultTransferRate` | `0` | 节点默认每 tick 上限；0 = 不限 |
| `maxNodesPerNetwork` | `0` | 0 = 不限 |
| `maxNodesPerPlayer` | `0` | 0 = 不限 |
| `allowCreativeStorage` | `true` | 是否允许无限源参与 |
| `uniqueStrongSource` | `false` | 是否强制一个网络最多一个无限源 |
| `scanIntervalTicks` | `20` | 自动扫描间隔 |
| `saveIntervalTicks` | `200` | 落盘间隔 |

---

## 12. 已知限制 / 路线图

| 项 | 状态 |
|---|---|
| 节点本地缓冲 | ✅ 结算已使用（严格模型） |
| 网络本体计分 / 孤立节点无网络 | ✅ 已实现 |
| 每节点过滤器 | ✅ 落档 + 过滤页；1.16/1.20/1.21 真实客户端已验收 |
| `FILTER` / `CONTROLLER` / `VOID` 预制规则 | 未实现 |
| `latencyTicks` / `priority` / `tier` | 字段在，未参与结算 |
| `PACKET` 传输模式 | 未实现 |
| 事件 API（节点增删/连接/网络/结算） | ✅ 已实现，见 [EVENTS.md](./EVENTS.md) |
| 多资源网络（一网多资源） | 未实现（一网一资源） |
| Maven 发布 / jarJar / 多加载器 | 1.20.1 走 JitPack；1.12.2 走 Release 附件；1.21.1 已随 v0.2.0-beta.1 发布 |
| 图 GUI / 性能基准 | 图 GUI 未做；基准见 [BENCHMARKS.md](./BENCHMARKS.md) |

---

## 13. 调试清单（接不上的时候按顺序看）

1. **节点登记了吗？** `/topolib inspect <pos>` 里 `registered=false` → 检查 `registerNodes()` 有没有在构造阶段调用、`bindBlockEntity` 的类对不对；
2. **容器解析到了吗？** inspect 里没有容器/缓冲恒 0 → 检查 `addStorageResolver` 是否注册、`level.getBlockEntity(pos)` 是不是你的类型；
3. **类型重复？** 启动日志会抛 `IllegalStateException`（同一 `TypeId` 注册两次）；
4. **连接被拒？** 看 `ConnectResult`：`INVALID_PAIR`=规则不允许；`RESOURCE_MISMATCH`=资源 Key 不同；`STRONG_SOURCE_LIMIT`=开启强源唯一后塞入第二个强源；`STRONG_SOURCE_MERGE`=合并两个已有强源的网络；`CREATIVE_DISABLED`=策略关了创造源；
5. **区块加载后没登记？** 发现是延迟一 tick 的，刚放下的方块下一 tick 才在 inspect 里出现；
6. **方块被右键吞了？** 空手右键要有界面，方块 `use` 不要返回 `SUCCESS`/`CONSUME`；
7. **设置不生效？** 节点设置是服务端状态，客户端改完要发包让服务端写 `updateSettings`。

---

## 14. 开发与测试

模块：

```
topolib-graph          纯 Java 8：图、连通性、空间索引、水位分配
topolib-api            纯 Java 8：类型/规则/设置/资源/连接策略/界面规格
topolib-core           纯 Java 8：注册表、结算、扫描、诊断、持久化
topolib-mc-1.20.1      Java 17：MC 类型转换、存档、SPI
topolib-forge-1.20.1   Java 17：Forge 注册、链接器、界面、网络、配置、命令
```

构建与测试（仓库根目录）：

```bash
./gradlew clean test verifyCorePurity :topolib-forge-1.20.1:jar
```

- `test`：核心与 API 的单元测试；
- `verifyCorePurity`：保证 graph/api/core 没有 Minecraft 代码、mc 层没有加载器代码；
- 产物：`topolib-forge-1.20.1/build/libs/BandyBus_Topolib_1.20.1-Forge-0.2.0-beta.1.jar`。

---

## 15. 许可

[Apache License 2.0](../../LICENSE)
