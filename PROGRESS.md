# Topolib 进度与踩坑记录

> 更新：2026-11-27 深夜（v0.1 功能补齐）
> 用途：记录「做到哪了」「哪些坑已经踩过」「哪些东西和设计文档不一样」。
> 设计取舍看 [DESIGN.md](DESIGN.md)，这里只记事实与教训。

---

## 一、当前状态

| 模块 | 依赖 | Java | 职责 | 测试 |
|---|---|---|---|---:|
| `topolib-graph` | 无 | 8 | 图、增量连通性、空间索引、公平分配 | 92 |
| `topolib-api` | graph | 8 | 值类型、角色、规则、连接策略、过滤、设置 | 87 |
| `topolib-core` | api + graph | 8 | 网络协调、连接判定、结算（含自定义规则）、自动扫描、诊断、持久化 | 116 |
| `topolib-mc` | core + MC | 17 | 类型转换、NBT 适配、SavedData、世界访问 | 24 |
| `topolib-forge` | mc + Forge | 17 | 模组入口、**Node 注册门面**、配置、权限、tick、命令、界面、链接器、渲染 | 0（需实机） |
| `topolib-test` | forge | 17 | 游戏内测试载体：命令造虚拟节点 + 自动自测 | 0（需实机） |

**合计 369 个测试，全部通过（事件 4 + 过滤器持久化 4 + 批量 3）。** 前三个模块零 Minecraft 依赖（`verifyCorePurity` 强制）；
`topolib-mc` 由同一个任务强制**不得出现任何加载器包**；
`topolib-forge` 也不得被核心反向依赖。

进度：M0 / M1 / M2 完成（M2 已通过实机自测）；M3（客户端层：界面、链接器、渲染）实现完成；
**v0.1（第一版）的功能面已基本补齐**（见第四节九）；**Node 注册 / 规则 / 别名 / 方块绑定已落地**（见第四点十）；
M4（接 Ars）进行中：附属已改用新的注册门面，传输所有权尚未完成迁移。

---

## 二、怎么构建

```powershell
$env:JAVA_HOME = "D:\Java\jdk 17"
cd libraries\Topolib
.\gradlew.bat --offline --no-daemon clean test verifyCorePurity
.\gradlew.bat --stop          # 跑完记得清理
```

三条要点：

1. **一律 `--offline`**。依赖与 Minecraft 工具链都已在 `D:\GradleHome` 缓存，离线可构建。
   联网构建没有收益，只会引入不确定性。
2. **一律 `--no-daemon`**，跑完再 `--stop`。Gradle 守护进程每个上限 1 GB，而本机总内存只有
   15.2 GB、常态只剩 3 GB 左右。多开几个守护进程会把机器压进换页，表现为系统卡顿甚至断网。
   这不是猜测：早期用默认配置连跑几次构建后，本机出现过连续掉线。
3. **不要把代理写进任何配置文件**。需要代理时用 `-Dhttps.proxyHost=...` 临时传，
   不要写进 `gradle.properties` 或 git 配置，否则关掉代理后所有构建都会失败。

---

## 三、已经踩过的坑

### 3.1 图算法

| 坑 | 表现 | 正确做法 |
|---|---|---|
| **替换边判据** | 删树边后分量被错误拆开（随机对拍 `seed=4, step=161` 暴露） | 判据必须是"另一端**不在小侧**"。交替 BFS 在小侧耗尽时就停了，另一侧只探索了一部分，用"被标记为另一侧"判断会把未访问节点当成"不在任何一侧" |
| **水位法余数** | `total=3`、四个端点时得到 `[3,0,0,0]` | 收尾分配必须**每个端点最多补 1**；按需求补会让第一个端点把余量吃光 |
| **自环** | 在出边和入边两张表里各出现一次 | 删节点时同一条边会被访问两次，第二次必须因"已失效"跳过，否则边计数变成 −1 |
| **生成森林成环** | 连通性检查能通过，但删边逻辑全乱 | 不变量检查里必须单独验"树边数 = 节点数 − 1"，只验"能连通"抓不到环 |
| **并查集不能分裂** | 想用并查集做删边 | 删边只能走"生成森林 + 小侧 BFS 找替换边"；并查集只负责加边 |

### 3.2 Minecraft 适配

| 坑 | 表现 | 正确做法 |
|---|---|---|
| **`ResourceKey` 需要 bootstrap** | 纯单元测试里构造维度键直接抛 `ExceptionInInitializerError` | 转换 API **不要依赖 `ResourceKey`**，只收 `ResourceLocation`。调用方本来就有 `level.dimension().location()` |
| **`Bootstrap.bootStrap()` 在单测里也跑不通** | 缺 DataFixer 资源，抛在 `DataFixerUpper` | 不要在单元测试里 bootstrap Minecraft；把 MC 依赖压到最小，能测的逻辑用纯类型测 |
| **`LongArrayTag` 不复制数组** | 调用方改输入数组会改到存档内容；`getAsLongArray` 还直接暴露内部数组 | `putLongs` 和 `getLongs` 两边都加 `clone()` |
| **NBT `getList` 类型不匹配返回空列表** | 随后 `put` 会静默覆盖原来的键，等于吞数据 | `appendChild` 前先查现有键的类型，不符就抛错 |
| **`CompoundTag` 用哈希表存键** | `getAllKeys()` 顺序不稳定 | 适配层额外维护键顺序表，保证 `keys()` 可复现 |
| **`new ResourceLocation(ns, path)` 已弃用** | 编译有 removal 警告 | 用 `ResourceLocation.tryParse(id.toString())`，并显式检查 null |
| **区块未加载 ≠ 容器失效** | 玩家走远一点，网络节点全被注销 | `WorldAccess` 必须提供 `isLoaded`；结算与诊断都要跳过未加载位置 |

### 3.3 构建与工程

| 坑 | 表现 | 正确做法 |
|---|---|---|
| **Java 版本不能一刀切** | 核心三层必须 Java 8（跨版本），适配层必须 17（MC 1.20.1） | 根脚本只对 `graph/api/core` 设 `options.release = 8` |
| **`legacyforge` 把 MC 放 `compileOnly`** | 测试编译看不到 `CompoundTag` / `Component` | `sourceSets.test.compileClasspath += main.compileClasspath` |
| **纯度检查规则要放行自家包** | 第一版把 `com.bandybus.topolib.*` 也判成违规 | 允许 `java.*` / `javax.*` / 自家包，其余一律拦 |
| **纯度检查必须自检** | 规则写错时它会"永远通过" | 用故意违规的探针验证它确实会失败，再删掉探针 |
| **新模块要记得 `include`** | 加 `topolib-forge` 时忘了改 `settings.gradle`，Gradle 直接报"项目不存在" | 新增模块先改 `settings.gradle` |
| **MC 模块的插件要写在模块里** | 根脚本不能统一加 `legacyforge` | 每个接触 MC 的模块各自 `plugins { id 'net.neoforged.moddev.legacyforge' }` |

### 3.5 跨维度

| 坑 | 表现 | 正确做法 |
|---|---|---|
| **跨维度连接没人拦** | M1 的 `connect` 只查了自连和资源类型，不同维度的节点能连成一张网 | `connect` 增加维度检查，返回 `DIMENSION_MISMATCH`；v0.1 明确不支持跨维度 |
| **单维度世界访问器** | 最初按 `ServerLevel` 写访问器，另一维度的节点在结算时取不到容器、被当成失效注销 | 访问器必须是<b>跨维度</b>的：`ServerWorldAccess` 按维度路由到对应 `ServerLevel` |

### 3.4 测试设计

| 坑 | 表现 | 正确做法 |
|---|---|---|
| **守恒断言写反** | 断言"搬运量 == 总量变化"，但守恒的意思恰恰是总量不变 | 守恒要断言"前后总量相等"，搬运量单独断言 |
| **网络标识与登记顺序相关** | 断言"同样的图必须得到同样的标识"会失败 | 标识是本地不透明值，随登记历史变化；测试应比较**划分**而不是标识数值 |
| **同类节点互连被自己挡住** | `NodeType` 曾禁止"连接声明指向自己的类型"，导致信标↔信标非法 | 这是必须支持的能力；禁止的是**节点连自身**，那属于连接判定 |
| **死代码诊断项** | `LIMIT_REACHED` 永远不会触发（连接时已被上限挡住） | 发现不可达就删掉，不要留"防御性"死代码 |
| **未加载的代理仍在搬运** | 收集阶段最初没检查"收集方自己是否已加载"，结果替一个未加载的接收方把源抽干，资源卡在缓冲里 | 收集方与分发方都必须先检查 `world.isLoaded(node)`，再动手 |
| **默认参数是 0 的陷阱** | `networkCapacity` 默认 0，按"不限"理解；接上缓冲管线后表现为"结算完全不动" | 缓冲容量必须是正数；改动默认值时同步检查所有依赖它的路径 |
| **大文件别用脚本直接拼** | 用 PowerShell 拼接 `Topology.java` 时 `AddRange` 数组类型转换失败，把整个文件截断成 251 行 | 拼接前后都校验行数与首尾内容；发现失败立刻 `git checkout --` 恢复，再换写法重做 |
| **库的类在运行时根本不存在** | 服务器起来了，随后 `NoClassDefFoundError: .../StorageResolver`——Forge 的模块层只认带 `mods.toml` 的 jar，依赖 jar 里的类不可见 | 把底层各模块的 class 并进 mod jar（改 `jar` 任务的 `from`）。`jarJar project(...)` 对 Gradle 项目依赖不生效，实测产出 0 个嵌套 jar |
| **Forge 只扫 jar，不扫 classes 目录** | 测试模组完全没被加载：服务器起来了但 `[SELFTEST]` 一行没有，也没有报错 | 自己的项目产物是 classes 目录，需把 jar 复制进 `run/mods`；依赖项目才是 jar，所以会被扫到 |
| **产物名带版本号后，旧 jar 会留在 build/libs** | 一直检查 `topolib-forge.jar`（14 KB 的旧文件），实际产物是 `topolib-forge-0.1.0.jar`（125 KB），白排查好几轮 | 排查打包先看时间戳与版本号，别只看名字 |
| **缺 `pack.mcmeta` 会让语言文件全失效** | 界面里 `topolib.screen.tab.run` 这种原始键直接显示出来。日志早有 `Missing metadata in pack mod:...` 警告，被忽略了 | 每个模组 jar 都要有 `src/main/resources/pack.mcmeta`（1.20.1 用 `pack_format: 15`），否则 Forge 不把它的资源包注册进去；缺了还可能弹"Warning while loading mods"挡住启动 |

### 3.6 v0.1 功能补齐期（2026-11-27 深夜）

| 坑 | 表现 | 正确做法 |
|---|---|---|
| **总开关不能顺手也拦登记** | 第一版在 `registerNode` 里也判了 `enabled`，看着很"一致" | 关引擎是"不结算"，不是"假装世界上没节点"。若登记也被拦，下一次落盘会把全部节点写成空列表——**改个配置等于删档** |
| **两阶段里同一条边各走一次** | 10% 损耗的边，收集扣一次、分发再扣一次，实际每 tick 吃掉 19% | 损耗只在**交付**（分发）时扣；收集是从相邻容器抽进缓冲，不计损 |
| **`rateLimit` 直接除以 20** | 配 10/秒 得到 0，表现为"怎么都不传" | 换算出每 tick 上限后取 `max(1, …)`；0 仍然表示"不限" |
| **排除表与「重置自动」混在一起** | 断开写排除、重置却不读排除，结果"重置"后照样连不上 | 两者的关系写进方法文档：`disconnectAuto` 写排除，`clearAutoLinks` 连排除一起清（重置 = 让扫描重新接管） |
| **枚举新增值会改 `ordinal()`** | 连接结果靠 `ordinal()` 在包上传递，往中间插值会让两端错位 | 新结果码一律**追加在末尾**；同时把 `PROTOCOL` 从 `"1"` 提到 `"2"`（快照结构变了，两端不一致就该被 Forge 拒绝） |
| **改了包结构忘了升协议** | 客户端旧包读新包会错位，表现为随机崩溃 | 只要字段增减就升 `PROTOCOL`；协议不匹配时 Forge 直接拒连，比错位读好查得多 |
| **中文断言里用了英文引号** | 测试源码 `"…"扫描别连"…"` 直接编译失败，而且错误位置指向行号而非引号 | 中文文档/断言里嵌引用一律用 `「」`，别在 Java 字符串里写 `"` |
| **`setEdgeAttrs` 靠删边重加** | 边是值类型，没有就地修改 | 批处理里删+加，方向不变；同时要注意"没有边"与"全被停用"是两种状态（前者返回 `false`，后者 `edgePlan` 返回 `null`） |
| **重命名不能碰身份** | `NetworkId` 与 `displayName` 分离后，改名若顺手 reconcile 会换 id，缓冲看起来"丢了" | 改名只换 label，不动 assignment / buffer / component（设计不变量 I3） |

---

## 四、和设计文档不一样的地方

| 设计文档 | 实际实现 | 原因 |
|---|---|---|
| §5.4 分配用 DRR（差额轮询） | **整数水位法**（max-min fairness） | 结算时需求已通过模拟精确已知，DRR 的"不知道未来需求"前提不成立；单次调用里 DRR 要么收敛慢要么被轮数上限截断 |
| §6.1 `NodeHost` 接口 | **未采用**，改为 `WorldAccess.isLoaded` + `StorageResolver` | 原接口把类型/设置/存储混在一起，会造成同一状态有两个来源；拆开后引擎是设置与归属的唯一权威 |
| §8.4 `DataView` 没有复制能力 | 新增 **`copyKey`** | 保留未知字段必须能按实现自身的类型系统整键复制 |
| §7.1 `NodeScreenSpec` | **已实现**（`api/screen`：`NodeScreenSpec` / `FieldSpec` / `ScreenSkin`），界面仍在 `topolib-forge` 的 client 包里 | 库只有一个 MC 世代时没必要再拆一个模块；等接第二个加载器再拆 |
| §9.3 四页签 | **两页**（运行 + 设置），连接列表做在主页面并支持分页与 AUTO 标记；过滤页未做 | 过滤页需要"每节点过滤器"，而当前 `NodeFilter` 只挂在类型默认值上（不落档、不可编辑），先做引擎能力再做界面 |
| §6.1 `NodeRole` | `pulls()` / `pushes()` 把 `RELAY` 也算进去；结算不再写死角色名 | 中继的语义就是"两头参与"；写死角色名会让新增角色必须改结算代码 |
| §6.4 边属性 | `capacity` / `rateLimit` / `lossBasisPoints` / `enabled` **已在结算里生效**；`latencyTicks` / `priority` / `tier` 仍是"存下来但不影响行为" | 前四项是 v0.1 验收项（速率、丢损、停用）；延迟与优先级要有队列/多路径才有意义，属 v0.2+ |
| — | 新增 `Diagnostic.Kind.BLOCKED_EDGE` | 玩家停用一条边之后，"不传"与"没连"在界面上看起来一样，必须能解释 |
| — | 删除 `Diagnostic.Kind.LIMIT_REACHED` | 不可达 |
| §8.2 "未知字段保留" | **收窄为"读档时加载失败的条目才保留"** | 原实现把"本次没写出来的条目"一律写回。玩家拆掉一个节点后，它的条目同样不在写出集合里——两者在数据上无法区分，结果是**拆了又复活、断开又连回**。现在只有"类型未注册"（真正的读档失败）才保留，并补了两个回归测试 |
| — | 网络条目不再保留孤儿项，`Network.displayName` 有了改名入口 | 网络由连通分量重建，孤立的网络条目只是垃圾；改名不碰 `NetworkId`（I3） |
| §6.5 / §10 `TransferRule` | **已落地为 `NodeRule` + `PullRule` / `PushRule` 上下文** | 预制规则由引擎执行；自定义规则在对应阶段替代预制行为，只能通过受限上下文改缓冲。规则挂在 `NodeType` 上，注册时随类型一起声明 |

---

## 四点五、结算管线（v0.2，已重做）

M1 的结算曾是「组件内任意 `OFFER` 送给任意 `ACCEPT` / `STORE`」——把整个连通分量当成全连接池。
读了 Ars 的真实实现后发现不对，已改成**两阶段 + 网络缓冲 + 局部边**。

### 真实模型

| 节点 | 角色 | 实际行为 |
|---|---|---|
| 魔源井 / 魔源池 | `STORAGE` | 真正的资源容器 |
| 信标 | `ACCEPT` 代理 | 只从**自己的入边邻居**抽取，放进**网络缓冲** |
| 锚点 | `OFFER` 代理 | 从**网络缓冲**取出，推入**自己的出边邻居** |

两条关键事实：

1. **边是局部的**。信标只拉它连着的井，不是全网随便拉。
2. **资源必须经过网络缓冲**。`planEdges` 不允许 STORAGE↔STORAGE 直连，所有转移都经过"代理 + 缓冲"。

### 实现

```
收集：每个 ACCEPT / WIRELESS_TX 节点，把自己入边邻居容器里的资源抽进网络缓冲
分发：每个 OFFER / WIRELESS_RX 节点，把缓冲里的资源按最大最小公平分给出边邻居
```

缓冲容量来自 `TopologySettings.networkCapacity()`，**必须为正**——为 0 时什么都搬不动。

### 强源唯一（2026-11-27 新增规则）

> **一个网络里至多允许一个强源**（`ResourceStorage.creative()`，即内容无限、抽取不减的那种）。
> 弱源（普通容器，有 IO 与容量限制）数量不限。

三处落实：

| 时机 | 行为 |
|---|---|
| 连边 | 合并后若出现第二个强源，返回 `ConnectResult.STRONG_SOURCE_LIMIT` 拒绝 |
| 结算 | 只让**位置最小**的那个强源参与；其余视为不参与（确定、可复现） |
| 诊断 | 若已存在多个（读档恢复、或运行期容器变成无限源），报 `STRONG_SOURCE_MULTIPLE` |

---

## 四点六、自动扫描
`Topology.scan()` 做一次扫描，由加载器按节奏调用（Forge 层是每 20 tick 一次）。

规则：

| 项 | 行为 |
|---|---|
| 触发条件 | 节点有 `SCANNER` 角色、设置了范围、且自身已加载 |
| 候选 | 空间索引范围查询 → 按轴裁剪 → 排除自身、跨维度、未加载、不承载资源的节点 |
| 建边 | 走 `connect` 的完整判定（过滤器、方向、资源、强源唯一、上限），边属性 `auto = true` |
| 回收 | 目标不在候选里了（跑出范围/被拆），删除该自动边；**手动边不回收** |
| 上限 | 单次每个扫描器最多 64 条，防止大范围扫描卡死 |
| 确定性 | 候选用 `TreeSet` 按位置排序 |

空间索引由 `Topology` 自己维护，注册/注销/读档时同步更新。

---

## 四点七、实机自测

`topolib-test` 是游戏内测试载体：用命令创建虚拟节点（不铺方块物品），
并带一个自动自测 `TopolibSelfTest`——开服后跑完整场景、打 `[SELFTEST]` 日志、自己关服。

```powershell
$env:JAVA_HOME = "D:\Java\jdk 17"
cd libraries\Topolib
.\gradlew.bat --offline --no-daemon :topolib-test:runServer
```

首跑前需要有 `topolib-test/run/eula.txt`（内容 `eula=true`）和 `server.properties`
（`level-type=minecraft:flat`、`online-mode=false`、`max-tick-time=-1`）。
跑完看 `run/logs/latest.log` 里的 `[SELFTEST]` 行。

**2026-11-27 首次全绿**：`ready / created / nodes=2 / connect=OK / moved=100 / sink=100 /
source_empty=0 / scanned=1 / scanner_linked / reload / nodes_after_reload=4 / disconnect`
全部 OK，`failures=0`。

**2026-11-27 深夜（v0.1 功能补齐后）再次全绿**，多了四组检查：
`edge_connect / edge_delivered=27 / edge_capacity=30 / edge_loss=3 / edge_sink=27`、
`exclude_scan / exclude_recorded / exclude_respected / exclude_reset`、
`config_capacity=10000`、`cleared=N`（每次从空拓扑开始）。
`failures=0`，且**可以反复跑**（见下方"自测可重入"）。

### 自测可重入

第一版自测只能跑一次：世界存档里还留着上一轮的节点，第二轮 `create` 全部返回 null、
`nodes_after_reload` 数不对。现在 `run()` 开头先 `resetTopology()`（注销全部节点 + 清虚拟容器），
并打 `cleared=N` 日志。顺序不能反：先清拓扑再建节点，否则新节点会被"已登记"挡掉。

> 这一条顺带暴露了持久化的一个真 bug：见第四节表格最后两行（拆除/断开的条目被"未知字段保留"
> 逻辑写回，表现为拆了又复活）。已修并补了两个回归测试。

---

## 四点八、M3 客户端层（已实现，画面需实机确认）

| 组成部分 | 实现 | 验证 |
|---|---|---|
| 网络包 | `RequestState` / `LinkAction` / `SettingsUpdate` / `NodeAction`（C2S），`StateSnapshot` / `ActionResult`（S2C） | 编译 + 服务端自测 |
| 链接器 | 右键节点 A 再右键 B：**已连则断开、未连则连接**（与设计 §9.2 一致）；潜行右键取消选择 | 编译 + 物品注册自测 |
| 状态同步 | 打开界面与每 20 tick 请求一次；客户端只缓存服务端推来的快照 | 编译 |
| 运行页 | 类型、网络、缓冲条、连接数；大数字缩写；**连接列表分页（每页 5 条）+ 自动边 `A` 标记 + 排除条数** | ✅ 截图确认 |
| 设置页 | 按 `NodeScreenSpec` 渲染字段；开关**读各自字段**、可点击；数值用输入框 + 底部「应用」 | ✅ 截图确认 |
| 光束渲染 | `RenderLevelStageEvent` 里**手写两个顶点**画线段（一条中心线 + 六向偏移伪装粗度） | ✅ 截图确认 |
| 范围框 | 按节点的 `showRange` / `range` / `offset` 画线框；偏移与扫描用的是同一组值 | ✅ 截图确认 |
| 皮肤 | `ScreenSkin`（背景贴图 + 配色 + 控件图集），不填则纯色面板 | 编译通过 |

无人值守验证方式：`TopolibAutoShot` 在客户端启动后自动清场、造 1 源 + 7 汇、连边、开界面、
翻页截图、退出（`-Dtopolib.autoshot=true`）。2026-11-27 深夜两轮截图确认了：

- 状态页：标题是类型**显示名**（`测试源`）、Network 编号、Buffer 条、Connections 7、
  分页 `< 1/2 >`、「重置自动」与「应用」按钮
- 设置页：`Enabled = ON`、`Range = 8/6/8`、`Offset = 0/0/0`、`Show range = ON`
  （开关读的是自己的字段，不再是"一律显示总开关"）
- 世界：光束是线段（能看见从源指向各汇的细线，界面打开时也透出来）；
  范围框按配置（8/6/8）画成黄色线框，中心随 offset 移动

截图过程中修掉的显示问题：缺 `pack.mcmeta` 导致所有文案变成原始键；
`Rate` 把内部"未设置"的 `-1` 直接显示给玩家（改为留空）；
设置页的开关一律读 `enabled`（导致 `showRange` 点了没反应也显示错的态）；
开关画出来却不响应点击（现在按"绘制与点击同一套行号"实现）；
标题显示原始类型 id（现在用 `NodeType.displayName()`）。

三条刻意的取舍：

1. **设置用输入框 + 底部「应用」批量提交**：编辑中的框不被服务端快照覆盖（原实现的
   `setIfIdle`），但只在点「应用」时提交——避免每敲一个字符发一次包。
2. **渲染只画服务端同步过的连接**：看不见 = 没同步到，不是"没连上"。这个区别对排查很重要。
3. **超出同步范围的网络只显示计数**：单次快照最多带 32 个邻居位置，防止大网络撑爆包。

---

## 四点九、v0.1 功能补齐（2026-11-27 深夜）

目标是"第一版设计里的大部分功能能真的用"，不是"字段都在"。逐项对照：

| v0.1 项目 | 状态 | 落点 |
|---|---|---|
| 单资源 / 单图 / 同维度 | ✅ | `ResourceKey` + 连通分量；跨维度连接返回 `DIMENSION_MISMATCH` |
| `NodeType` 注册与节点实例 | ✅ | `NodeTypes` + `Topology.registerNode`（返回 `RegisterResult`，能区分"类型没注册/玩家超限"） |
| 六条核心规则 + 自动扫描 | ✅ | 角色语义集中在 `NodeRole.pulls()/pushes()`；`RELAY` 两头参与；`WIRELESS_TX/RX` 经网络缓冲；`SCANNER` 自动建边 |
| 节点级过滤 | ⚠️ 引擎有、界面无 | `Filters` 组合器 + `NodeFilter.canConnect/accepts`；**每节点过滤器还不落档、不能在界面编辑** |
| 自动扫描 + 排除列表 + 重置自动 | ✅ | `excludeAuto` / `isExcludedAuto` / `excludedOf` / `clearExcluded`；`disconnectAuto` 自动写排除表；界面「重置自动」与 `/topolib exclude clear` |
| 网络缓冲 / 守恒 / 速率 / 丢损 | ✅ | 两阶段结算 + 水位法；`TransferReport.moved()` 与 `lost()` 分列；边属性 `capacity` / `rateLimit` / `lossBasisPoints` / `enabled` 真的生效 |
| 端点上限 | ✅ | 每网络节点数（`maxNodesPerNetwork`）+ **每玩家节点数**（`maxNodesPerPlayer`）；超限返回 `PLAYER_LIMIT` |
| `SavedData` 持久化 / owner / 失效清理 | ✅ | 未知字段保留 + **未知类型条目才保留**（修掉"拆了复活"）；放置时写入 owner；失效容器注销 |
| 服务端总开关 / 创造源开关 | ✅ | `TopolibConfig`（`engine.enabled`、`policy.allowCreativeStorage`、上限、扫描/落盘间隔）；核心用 `TopologySettings` 执行 |
| 通用链接器 / 光束 / 范围框 | ✅ | 链接器连接/断开/取消；光束是线段；范围框按实际扫描参数 |
| 通用 GUI：状态 / 连接 / 过滤 / 设置 | ⚠️ 三缺一 | 运行页 +（连接列表分页、AUTO 标记）+ 设置页；**过滤页未做**（依赖"每节点过滤器"先落地） |
| 权限（owner / OP） | ✅ | `TopolibAccess`：无主=公共、有主=本人或 OP；链接器、设置包、节点动作包、命令都走它 |
| 网络改名 | ✅ | `Topology.renameNetwork`（只换 label，不动身份与缓冲）+ `/topolib network rename` |
| 调试命令 | ✅ | `inspect` / `validate` / `stats` / `network list` / `network rename` / `exclude list|clear` / `edge` / `set` / `setrate` |

**没做的（明确留给 v0.2+）**：每节点过滤器与过滤页、`latencyTicks` / `priority` / `tier` 的行为、
`PACKET` 传输模式、边级/网络级过滤、事件 API、图 GUI、性能基准；
预制规则里的 `FILTER` / `CONTROLLER` / `VOID` 也还没做（`CREATIVE` 已在 2026-11-28 落地）。

---



---

## 四点十、Node 注册 / 规则 / 别名 / 绑定（2026-11-28）

目标：注册一个节点应该跟"注册一个注册表变量"同形——**一条链说完"它是什么规则、叫什么、对应哪个方块"**。
之前这三件事分散在 `NodeType.builder` 与 `NodeBindings` 两处，漏一处就只生效一半。

### 现在长这样（附属的真实代码）

```java
NodeRegistration.of(SourceNetworkTopolib.BEACON)      // 类型 id
    .alias("魔源信标")                                  // 别名：界面/列表优先显示它
    .rule(NodeRules.SINK_PULL, NodeRules.WIRELESS_TX)  // 预制规则（也可传自定义规则）
    .linkRule(LinkRule.inbound(STORAGE))               // 能连谁、朝哪连
    .settings(NodeSettings.DEFAULT.withRate(1000))     // 默认设置
    .bindBlockEntity(SourceBeaconTile.class)           // 跟真方块绑定
    .register();
```

### 规则分两种来源

| 来源 | 形态 | 谁执行 |
|---|---|---|
| 预制 | `NodeRules.SINK_PULL / SOURCE_PUSH / RELAY / WIRELESS_TX / WIRELESS_RX / SCANNER / STORAGE` | 引擎 |
| 自定义 | `NodeRules.pull(id, ctx -> …)` / `NodeRules.push(id, ctx -> …)` / `NodeRules.custom(...)` | 规则实现 |

自定义规则拿到的是受限上下文：`suppliers()/targets()`（已由引擎筛掉未加载、失效、边停用的目标）、
`budget()`（节点速率上限）、`bufferSpace()/bufferAmount()`，并且**只能**通过
`deposit(amount)` / `withdraw(amount)` 改网络缓冲。

### 三条硬约束（都有测试）

1. **自定义规则替代该阶段的预制行为**，不同时跑。同时跑就是"引擎算一遍、规则再算一遍"，
   同一份资源会被搬两遍（`CustomRuleTest` 的两个 `ReplacesPreset` 用例）。
2. **预算与缓冲容量由引擎守住**：规则想超额也存不进去；拉取阶段超出预算的部分不该被抽出
   （规则要自己先看 `budget()`，这是规则实现的契约）。
3. **损耗必须用 `ctx.lost(...)` 单列**，进 `TransferReport.lost()`；混进守恒断言会误报。

### 角色是推导出来的

`NodeType.Builder` 在只给了规则、没给角色时，从预制规则推出角色
（`SINK_PULL→ACCEPT`、`SOURCE_PUSH→OFFER`、`RELAY→RELAY`、`SCANNER→SCANNER`、`STORAGE→STORE`…）。
所以注册节点不需要同时维护"规则表"和"角色表"两份东西；自定义规则推不出角色，需要显式给。

### 别名

`alias` 与 `displayName` 分工：`displayName` 是可翻译的完整名，`alias` 是"列表里一行放得下"的短名。
界面标题优先用 `alias`（`EndpointScreen.title`），没有才回退 `displayName`。

### 已验证 / 未验证

- **已验证**：api 8 个 + core 5 个规则测试；319 个单测全绿；Ars 附属改用新门面后编译通过。
- **未验证**：Ars 的 tile 仍在自己搬一份（双泵还没拆）。要拆掉它，得先把
  `SourceDeviceSettings` 同步成库的 `NodeSettings`、把 `lossPercent` 映射成默认边属性——
  这两项没做完之前，删 tile 逻辑会变成"看起来在传、语义变了"。

---

- **只支持"单一资源 × 一个 long 数量"**：魔力、魔源、FE/RF、mB 流体（每种流体一个句柄）、
  Mekanism 化学品都能接；**物品不行**（不是标量），**GT/IC2 的电压电流也不行**（语义在边上）。
- **物品需要先改模型**：需要"载荷 + NBT + 多入口缓冲 + 槽位规则归适配器"，
  详见 `DESIGN.md` §6.7.2。接口形状未定，越晚改代价越大。
- **物品只支持"每种物品一张网"**：`ItemStorageView` 已把 `IItemHandler` 包成单一物品视图，
  实机自测通过；但同一张网运多种物品（多资源缓冲）未实现，需要把网络缓冲从 `long` 改成小库存。
- **线缆直传模式（模式 B）预留不实现**：GT/IC2 的能量网本身成熟，替换是负收益；
  正确做法是 capability 互操作。详见 `DESIGN.md` §6.7.1。
- **每节点过滤器还没有落档与界面**：`NodeFilter` 目前只挂在 `NodeType.defaultFilter()` 上，
  所以"这个节点不能连那种类型"是**类型级**的，不是**节点级**的。过滤页排在它后面。
- **`latencyTicks` / `priority` / `tier` 只存不用**：延迟要有队列、优先级要多路径、
  tier 要有等级体系才有意义，属于 v0.2+。`capacity` / `rateLimit` / `lossBasisPoints` / `enabled` 已生效。
- **网络协调是全量重算**：每次结构变更 `O(节点数)`。正确性优先，性能等有压力再说。
- **边表只增不减**：删除靠失效标记，长时间高频增删会让边表缓慢增长。
- **`split` 的成员表维护是 `O(旧分量)`**：桥被删时才触发。
- **没有性能基准**：设计文档里的 p99 门槛还没实测。
- **客户端层在 `topolib-forge` 里**：`EndpointScreen` / `TopolibRender` / `LinkerItem` 都放在 forge 模块的
  `client` / `item` 包下，没有独立的 `topolib-client`。只有一个加载器时代这样做更省事，
  接第二个加载器时再拆（API 侧的类型已经在 `api/screen` 里，不需要动）。
- **`topolib-forge` 的运行时验证只有自测**：模组入口、配置、命令、界面、渲染都靠
  `topolib-test` 的命令与自动截图验证；真实附属（Ars）的接入尚未开始，玩家实际操作路径
  （拆方块、跨区块、多人权限）还没逐个走过。

---

## 四点十一、缓冲模型迁移（进行中）

目标：从"网络共享缓冲"迁到**每个节点本地缓冲 + 边搬运**（图二模型）。
网络缓冲只保留给 `WIRELESS_TX` / `WIRELESS_RX` 这种跨端点通道。

### 已完成（数据层，`84bfcd9`）

- `NodeSettings.bufferCapacity`：未设置=默认 10000，0=不缓冲，`Integer.MAX_VALUE`=不限；
- `Topology.nodeBuffer / nodeBufferCapacity / setNodeBuffer`；改设置时按容量夹取，注销时清理；
- 存档每个节点写 `nodeBuffer`，读档恢复；
- `NodeBufferTest` 6 个用例，总测试 337。

### 已定决策

- **泉保留"每 tick 向附近容器推"的外部行为**（不经过网络的方块自身逻辑）。
  迁移前它已经不再直接写网络缓冲、只能被启用的收集端沿边抽（`27b3de9`）；
  迁移后进一步变成"无限本地缓冲"；
  关掉收集端（信标）就断流，但不会影响它自己往附近罐子推的那条路。
- 两条路的速率各自限：网络抽取受 `getTransferRate`/节点速率约束，附近推送受同一速率约束，
  合计可能超过名义速率——这是"罐子语义"的自然结果，不做全局令牌。

### 待做

1. 结算层：收集写节点本地缓冲、分发从节点本地缓冲取；`WIRELESS_TX/RX` 保留网络缓冲；
2. `CREATIVE` 不再直接写网络缓冲，改为"无限本地缓冲，只能被边抽"；
3. 适配 Ars：信标（拉+TX）、锚点（RX+推）、泉（无限容器 + 保留附近推送）；
4. 改造 `SettlementTest` / `RoleTransferTest` / `CreativeNodeTest` 等依赖网络缓冲的断言；
5. 实机验收：关信标断流、存档重载、区块卸载重载。

---
## 四点十二、网络本体与计分（2026-11-28）

目标：网络不再是"任意连通分量"，而是有"本体"（决定 owner/默认名）的实体；
孤立节点、只有消费端的图不成立网络。

### 计分（`CorePriority`）

有效角色加权求和 + 类型 `coreScore` 调整；`notCore()` 强制排除：

| 角色 | 权重 |
|---|---|
| CREATIVE | +1000 |
| CONTROLLER | +700 |
| OFFER | +300 |
| ACCEPT | +200 |
| WIRELESS_TX | +60 |
| WIRELESS_RX | -260 |
| RELAY | +80 |
| STORE / SCANNER | 0 |

阈值：≥1000 强源；≥300 相对强源；≥100 收集端；<100 不可当本体。
同分按位置字典序；关闭节点不参选；本体关闭自动降级，无人可选则网络解散；
新本体加入迁移 owner 与默认名（NetworkId 不变）。

### 网络成立条件

- 分量至少 2 个节点；
- 至少 1 个启用且分数 ≥100 的本体；
- 否则 `networkAt = null`，不挂网络标记；断开立即重算。

### 同时修掉的行为

- 创造源不再直接写网络缓冲，只能被**启用的收集端沿边抽**：
  信标关掉 = 没人抽 = 泉不产出（用户实测的"关信标仍被填满"由此修复）；
- 关闭节点不参与任何相、不能被抽/被塞、不参与本体选举（补完）。

### 仍未做

- 节点本地缓冲的结算迁移（图二）；
- 本体变化时默认名的展示（UI 侧还没读 owner/alias）。

---
## 四点十三、结算迁移到"节点本地缓冲 + 边"（2026-11-28）

严格模型：

- 每个节点只有**内部缓冲**（`NodeSettings.bufferCapacity`，默认 10000）；
- 容器（罐子/池）不是节点缓冲，只是**外部端点**；
- 收集端从入边邻居的**容器**抽进自己的缓冲；分发端从自己的缓冲推给**出边邻居的容器**；
- 同一条边一 tick 只走一个方向：对端能拉且本端有容器 → 由对端拉，否则由本端推；
- 损耗记在"跨边交付"那一步；拉取前先模拟实际可抽量，避免损耗算在请求量上；
- 网络缓冲只服务 `WIRELESS_TX`/`WIRELESS_RX`；
- 创造源只能被启用的收集端沿边抽（关信标即不产出）；
- `moved` 只统计真正进入外部容器的量；拉进节点缓冲不算交付。

同时按新语义重写了 `SettlementTest` / `EdgeAttributesTest` / `PolicySettingsTest` /
`CreativeNodeTest` 的失败场景（不是改数字，而是重建"谁把多少从哪搬到哪"的场景）：

- 收集场景改成"容器 → 收集端自己的缓冲"；
- 交付/边属性场景改成"预填缓冲的推节点 → 容器端点"；
- 守恒断言改成"容器 + 节点缓冲 + 网络缓冲"；
- 创造源容量断言从网络容量改成收集端缓冲容量。

测试：342 全绿。仍未迁移：**自定义规则上下文**仍通过 `deposit/withdraw` 操作网络缓冲
（预制规则已用节点缓冲），下一轮改。

---
### 实机验收清单（严格模型）

| # | 操作 | 预期 |
|---|---|---|
| 1 | 罐子 100 → 信标 → 锚点 → 空罐，速率 100，settle 一 tick | 汇罐 +100；信标/锚点节点缓冲回落到 0 |
| 2 | 同上，关信标（Shift+右键） | 汇罐不再增长；`/topolib inspect` 的信标节点缓冲不增长 |
| 3 | 只放信标 + 罐子，不放锚点 | 罐子不涨；`inspect` 的网络通道有存量 |
| 4 | 关锚点 | 不交付；资源停在网络通道；锚点节点缓冲为 0 |
| 5 | 存档退出重进 | 端点节点缓冲数值保留 |
| 6 | 泉（速率 100）接信标 | 泉不直连网络；只有启用的信标能抽它 |

引擎层已用 `ArsFlowTest` 覆盖 1–4 的等价场景；实机仍需人工核对方块/界面表现。

---
## 四点十四、关闭节点 = 连通性摘除（2026-11-28，实机反馈）

实机拓扑 A(泉)-B(信标1)-C(信标2)-D(锚点)：

- B 关、C 开 → D 停（符合预期）；
- B 开、C 关 → D 仍被注入（**bug**）。

根因：网络缓冲按**连通分量**共享，关闭的 C 仍在图里，所以 B 和 D 仍属同一网络；
D 的 `WIRELESS_RX` 直接读 B 的 `WIRELESS_TX`，根本不经过 C。

修法：`reconcile` 只把**启用**的节点算进连通性（等于关闭即从图中摘掉），
关闭节点不再持有网络标记；重新打开后重新建立。
这取代了之前"关闭不拆图"的临时决定——实测证明用户期望关闭节点起**断路**作用。

测试：`ArsFlowTest` 拆成"关第一个/关第二个信标"两个独立场景；
`PersistenceTest`/`CoreElectionTest` 按断路语义更新；351 全绿。

---
## 四点十五、强源唯一改为可选策略（2026-11-28）

默认**允许多个无限源在同一网络**（节点缓冲下吞吐相加，没有正确性问题）。
`TopologySettings.uniqueStrongSource`（库配置 `uniqueStrongSource`，Ars 配置
`enforceUniqueStrongSource`）默认 `false`；开启后才拒绝，并区分两种原因：

- `STRONG_SOURCE_LIMIT`：往已有网络里塞第二个强源；
- `STRONG_SOURCE_MERGE`：合并两个各自已有强源的网络。

诊断 `STRONG_SOURCE_MULTIPLE` 只在策略开启时报告（关闭时多强源是合法状态）。
链接器/Ars 链接器都把这两个结果映射成明确文案。

测试：`StrongSourcePolicyTest` 覆盖默认放行、限额、合并三种情况；
原有"拒绝第二个强源"的用例显式开启策略。355 全绿。

---

## 四点十六、残留缓冲排水（2026-11-28，实机反馈）

现象：锚点自己缓冲里还有资源，但输入断开（或所在分量没有网络）后，不再向周围罐子输出。

根因：关闭节点会从连通性里摘掉；"锚点 + 罐子"没有可当本体的节点，因此不成立网络，
`settle` 只遍历网络，这个分量根本不会结算——缓冲里的存量就永久卡住了。

修法：`settle` 在网络遍历之后，对**没有网络的分量**再跑一遍"只分发"：
不收集、不无线、不创造，只把各节点已有的缓冲推给相邻容器。
网络成立条件/身份规则不变；只是允许存量排水。

测试：`ArsFlowTest` 新增"有网络但无输入"与"输入被切断后"两个排水场景；357 全绿。

---

## 六、多加载器策略

架构上已经准备好了：核心三层零 MC，`topolib-mc` 零加载器（由纯度检查强制）。

但要注意**产物不能共用一个 jar**：

| 层 | 跨加载器 |
|---|---|
| graph / api / core | 同一份源码、同一个 jar |
| mc | 同一份**源码**，但产物要按平台重新映射（Forge 用 SRG，Fabric 用 Intermediary） |
| forge / fabric / neoforge | 各写一份，每份几百行 |

所以目标是「一份源码 → 三个构建变体」，不是「一个 jar 通吃」。
统一用 Mojmap 编译是前提，Parchment 只影响参数名不进字节码，不构成障碍。

**时机**：先让 Forge + Ars 跑通，拿到唯一可信的加载器实现，再照抄出 Fabric / NeoForge。
三份都未验证的代码同时推进，出问题分不清是库的错还是某个平台绑定的错。

---

## 七、提交记录

| 提交 | 内容 |
|---|---|
| `9eced7d` | 设计文档 v2.1 |
| `628479d` | README 与 LICENSE |
| `ac6699b` | M0 图内核 |
| `28b1a4b` | M1 上半：api 与 core |
| `8e5b6ad` | M1 补完持久化 |
| `672a774` | M2 上半：Minecraft 适配层 |

---

## 八、下一步

1. **每节点过滤器 + 过滤页**：`NodeState` 持有 `NodeFilter`、序列化进节点条目，
   然后界面加第三页（白/黑名单按类型、资源、维度、owner）。这是 v0.1 唯一还缺的功能项。
2. **接到真实附属**：先把 Ars 接进来（无存档包袱），再考虑 Botania（需要迁移器）。
3. **性能基准**：把设计文档 §12.5 的门槛真正测出来（现在全是正确性测试）。
4. **多加载器**：等 Forge + Ars 跑通之后再动；核心三层已经可复用。
5. **边属性的行为补全**：`latencyTicks`（延迟队列）、`priority`（多路径择优）、`tier`（等级不匹配拦截）。
6. **事件 API**：`NodeAdded/Removed`、`LinkAdded/Removed`、`TransferPre/Post`——附属要联动时需要。

---

*本文件随进度更新；改动实现时请同步更新第三节。*
