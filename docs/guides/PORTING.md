# Topolib 多版本 / 多加载器移植手册

> 状态基线：2026-12-02

> 已发布：Forge 1.12.2 / 1.16.5 / 1.18.2 / 1.19.2 / 1.20.1、Fabric 1.20.1 / 1.21.1、
> NeoForge 1.21.1（0.2.0-beta.3）。
> 本文回答：新增一个 `MC 版本 × 加载器` 时，建什么模块、改什么、怎么验收、怎么发布。
> 公共契约见 [API.md](./API.md)，当前进度见 [ADAPTERS.md](./ADAPTERS.md)，自测见 [SELFTEST.md](../status/SELFTEST.md)。

---

## 1. 不支持笛卡尔积

只支持真实存在且已实现的组合。不要为一个不存在的加载器建空目录，也不要把“规划”写成“支持”。

| MC | Forge | NeoForge | Fabric |
|---|---|---|---|
| 1.6.4 | ⬜ 未开始 | — | — |
| 1.7.10 | ⬜ 未开始 | — | — |
| 1.12.2 | ✅ 已实现 | — | — |
| 1.16.5 | ✅ 已实现 | — | ⬜ 未实现 |
| 1.18.2 | ✅ Forge 补齐 | — | ✅ 已实现 |
| 1.19.2 | ✅ Forge 补齐 | — | ✅ 已实现 |
| 1.20.1 | ✅ 已实现 | 可选 | ✅ 已实现 |
| 1.21.1 | ⬜ 未实现 | ✅ 已实现 | ✅ 已实现 |
| 26.x | — | ⬜ 未开始 | ⬜ 未开始 |

图例：

- ✅：代码、构建、自测已验证；
- 🟡：服务端/存档链路已实现，表现层/GUI/网络未迁移；
- ⬜：未开始/未实现，不应在 README 或发布说明里写成支持；
- —：该组合不存在或没有计划，不建目录；
- 可选：NeoForge 1.20.1 存在，但只有有消费者时才做；
- 26.x：先确认 NeoForge/Fabric 实际版本号，不提前建目录。

---

## 2. 三层模块

每个有效组合最多三层：

```text
topolib-mc-<MC版本>           MC 实现层：NBT / 世界 / 存档 / 容器
topolib-forge-<MC版本>        Forge 加载器层
topolib-neoforge-<MC版本>     NeoForge 加载器层
topolib-fabric-<MC版本>       Fabric 加载器层
```

其中 `topolib-mc-<版本>` **不是 SPI**，而是版本实现层。SPI 在 `topolib-core` / `topolib-api`：

- `WorldAccess`
- `DataStore`
- `DataView`
- `ResourceStorage`
- `NodeFilter`
- `StorageResolver` 位于 MC 层，因为它签名包含 `ServerLevel`。

**稳定契约不能 import Minecraft。**  
`topolib-core` 只依赖 `topolib-api` / `topolib-graph`，由 CI 的 `verifyCorePurity` 守住。

---

## 3. mappings 规则

这是多加载器复用的关键。

### 规则 1：同一 MC 版本，Forge / NeoForge / Fabric 尽量统一到 Mojmap

统一 mappings 后，可以共用：

```text
topolib-mc-1.20.1
```

Forge 和 Fabric 只各自提供加载器层。

### 规则 2：无法统一时，才拆 mc 实现

例如 1.16.5 的 Forge MCP 与 Fabric Yarn 不同。优先方案：

1. 先尝试把该版本统一到 Mojmap；
2. 做不到时，才建立两套实现，并在 `./ADAPTERS.md` 写明原因。

### 规则 3：不要把版本判断塞进 core

错误做法：

```java
if (version == 1.12.2) { ... }
```

正确做法：

```text
core 只调用 SPI
topolib-mc-<版本> 实现差异
```

---

## 4. 新增版本的步骤

### 第 1 步：建 mc 层

```text
topolib-mc-<版本>/
  build.gradle
  src/main/java/.../mc/convert/
  src/main/java/.../mc/storage/
  src/main/java/.../mc/world/
  src/test/java/...
```

必须实现或适配：

- `CompoundTag` / `NBTTagCompound` ↔ `DataView`
- `SavedData` / `WorldSavedData` → `DataStore`
- `ServerLevel` → `WorldAccess`
- 文本组件 ↔ `LocalizedText`
- 容器 → `ResourceStorage`
- 版本相关的 `StorageResolver`

### 第 2 步：建加载器层

```text
topolib-forge-<版本>/
topolib-neoforge-<版本>/
topolib-fabric-<版本>/
```

每个加载器层至少包含：

- `@Mod` / `ModInitializer` 入口
- 服务端生命周期
- 节点发现事件
- 命令注册
- 配置
- 网络
- GUI（如果消费者需要）
- 自测入口

### 第 3 步：改根构建

- `settings.gradle` 加入模块；
- 根 `gradle.properties` 加入版本；
- 模块 `build.gradle` 设定 JDK / Gradle / 加载器版本；
- 产物名：

```text
BandyBus_Topolib_<MC>-<Loader>-<Version>.jar
```

### 第 4 步：接入 CI

在 `.github/workflows/ci.yml` 增加一项：

```yaml
- id: forge-1.16.5
  java: 8
  task: ":topolib-forge-1.16.5:build"
```

要求：

- 每个版本独立缓存 key；
- 每个版本独立 JDK；
- 每个版本至少构建 + 该版本的 selftest；
- 1.12.2 的 hosted-runner 特例见第 7 节。

### 第 5 步：验收

必须全部通过：

1. 构建；
2. MC 层单元测试；
3. 无头服务端 selftest；
4. 至少一个真实消费者，或一个真实游戏内交互；
5. GUI 至少自动截图（如果该版本提供 GUI）；
6. 存档重启不丢节点；
7. 客户端/服务端没有 `NoClassDefFoundError` / `AbstractMethodError`。

---

## 5. 加载器差异清单

| 项目 | Forge 1.12.2 | Forge 1.16.5+ | NeoForge 1.21.1 | Fabric |
|---|---|---|---|---|
| 构建 | ForgeGradle 3 / Gradle 4.9 | ForgeGradle/ModDevGradle | ModDevGradle | Loom |
| Java | 8 | 8/17 | 21 | 8/17/21 |
| 入口 | `@Mod` + 无参/注入 | `@Mod` | `@Mod(IEventBus, ModContainer)` | `ModInitializer` |
| 事件 | `MinecraftForge.EVENT_BUS` | 同左 | `NeoForge.EVENT_BUS` | Fabric API events |
| 网络 | `SimpleNetworkWrapper` | `SimpleChannel` | `CustomPacketPayload` | `PayloadTypeRegistry` |
| 存档 | `WorldSavedData` | `SavedData` | `SavedData` + `Factory` | Fabric 无统一 SavedData，需要自建/用 Cardinal |
| 容器 | `IItemHandler` | `IItemHandler` | `Container` / `IItemHandler` 等价层 | `Inventory` / transfer API |
| GUI | `GuiScreen` | `Screen` | `Screen` | `Screen` |
| 命令 | `CommandBase` | Brigadier | Brigadier | `CommandRegistrationCallback` |

`WorldSavedData.markDirty()` 与 core `DataStore` 的命名冲突已在 0.2.0-beta.0 修复：SPI 使用 `markChanged()`，适配器内部再调用底层 `markDirty()`。

---

## 6. 版本特性风险

### 1.6.4 / 1.7.10

- Java 7/8；
- ForgeGradle 1.x/2.x；
- 方块/容器/事件/网络 API 与 1.12.2 不同；
- 不要从 1.12.2 复制后只改 import。

### 1.12.2

- 独立 Gradle 工程，不在根 `settings.gradle`；
- `WorldSavedData`；
- reobf 会重命名 MC 方法，core SPI 不能与 MC 方法同名；
- 已有 Botania 真实容器消费者。

### 1.16.5

- Java 8；
- Forge 事件/注册与 1.12.2 不同；
- `IItemHandler` 仍可用；
- 第一批优先做。

### 1.18.2 / 1.19.2

- Java 17；
- 与 1.20.1 较接近，可复用大量 mc/forge 代码；
- 网络/GUI API 仍有差异。

### 1.20.1

- 当前最成熟版本；
- Forge + Mojmap/Parchment；
- 有 Ars 消费者。

### 1.21.1

- NeoForge 21.1.268；
- Java 21；
- `CustomPacketPayload`；
- `SavedData.save(CompoundTag, HolderLookup.Provider)`；
- 已通过真实 `/topolib test` + `SetFilter` 回包验证。

### 26.x

- 版本号、加载器支持、映射和数据组件都要重新确认；
- 未确认前不建目录。

---

## 7. CI 特例

### 1.12.2

GitHub hosted runner 上 Forge 1.12.2 的 `runServer` 会撞到 Forge 自身 FML `NetworkRegistry` 初始化 NPE，发生在 mod `preInit` 之前。

处理：

- CI 只做构建；
- 真实 selftest 在本地 Windows 实例执行；
- 不把红任务伪装成绿任务。

### 其他版本

如果 hosted runner 出现同类环境问题：

1. 先确认是否发生在 mod 代码之前；
2. 把构建和运行拆开；
3. required CI 只保留可复现步骤；
4. 真实运行验收写到 `../status/SELFTEST.md`。

---

## 8. 发布

### 产物

```text
BandyBus_Topolib_<MC>-Forge-<Version>.jar
BandyBus_Topolib_<MC>-NeoForge-<Version>.jar
BandyBus_Topolib_<MC>-Fabric-<Version>.jar
```

### 分发

| 版本 | 方式 |
|---|---|
| 1.20.1 Forge | JitPack 根坐标 + GitHub Release 附件 |
| 1.12.2 / 1.16.5 / 1.18.2 / 1.19.2 Forge | GitHub Release 附件 |
| 1.20.1 / 1.21.1 Fabric | GitHub Release 附件 |
| 1.21.1 NeoForge | GitHub Release 附件 |

Release：`v0.2.0-beta.3`。Maven Central 暂不启用；Gradle 发布配置只作为未来准备。

---

## 9. 推荐批次

### 第一批（已完成）

```text
1.16.5 Forge  ✅ 服务端/存档/发现/命令/链接器/payload/GUI/自测/真实客户端
1.20.1 Fabric ✅ 服务端/存档/发现/命令/链接器/payload/GUI/自测/真实客户端
```

目的：验证 Java 8 Forge 新 API，以及 mc 层跨 Forge/Fabric 复用。

### 第二批（Forge 服务端完成，Fabric 未开始）

```text
1.18.2 Forge 🟡 服务端/存档/命令/自测
1.19.2 Forge 🟡 服务端/存档/命令/自测
1.18.2 Fabric ⬜
1.19.2 Fabric ⬜
```

### 第三批（部分完成）

```text
1.16.5 Fabric ⬜
1.18.2 Fabric ✅ 真实客户端回包已验证
1.19.2 Fabric ✅ 真实客户端回包已验证
1.21.1 Fabric ✅ 真实客户端回包已验证
```

### 第四批

```text
1.6.4 Forge
1.7.10 Forge
```

### 第五批

```text
26.x NeoForge / Fabric
```

---

## 10. 移植完成的定义

不是“编译通过”。

一个版本只有同时满足下面条件才算完成：

- [ ] 构建通过；
- [ ] MC 层测试通过；
- [ ] 服务端 selftest 通过；
- [ ] 存档重启不丢；
- [ ] 客户端无类加载错误；
- [ ] 至少一个真实交互/消费者；
- [ ] CI 有对应 job；
- [ ] 产物命名正确；
- [ ] 文档更新。

未满足“真实交互/消费者”的版本，只能标为**代码完成**，不能标为**适配器完成**。
