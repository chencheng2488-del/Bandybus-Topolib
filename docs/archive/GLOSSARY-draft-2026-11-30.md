# 开发者术语手册（以 Topolib 为语境）

> 目的：解释工程里常见、但第一次听不一定懂的术语。不是词典，重点回答三件事：
> **是什么、为什么重要、在 Topolib 里怎么用。**
>
> 读法：先看第 0 节的 10 个高频词；后面的表按需查。
> 说明：本文是工程口语解释，不是学术定义；术语后的“Topolib”是例子，不是定义的一部分。
> Topolib 的版本、CI job 数和问题状态会随仓库变化；涉及当前支持范围时，以 `ADAPTERS.md` 和最新构建结果为准。
>
> 如果你对 Java / Gradle / Maven / GitHub 生态几乎没概念，先读
> [ECOSYSTEM_PRIMER-draft-2026-11-30.md](ECOSYSTEM_PRIMER-draft-2026-11-30.md)：它从“源码怎么变成玩家能装的 jar”讲起。

---

## 0. 先懂这 10 个

### 0.1 回归面（Regression Surface）

**是什么**

一次改动可能影响到的所有行为、代码路径、消费者和运行环境的集合。工程口语，也常叫“影响面”；和“爆炸半径（blast radius）”接近。

可以粗略理解成：

```text
回归面 ≈ 改动的代码路径 × 依赖它的模块 × 消费者 × MC 版本 × 数据形态
```

**为什么重要**

改一行代码，真正要验证的往往不是这一行，而是它下游的所有承诺。回归面越大，需要的测试、回归验证和发布窗口越大。

**Topolib 例子**

改 `Topology.collect()` 的守恒逻辑，回归面至少包括：

- 结算数值（moved/lost/created）；
- 守恒不变量；
- 节点缓冲与网络缓冲；
- 自定义 PullRule；
- GUI 显示；
- 存档/读档；
- 事件 `SettlementEvent`；
- Ars/Botania 两个消费者；
- 1.12.2–1.21.1 的适配器 CI。

所以这类改动不能只看“测试绿了”，还要看“回归面覆盖到了没有”。

**怎么缩小**

- 把改动拆小，一次只改一个职责；
- 用测试锁定契约和不变量；
- 用特性开关/配置隔离新行为；
- 加兼容层，避免一次改到所有版本；
- 批处理/缓存，减少重复路径。

**为什么推荐懂**

评审时先问“这次改动的回归面多大”，比直接问“代码对不对”更能决定要不要拆、要不要加测试、要不要延后发布。

---

### 0.2 CI/CD

**是什么**

- **CI（Continuous Integration，持续集成）**：每次提交/PR 自动构建、跑测试、做静态检查，缩短发现集成问题的时间。
- **CD**：
  - **Continuous Delivery（持续交付）**：任何时候都能产出一个可发布版本；
  - **Continuous Deployment（持续部署）**：通过检查后自动部署到生产。
- **Pipeline（流水线）**：CI/CD 里的阶段，例如 checkout → setup JDK → build → test → package → publish。

**为什么重要**

多版本项目靠手工验证是不可行的。Topolib 的远期兼容方向包括较旧和较新的 Minecraft 版本；这不等于这些版本都已实现或纳入当前支持承诺。当前覆盖情况、计划和验证深度应以 `ADAPTERS.md` 为准，并让每个已承诺适配器都有相应 CI 检查。

**Topolib 例子**

配套代码审查时，`.github/workflows/ci.yml` 有 9 个 job；具体数量会随仓库变化：

- core：纯 JVM 测试 + `verifyCorePurity`；
- Forge 1.20.1、NeoForge 1.21.1；
- Forge 1.12.2/1.16.5/1.18.2/1.19.2；
- Fabric 1.20.1/1.21.1。

多数适配器还跑服务端 selftest；1.12.2 只做可复现构建，并在注释里写明原因——这是诚实的 CI，不是“为了全绿而全绿”。

**代价**

- CI 时间、机器成本；
- flaky（不稳定）测试会让人开始忽略红色；
- workflow 重复会漂移（审查基线中的 `build.yml` 和 `ci.yml` 有重复）。

**为什么推荐**

CI 能验证被任务覆盖的版本和路径，不能代替明确的支持政策，也不意味着影响范围本身变小。没有构建或测试证据的多版本支持，应标成计划而非已支持。CD 对库来说通常是“自动发布 jar / release”，不一定是部署服务器。

---

### 0.3 技术债（Technical Debt）

**是什么**

为了短期交付而做的妥协，未来要付“利息”的设计/实现选择。比如：

- 一个类承担太多职责；
- 存档和业务逻辑耦合；
- 用 sourceSet 拼接跨版本源码；
- 测试只覆盖 happy path。

**为什么重要**

技术债本身不是罪。故意借债（例如先发 beta）可以换速度；危险的是**不记录、不评估利息、不还**。利息会表现为：每次改动回归面变大、修复时间变长、没人敢动核心代码。

**Topolib 例子**

- `Topology` 同时负责注册、扫描、结算、持久化等多条链路，是“结构债”；具体行数应以审查时的代码基线为准；
- 读档失败后仍允许保存的路径，会形成“数据安全债”；
- 1.18.2 sourceSet 拼接，是“跨版本兼容债”；
- 文档矩阵落后，是“沟通债”。

**和“屎山”的区别**

- 技术债：知道欠了什么，能列出还款计划；
- 屎山：债、耦合、无测试、无文档、无人敢改，叠加在一起。

**为什么推荐懂**

懂技术债的人不会说“全部重写”，而会问：哪笔债利息最高？先还 P0，再还结构债，最后还文档债。

---

### 0.4 耦合（Coupling）与内聚（Cohesion）

**是什么**

- **耦合**：模块之间互相依赖的程度。越低越好。
- **内聚**：一个模块内部元素的相关程度。越高越好。

**为什么重要**

- 耦合高 → 改 A 可能坏 B，回归面大；
- 内聚低 → 一个类里塞了不相关的事，难理解、难测试、难复用。

**Topolib 例子**

- `graph/api/core` 对 Minecraft 零依赖，是低耦合的正面例子；
- `Topology` 同时管注册、扫描、结算、存档、诊断，是低内聚的负面例子；
- `NetworkReconciler` 只做“连通分量 → 稳定网络身份”，是高内聚的正面例子。

**为什么推荐懂**

“拆 `Topology`”不是审美，而是降低耦合/提高内聚，从而缩小回归面。

---

### 0.5 不变量（Invariant）与契约（Contract）

**是什么**

- **不变量**：在某个范围内永远为真的性质。例如“结算前后资源总量守恒”。
- **契约**：模块对外承诺的行为。例如 `ResourceStorage.extract` 支持模拟调用，实际返回量不能超过请求量。Topolib 当前对模拟插入另有更强的同 tick 保证；不要据此推断模拟抽取量必定等于随后实际抽取量，提交后仍要使用实际返回值。
- **性质测试（Property-based Test）**：不写具体输入输出，而是断言“无论输入是什么，某个性质都成立”。

**为什么重要**

不变量是重构的安全网。你可以换实现，只要不变量还成立，行为就没坏。契约是消费者和库之间的信任基础；契约模糊，消费者就会踩坑。

**Topolib 例子**

- I1 守恒：一次结算中，输出 ≤ 输入 + 缓冲余量；
- I2 确定性：相同输入序列产生相同状态；
- I3 身份稳定：`NetworkId` 不随显示名变化；
- I4 服务端权威：客户端只读，修改要服务端校验。

**为什么推荐懂**

重构前先写不变量测试，比“改完再点点看”可靠得多。Topolib 的 `StrictConservationTest` 就是这种思路。

---

### 0.6 语义化版本（SemVer）与破坏性变更

**是什么**

版本号 `MAJOR.MINOR.PATCH`：

- **MAJOR**：不兼容的破坏性变更；
- **MINOR**：向后兼容的新功能；
- **PATCH**：向后兼容的修复。

**0.x 的特殊性**

`0.y.z` 表示尚处初始开发阶段；SemVer 对 0.x 的兼容承诺较弱，但这不是随意破坏消费者的理由。项目可以通过 API 冻结、变更日志和迁移政策提供比 0.x 默认规则更明确的承诺。

**Topolib 例子**

- `0.2.0-beta.0`：beta，预发布；
- 稳定/实验/内部三级 API；
- 如果删掉稳定方法，通常应按项目版本政策视为破坏性变更；先 `@Deprecated` 并保留迁移期，是 Topolib 可采用的兼容政策，不是 SemVer 规范对所有项目的硬性要求。

**为什么推荐懂**

版本号不是装饰，是承诺。消费者会用版本范围决定“敢不敢升级”；你随手破坏，别人就会锁版本。

---

### 0.7 API 冻结（API Freeze）

**是什么**

对外承诺：某组公开类型/方法/语义在某个版本后不再破坏性变化。

**冻结什么**

- 公开类型、公开方法签名、公开常量；
- 已发布产物的类名/包名；
- 稳定 API 的语义。

**不冻结什么**

- 方法体；
- private 字段；
- 包内私有类；
- 测试、日志、注释、缓存。

**Topolib 现状**

`API.md` 已经分了三级：

- **稳定**：冻结后不破坏签名/语义；
- **实验**：可以随 minor 调整，写 changelog；
- **内部**：随时改，不承诺。

所以“冻结”不是“所有东西都不能动”。真正被冻的是稳定 API；`TopologySettings`、`DataView` 等实验 API 仍然可以演进。

**冻结太早的代价**

- 当前还是单资源/单端口模型；以后加多资源、多端口、路由时，稳定 API 可能不够用；
- 为了不破坏冻结，只能加别扭的兼容层，技术债上升；
- 实验 API 和稳定 API 的边界如果画错，后面很难改。

**推荐策略**

1. **稳定 API 不破坏**：现有消费者能继续编译/运行；
2. **实验 API 继续演进**：新抽象先放实验区；
3. **只做加法**：新增方法/类型，不删不改；
4. **弃用过渡**：要删先 `@Deprecated` 并保留约定的迁移期（Topolib 当前建议至少一个 minor）；
5. **最终冻结放到 1.0**：等两个真实消费者 + 多资源/多端口设计验证过，再承诺长期稳定。

一句话：**现在不要“完全解冻”，也不要“最终冻结”；保持“稳定 API 不破坏、实验 API 可演进”最合适。**

---

### 0.8 依赖范围（api / implementation / compileOnly / runtimeOnly）

**是什么**

Gradle/Maven 里声明依赖“在哪个 classpath 可见”：

- `api`：对消费者编译和运行都可见（会传递）；
- `implementation`：仅本模块内部使用，不暴露给消费者编译；
- `compileOnly`：只编译期可见，运行期由别人提供；
- `runtimeOnly`：只运行期可见；
- `testImplementation`：仅测试。

**为什么重要**

- 把内部依赖写成 `api`，会把消费者的 classpath 污染，甚至造成版本冲突；
- 把运行期必须的依赖写成 `compileOnly`，会在运行时报 `NoClassDefFoundError`；
- 多版本/多加载器项目里，依赖范围错一次，可能就是“开发环境能跑，玩家装了就崩”。

**Topolib 例子**

- `topolib-forge-1.20.1` 用 `api project(':topolib-mc-1.20.1')`，因为它要把 MC 层暴露给同项目的消费；
- 消费者通常用 `compileOnly "com.github...:Bandybus-Topolib:..."`，运行期由玩家安装 Topolib jar；
- `libs/` 里的 GeckoLib 是 `compileOnly`，不打进 jar。

**为什么推荐懂**

依赖范围是“谁能看见谁”的边界。边界错了，编译能过，运行会炸；或者能跑，但消费者的依赖被悄悄升级。

---

### 0.9 sourceSet 与 wrapper

**是什么**

- **sourceSet**：Gradle 对“一组源码 + 资源 + 输出”的抽象。`main`、`test` 都是 sourceSet。
- **wrapper**：`gradlew` + `gradle-wrapper.jar` + properties，用来把项目固定在某个 Gradle 版本。

**为什么重要**

- 多版本项目常用 sourceSet 做“共享源码 + 版本 exclude”；这是构建配置选择哪些文件参与编译，不是 Java 语言层面的条件编译。用得好能减少复制，用不好会变成一堆 exclude。
- wrapper 固定 Gradle 版本；旧 MC 版本需要旧 Gradle/ForgeGradle，所以每个旧适配器可能必须带自己的 wrapper。

**Topolib 例子**

- 1.18.2 适配器把 `../topolib-mc-1.20.1/src/main/java` 加进 sourceSet，只排除两个文件，再用 `ServerWorldAccess118`/`Converters118` 顶替；
- 1.12.2/1.16.5/1.18.2/1.19.2 各自带 wrapper，因为 ForgeGradle/Gradle 版本不兼容。

**为什么推荐懂**

看到“sourceSet 拼接”就要想到：这是跨版本兼容的权宜之计，必须有 CI 编译保护；否则版本差异一扩大，构建就会断。

---

### 0.10 分支保护（Branch Protection）与 Required Checks

**是什么**

GitHub 仓库设置：规定哪些分支不能直接 push、合并 PR 前必须通过哪些检查（required status checks）、是否需要 review。

**为什么重要**

CI 只有“阻止合并”才有意义。如果 CI 红了还能直接 push main，CI 就是装饰品。

**Topolib 例子**

- `ci.yml` 和 `build.yml` 都会在 PR 上跑；
- 如果 branch protection 只要求 `build`，那 `ci.yml` 的 9 个 job 可能只是“参考”，不是“门禁”；
- 合并 workflow 前要先确认 required check 的名字，别把门禁删了。

**为什么推荐懂**

它是“流程自动化”的最后一道门。没有门禁的 CI，长期一定被忽略。

---

## 1. 工程与架构

| 术语 | 是什么 | 为什么值得懂 / Topolib 例子 |
|---|---|---|
| 技术债 | 为短期交付做的妥协，未来要付利息 | 见 0.3；`Topology` 结构债、P0 数据债 |
| 屎山 | 技术债 + 无测试 + 无文档 + 无人敢改的叠加状态 | Topolib 不是屎山，但有“大泥球化”前兆 |
| 大泥球（Big Ball of Mud） | 没有清晰边界、模块互相缠绕的架构 | `Topology` 继续膨胀就会靠近这个状态 |
| God class | 一个类承担过多职责 | `Topology` 约 100 个方法，跨注册、扫描、结算和持久化等职责 |
| 耦合 | 模块间依赖程度，越低越好 | 见 0.4 |
| 内聚 | 模块内元素相关程度，越高越好 | `NetworkReconciler` 高内聚 |
| 分层架构 | 按职责分层，依赖单向 | graph → api → core → mc → loader |
| 门面（Facade） | 对外一个简化入口，内部委托 | 拆分后 `Topology` 保留为门面 |
| 适配器（Adapter） | 把一种接口转换成另一种 | `topolib-mc` 把 MC 类型转成 api 类型 |
| SPI（Service Provider Interface） | 核心定义接口，实现由外部提供 | `WorldAccess`、`DataStore` |
| 依赖倒置 | 依赖抽象，不依赖具体实现 | core 不依赖 MC，靠 SPI |
| 值对象（Value Object） | 用值判断相等、通常不可变 | `NodePos`、`TypeId`、`NetworkId` |
| 不可变对象 | 创建后状态不变 | `NodeSettings`、`NodeType` |
| 防御性拷贝 | 对可变输入/输出做拷贝，避免外部改内部 | `NodeType` 的集合用 `unmodifiableSet` + 新集合 |
| 魔法数字 | 没有解释的硬编码常量 | `MAX_AUTO_LINKS_PER_SCAN = 64` 有注释，不算坏魔法数 |
| 死代码 | 永远不会执行的代码 | 拆 `Topology` 时要清理旧 helper |
| 特性开关（Feature Flag） | 用配置控制功能开关 | 配置里的 `enabled`、`allowCreativeStorage` |
| 幂等（Idempotent） | 重复执行结果一致 | 存档/同步、重复 connect 返回 ALREADY |
| 原子性（Atomicity） | 要么全部成功，要么全部不发生 | “先模拟再提交”能降低失败概率，但不能单独保证结算具有事务式原子性 |
| 边界条件 | 输入边缘情况 | 0 容量、空网络、未加载区块 |
| 失败快速（Fail Fast） | 错误尽早暴露，不静默继续 | 构造器 null 检查、类型未注册抛错 |
| 可观测性（Observability） | 通过日志/指标/诊断理解系统状态 | `/topolib diagnose`、`TransferReport` |
| 回归面 | 改动可能影响的范围 | 见 0.1 |
| 爆炸半径 | 事故/改动的影响范围 | 和回归面接近，偏“出事后影响多大” |

---

## 2. 测试与质量

| 术语 | 是什么 | 为什么值得懂 / Topolib 例子 |
|---|---|---|
| 单元测试 | 测一个类/函数的纯逻辑 | `topolib-core` 的 165 个测试，不启动 MC |
| 集成测试 | 测多个模块/真实环境组合 | `topolib-test-1.20.1` 的无头自测 |
| 端到端测试 | 从玩家/外部入口走完整流程 | 真实客户端 GUI、链接器、存档 |
| 回归测试 | 防止已修 bug 再出现 | P0 读档失败、守恒漏洞都要补 |
| 冒烟测试（Smoke Test） | 快速确认“基本能用” | 服务器 selftest：注册→连接→搬运→存档 |
| 契约测试 | 验证实现是否符合接口承诺 | 检查 `ResourceStorage` 的模拟插入保证，以及实际抽取量的守恒处理 |
| 性质测试 | 断言“任意输入下某性质成立” | 守恒：总量不凭空增加 |
| 模糊测试（Fuzz） | 用随机/异常输入找崩溃 | 坏 NBT、坏过滤器、越界返回值 |
| 黄金测试（Golden Test） | 和固定快照对比 | GUI 截图、序列化输出 |
| 测试覆盖率 | 代码被测试执行的比例 | 高不一定好，低通常危险 |
| Flaky Test | 时好时坏的测试 | 多线程/随机/时间依赖会导致；Topolib 用确定性设计避免 |
| 确定性（Determinism） | 相同输入产生相同输出 | 排序遍历、无 RNG、固定 seed |
| 基准测试（Benchmark） | 测性能，不是测对错 | `BENCHMARKS.md`、1k 节点结算 |
| p95 | 95% 的请求快于这个值 | 比平均值更能反映尾部延迟 |
| 性能回归 | 新版本变慢 | 拆分/缓存前后要对比 |
| Profiling | 采样/分析热点 | 找 `settle`/`scan` 的 CPU 热点 |
| 火焰图（Flame Graph） | 可视化调用栈耗时 | 性能排查常用 |
| 无头（Headless） | 不启动图形界面 | MC 服务端 selftest |
| Selftest | 项目内置的自检流程 | `[SELFTEST1211] failures=0` |
| Matrix Build | CI 用矩阵跑多组合 | Topolib 目前是多个独立 job，也可用 matrix |

---

## 3. Java / JVM / Gradle / Maven

| 术语 | 是什么 | 为什么值得懂 / Topolib 例子 |
|---|---|---|
| JDK / JRE / JVM | 开发工具包 / 运行环境 / 虚拟机 | 核心用 Java 8 字节码，适配器用 17/21 |
| 字节码（Bytecode） | JVM 执行的 `.class` 指令 | Java 8 字节码可在更高 JDK 运行，是多版本基础 |
| 泛型擦除 | 泛型只在编译期，运行期擦除 | `List<NodePos>` 运行时就是 `List` |
| 装箱/拆箱 | 基本类型 ↔ 包装类型 | 大量循环里避免不必要的 `Integer` |
| Checked Exception | 编译期强制处理的异常 | Topolib 多用 unchecked（`IllegalStateException`） |
| Unchecked Exception | 编译期不强制处理 | 编程错误、非法状态 |
| 异常链 | 保留原始异常 cause | 不要 `catch` 后丢 cause |
| 注解（Annotation） | 给编译器/框架的元数据 | `@Nullable`、`@Override`、Forge 注解 |
| 反射（Reflection） | 运行时查/调类 | 框架/加载器常用，业务少用 |
| 类加载器（ClassLoader） | 负责加载类 | mod 环境常见 `NoClassDefFoundError` |
| 内存泄漏 | 对象不再用但被引用，无法回收 | 静态 Map 键为 Server，停止时要清理 |
| 竞态条件（Race Condition） | 结果依赖线程时序 | Topolib 明确只在服务端主线程用 |
| 死锁（Deadlock） | 线程互相等待 | 单线程模型基本不会遇到 |
| 线程安全 | 多线程下行为正确 | `Topology` 非线程安全，文档写明 |
| 主线程（Server Thread） | MC 服务端 tick 线程 | 结算/扫描必须在这里 |
| Gradle Task | 构建动作，如 `build`、`test` | `:topolib-core:test`、`verifyCorePurity` |
| sourceSet | 一组源码/资源/输出 | 见 0.9 |
| Wrapper | 固定 Gradle 版本 | 每个旧适配器可能各带一份 |
| Toolchain | Gradle 指定 JDK 版本 | 根构建 core 用 `release = 8` |
| `api` 依赖 | 暴露给消费者编译 | `api project(':topolib-mc-1.20.1')` |
| `implementation` 依赖 | 仅模块内部 | 内部工具库 |
| `compileOnly` | 只编译期可见 | 消费者依赖 Topolib；GeckoLib |
| `runtimeOnly` | 只运行期可见 | 驱动/实现 |
| 传递依赖 | 依赖的依赖 | 容易造成版本冲突 |
| 依赖冲突 | 同一库多个版本 | 用 `resolutionStrategy`/BOM 解决 |
| BOM | 统一管理依赖版本 | 多模块项目常用 |
| Maven 坐标（GAV） | `groupId:artifactId:version` | `com.bandybus.topolib:topolib-forge-1.20.1:0.2.0-beta.0`；完整拆解见 [ECOSYSTEM_PRIMER-draft-2026-11-30.md §3.2](ECOSYSTEM_PRIMER-draft-2026-11-30.md#32-maven-坐标gav整个生态的依赖地址) |
| POM | Maven 项目描述文件 | 发布时生成 |
| SNAPSHOT | 可变开发版本 | 不要用于正式发布 |
| mavenLocal | 本机 Maven 仓库 | `publishToMavenLocal` 调试 |
| JitPack | 从 Git 仓库按 tag 构建 | README 的 `com.github...` 依赖 |
| publish | 发布产物到仓库 | `publishToMavenLocal`/JitPack |
| shaded jar | 把依赖打进一个 jar | 注意包冲突 |
| jarJar | Forge 的嵌套 jar 机制 | Topolib 因项目依赖问题改为手动并入 class |
| Relocation | 重命名包避免冲突 | shaded 常用 |
| 可复现构建 | 相同输入产生相同产物 | 1.12.2 CI 的目标 |
| 增量构建 | 只重建变化部分 | Gradle 默认 |
| Clean Build | 从零构建 | CI 常用 |
| 离线构建 | 不访问网络，用缓存 | `--offline` |
| 构建缓存 | 复用任务输出 | 加速 CI/本地 |

---

## 4. Git / GitHub / 协作

| 术语 | 是什么 | 为什么值得懂 / Topolib 例子 |
|---|---|---|
| 仓库（Repository） | 代码 + 历史 | 本地 + `origin` |
| remote / origin | 远程仓库地址/默认名 | `origin` 指向 GitHub |
| commit | 一次提交快照 | 129 个提交，消息用 `feat/fix/docs` |
| branch | 可移动的提交指针 | 只有 `main` |
| tag | 固定指向某个提交的发布标记 | `v0.2.0-beta.0` |
| HEAD | 当前所在提交 | `HEAD -> main` |
| detached HEAD | HEAD 不指向分支 | 切 tag 查看时会出现 |
| fetch / pull / push | 拉取 / 拉取并合并 / 推送 | 推送前先看 `git status` |
| merge | 合并分支，保留合并提交 | 多人协作常见 |
| rebase | 把提交“搬”到新基线上 | 线性历史；不要对已推送的 main 用 |
| cherry-pick | 复制某个提交到当前分支 | 挑修复到旧版本 |
| 冲突（Conflict） | 同一处被不同修改 | 手动解决后 `add` + `continue` |
| stash | 临时保存未提交改动 | 切分支前常用 |
| reset | 移动分支指针/丢弃提交 | 本地操作，谨慎 |
| revert | 生成一个反向提交 | 公开历史的安全撤销 |
| force push | 强推，重写远程历史 | 不要对 main 用 |
| PR / MR | Pull Request / Merge Request | 合并前 review + CI |
| Code Review | 合并前人工审查 | 看回归面、契约、测试 |
| Branch Protection | 分支保护规则 | 见 0.10 |
| Required Checks | 合并前必须通过的 CI | 别让 CI 变装饰 |
| Issue | 任务/ bug 记录 | 可选模板 |
| Release | GitHub 发布页 | 附 jar、release notes |
| Release Notes | 面向用户的变更说明 | alpha.2–beta.0 目前缺 |
| Changelog | 结构化变更记录 | `CHANGELOG.md` |
| GitHub Actions | GitHub 的 CI/CD | `.github/workflows` |
| Workflow / Job / Step | 工作流 / 任务 / 步骤 | `ci.yml` 9 个 job |
| Runner | 执行 CI 的机器 | `ubuntu-latest` |
| Matrix | 一组组合批量跑 | 多 JDK/多 MC 版本 |
| Artifact | 构建产物 | jar、日志、截图 |
| Cache | CI 缓存 | Gradle 依赖/构建缓存 |
| Secrets | 加密的敏感配置 | token、密码；不要写进仓库 |
| Badge | README 上的状态徽章 | CI/版本 |
| `.gitignore` | 指定不追踪的文件 | 已忽略 build/run/logs |
| LFS | 大文件存储 | 截图变多可考虑 |
| Monorepo | 一个仓库多个模块 | Topolib 就是 monorepo |
| Submodule | 仓库嵌套仓库 | 未使用 |
| Conventional Commits | 约定式提交消息 | `feat:`、`fix:`、`docs:` |

---

## 5. 拓扑 / 图 / 网络

| 术语 | 是什么 | 为什么值得懂 / Topolib 例子 |
|---|---|---|
| 节点（Node） | 图里的点 | 信标、锚点、容器 |
| 边（Edge） | 节点之间的连接 | `Link` |
| 有向/无向 | 边是否有方向 | 连接有方向计划 |
| 度（Degree） | 节点连了多少边 | 入度/出度 |
| 连通分量 | 互相连通的节点集合 | 网络身份的基础 |
| 并查集（Union-Find） | 高效维护连通分量的数据结构 | `activeComponents` |
| BFS / DFS | 广度/深度优先遍历 | 图查询/连通性 |
| 拓扑排序 | 有向无环图的线性顺序 | 依赖/配方图 |
| 环检测 | 判断图里有没有环 | 防止递归传输 |
| 最短路径 / Dijkstra | 边权最小路径 | 未来路由 |
| 最大流/最小割 | 网络容量分析 | 瓶颈诊断 |
| 邻接表/矩阵 | 图的存储方式 | `SimpleGraph` |
| 空间索引 | 按空间快速查附近节点 | `SpatialHashIndex` |
| 哈希网格 | 把空间分桶的索引 | 自动扫描 |
| 路由（Routing） | 按路径转发资源 | 规划中 |
| 频道（Channel） | 逻辑分组/子网 | 无线网络 |
| 背压（Backpressure） | 下游满了就减速 | 防止无限堆积 |
| 限流（Rate Limit） | 每 tick/每秒上限 | `EdgeAttrs.rateLimit` |
| 最大最小公平 | 让最小的一份尽量大 | 公平分配 |
| 水位填充（Water-Filling） | 一种最大最小公平分配算法 | `WaterFillingAllocator` |
| 结算（Settlement） | 每 tick 计算谁给谁多少 | `Topology.settle()` |
| 守恒 | 总量不凭空增加/消失 | I1；`StrictConservationTest` |
| 脏标记（Dirty Flag） | 标记“需要重算”，避免每 tick 全算 | `settle` 目前缺 |
| 增量计算 | 只算变化部分 | 文档目标；实现仍全量 |
| 批处理（Batch） | 合并多次操作，一次重算 | `Topology.batch` |
| 时间复杂度 O(N) | 成本随 N 线性增长 | 每 tick 全表扫描要警惕 |
| O(N²) | 成本随 N 平方增长 | 大网络会卡 |
| 缓存失效 | 数据变了要清缓存 | 排序缓存/网络缓存 |
| 休眠/唤醒 | 没事就不算，有变化再算 | 设计目标；当前 `settle` 每 tick 都跑 |

---

## 6. 版本 / 发布 / 兼容性

| 术语 | 是什么 | 为什么值得懂 / Topolib 例子 |
|---|---|---|
| SemVer | `MAJOR.MINOR.PATCH` | 见 0.6 |
| 0.x | 公开 API 未稳定 | `0.2.0-beta.0` |
| 预发布 | alpha/beta/rc | beta 表示“功能可用，仍可能改” |
| 破坏性变更 | 会让旧消费者编译/运行失败 | 删方法、改签名、改语义 |
| 向后兼容 | 新版本能接旧消费者 | 库发布的基本要求 |
| 向前兼容 | 旧版本能接新消费者 | 较难，通常不承诺 |
| 源码兼容 | 旧源码能重新编译 | 改泛型/签名会破坏 |
| 二进制兼容 | 旧 class 不用重编就能链接 | 移动/删除方法会破坏 |
| API 冻结 | 公开签名/语义不再破坏 | 见 0.7 |
| 稳定/实验/内部 API | 三级稳定性 | `API.md` |
| 弃用（Deprecation） | 标记“以后会删” | 至少保留一个 minor |
| Changelog | 结构化变更 | 升级前读 |
| Release Notes | 面向用户的说明 | GitHub Release |
| Snapshot vs Release | 可变开发版 vs 固定发布版 | 发布不要用 SNAPSHOT |
| 版本范围 | `[1.0,2.0)` 这类约束 | 消费者依赖声明 |
| 依赖约束 | 限制传递依赖版本 | 多版本项目常见 |
| 发布坐标 | GAV + 仓库 | JitPack/mavenLocal |
| JitPack tag | 按 Git tag 构建 | README 的依赖方式 |

---

## 7. 术语之间的关系

- **耦合 ↑ → 回归面 ↑**：依赖越多，改一处影响越广。
- **内聚 ↓ → 技术债 ↑**：一个类管太多事，迟早变成 God class。
- **技术债 ↑ → 回归面 ↑ → CI 时间 ↑**：测试和验证成本会越来越高。
- **API 冻结太早 → 兼容层 ↑ → 技术债 ↑**：为了不破坏承诺，只能加别扭的适配。
- **CI 覆盖充分 → 更早发现部分回归**：CI 只能验证配置到的任务和输入，不能替代人工定义支持范围或保证没有回归。
- **不变量/契约清晰 → 重构安全**：换实现只要不变量成立，行为就没坏。
- **SemVer + 弃用策略 → 消费者敢升级**：知道什么时候会破坏、怎么迁移。

---

## 8. 怎么用这些术语做决策

### 8.1 评估一次改动

问四个问题：

1. 回归面多大？（涉及哪些模块/消费者/版本）
2. 有没有不变量/契约会被打破？
3. 需要补哪些测试？（单元/回归/守恒/集成）
4. 是 bugfix、加法，还是破坏性变更？对应什么版本号？

### 8.2 评估一次重构

1. 目标是降耦合还是提内聚？
2. 公开签名会不会变？API 冻结允许吗？
3. 能不能用门面模式保持兼容？
4. 能不能一刀一刀拆，每刀测试全绿？
5. 回归面是否可控？需要哪些基准/回归测试？

### 8.3 评估多版本支持

1. 每个版本有没有 CI 编译？
2. 共享源码是靠 sourceSet 拼接，还是独立模块？
3. wrapper/Gradle/JDK 是否匹配？
4. 文档矩阵是否和 CI 一致？
5. 计划支持的新版本是否已有明确承诺、适配器和相应构建验证？

### 8.4 评估发布

1. 版本号是否符合 SemVer？
2. 有没有破坏稳定 API？
3. 有没有 `@Deprecated` 过渡？
4. changelog/release notes 写了吗？
5. 消费者升级需要改什么？

---

## 9. 一句话索引

- **回归面**：这次改动可能影响多大范围。
- **CI/CD**：自动构建/测试/交付；它只能验证配置覆盖到的内容。
- **技术债**：先借可以，但要记录利息、安排还款。
- **耦合/内聚**：模块之间少依赖，模块内部只做一件事。
- **不变量/契约**：永远为真的性质 + 对外承诺的行为。
- **SemVer**：版本号表达兼容承诺；具体弃用和迁移期还要看项目政策。
- **API 冻结**：冻稳定 API，不冻实验/内部；现在别做“最终冻结”。
- **依赖范围**：谁能看见谁；错了就编译过、运行炸。
- **sourceSet/wrapper**：sourceSet 决定哪些源码参与构建，不是 Java 条件编译；旧 Gradle 可各带 wrapper。
- **分支保护**：CI 红了不能合并，CI 才有意义。
- **并查集/连通分量**：谁和谁连在一起。
- **水位填充**：把资源公平地分给多个下游。
- **守恒/幂等/原子性**：不凭空多、不重复算、不半途而废。
- **脏标记/增量/批处理**：没事别全算，变了再算，能合就合。
- **O(N) / O(N²)**：数据量翻倍，成本翻倍还是翻四倍。

---

## 10. 延伸阅读

- [ECOSYSTEM_PRIMER-draft-2026-11-30.md](ECOSYSTEM_PRIMER-draft-2026-11-30.md)：Java / Gradle / Maven / GitHub 生态入门，从源码到 jar 的完整流程。
- [CODE_REVIEW_2026-11-30.md](./CODE_REVIEW_2026-11-30.md)：Topolib 当前结构、P0/P1 问题与拆分建议。
- [API.md](../guides/API.md)：公共 API 清单与稳定性分级。
- [ADAPTERS.md](../guides/ADAPTERS.md)：多版本/多加载器适配矩阵。
