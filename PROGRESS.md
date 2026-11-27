# Topolib 进度与踩坑记录

> 更新：2026-11-27
> 用途：记录「做到哪了」「哪些坑已经踩过」「哪些东西和设计文档不一样」。
> 设计取舍看 [DESIGN.md](DESIGN.md)，这里只记事实与教训。

---

## 一、当前状态

| 模块 | 依赖 | Java | 职责 | 测试 |
|---|---|---|---|---:|
| `topolib-graph` | 无 | 8 | 图、增量连通性、空间索引、公平分配 | 92 |
| `topolib-api` | graph | 8 | 值类型、角色、连接策略、过滤、设置 | 70 |
| `topolib-core` | api + graph | 8 | 网络协调、连接判定、结算、诊断、持久化 | 61 |
| `topolib-mc` | core + MC | 17 | 类型转换、NBT 适配、SavedData、世界访问 | 24 |
| `topolib-forge` | mc + Forge | 17 | 模组入口、节点登记门面、tick 结算、命令 | 0（需实机） |
| `topolib-client` | — | — | 通用界面、链接器、渲染 | 未开始 |

**合计 247 个测试，全部通过。** 前三个模块零 Minecraft 依赖，由 `verifyCorePurity` 任务在构建时强制。

进度：M0 完成、M1 完成、**M2 完成**（适配层有测试；加载器层只做到编译通过）。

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

---

## 四、和设计文档不一样的地方

| 设计文档 | 实际实现 | 原因 |
|---|---|---|
| §5.4 分配用 DRR（差额轮询） | **整数水位法**（max-min fairness） | 结算时需求已通过模拟精确已知，DRR 的"不知道未来需求"前提不成立；单次调用里 DRR 要么收敛慢要么被轮数上限截断 |
| §6.1 `NodeHost` 接口 | **未采用**，改为 `WorldAccess.isLoaded` + `StorageResolver` | 原接口把类型/设置/存储混在一起，会造成同一状态有两个来源；拆开后引擎是设置与归属的唯一权威 |
| §8.4 `DataView` 没有复制能力 | 新增 **`copyKey`** | 保留未知字段必须能按实现自身的类型系统整键复制 |
| §7.1 `NodeScreenSpec` | **尚未实现**，推迟到 client 模块 | 没有消费者时先把接口定下来是过度设计 |
| — | 删除了 `Diagnostic.Kind.LIMIT_REACHED` | 不可达 |

---

## 五、已知限制

- **`topolib-forge` 只做到编译通过**：模组入口、事件订阅、tick 结算、命令都写好了，但**没有实机验证**。事件总线注册、命令树、`SavedData` 落盘时机这些都需要 gametest 或实机才能确认。
- **只做了直供**：同一网络内 `OFFER` 送 `ACCEPT` / `STORE`。无线缓冲（`WIRELESS_TX` / `WIRELESS_RX`）与 `RELAY` 只有角色定义，没有传输行为。
- **网络协调是全量重算**：每次结构变更 `O(节点数)`。正确性优先，性能等有压力再说。
- **边表只增不减**：删除靠失效标记，长时间高频增删会让边表缓慢增长。
- **`split` 的成员表维护是 `O(旧分量)`**：桥被删时才触发。
- **没有性能基准**：设计文档里的 p99 门槛还没实测。
- **`topolib-client` 未开始**：界面、链接器、渲染都还没有。

---

## 六、提交记录

| 提交 | 内容 |
|---|---|
| `9eced7d` | 设计文档 v2.1 |
| `628479d` | README 与 LICENSE |
| `ac6699b` | M0 图内核 |
| `28b1a4b` | M1 上半：api 与 core |
| `8e5b6ad` | M1 补完持久化 |
| `672a774` | M2 上半：Minecraft 适配层 |

---

## 七、下一步

1. **`topolib-forge`**：模组入口、节点注册入口、服务端 tick 结算、`/topolib` 命令。
2. **`topolib-client`**：通用界面、链接器、光束渲染。
3. **接到真实附属**：先把 Ars 接进来（无存档包袱），再考虑 Botania（需要迁移器）。
4. **性能基准**：把设计文档 §12.5 的门槛真正测出来。

---

*本文件随进度更新；改动实现时请同步更新第三节。*
