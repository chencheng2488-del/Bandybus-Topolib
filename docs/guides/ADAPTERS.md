# Topolib 多版本适配器架构

> 目标：一套版本无关的核心，按 **Minecraft 版本 × 加载器** 产出多个适配器 Jar。
> rc.2 已完成 GUI/Stack 方向 16/16 与持久化 22/22；Forge 1.21.1 完整线、Forge 1.6.4 GUI/网络/链接器已完成。详细证据见 `../status/VERSION_MATRIX.md`、`../evidence/RC2_EVIDENCE.md`、`../evidence/RC2_PERSISTENCE.md`。
> 公共 API 已冻结在 `v0.2.0-beta.0`；新增版本只能做适配器，不改稳定 API。

---

## 1. 不支持什么

- **不做一个 Jar 通吃 1.6.4～26.3**：各版本的 `net.minecraft.*` 类、事件、注册、GUI 完全不同；
- 不把版本判断塞进核心：核心三层仍禁止 import Minecraft；
- 不共享版本相关的 NBT/世界/GUI 实现。

## 2. 分层

```text
topolib-graph         纯图
topolib-api           稳定公共契约（无 MC）
topolib-core          引擎（无 MC）
        ↑ 实现 WorldAccess / DataStore / ResourceStorage
topolib-mc-<版本>     版本相关的 NBT / 世界 / 容器转换
topolib-forge-<版本>  加载器胶水：@Mod、事件、注册、命令、GUI/网络
```

每个发布物：

```text
BandyBus_Topolib_1.12.2-Forge-<version>.jar
BandyBus_Topolib_1.16.5-Forge-<version>.jar
BandyBus_Topolib_1.18.2-Forge-<version>.jar
BandyBus_Topolib_1.19.2-Forge-<version>.jar
BandyBus_Topolib_1.20.1-Forge-<version>.jar
BandyBus_Topolib_1.20.1-Fabric-<version>.jar
BandyBus_Topolib_1.21.1-Fabric-<version>.jar
BandyBus_Topolib_1.21.1-NeoForge-<version>.jar
```

Jar 内直接包含 `graph/api/core` 的 class，玩家只装一个文件。

## 3. 核心已经提供的 SPI

以下接口在 `topolib-core` / `topolib-api`，**无 MC 依赖**，适配器负责实现：

| SPI | 位置 | 适配器职责 |
|---|---|---|
| `WorldAccess` | core | `storageAt(NodePos)`、`isLoaded(NodePos)` |
| `DataStore` | core | 把 `DataView` 树读写到版本存档 |
| `DataView` | api | 版本 NBT 的树适配（`CompoundTag` / `NBTTagCompound`） |
| `ResourceStorage` | api | 容器读写、容量、创造标记 |
| `StorageResolver` | 当前在 mc | 从方块实体/坐标解析容器（版本相关，应随适配器走） |
| `NodePos` / `NetworkId` / `TypeId` | api | 版本无关的坐标/标识 |
| `EventBus` | api | 核心事件；加载器只负责在主线程调用 |

**边界规则：**

- 核心不 import `net.minecraft.*`、Forge/NeoForge；
- `topolib-mc-<版本>` 可以 import MC，但**不 import 加载器**；
- `topolib-forge-<版本>` 可以 import MC + Forge；
- 版本相关代码不得进入 `topolib-core`。

## 4. 当前 1.20.1 映射

| 核心/加载器 | 1.20.1 实现 |
|---|---|
| `DataView` | `topolib-mc-1.20.1/.../NbtDataView` + `CompoundTag` |
| `DataStore` | `topolib-mc-1.20.1/.../TopolibSavedData` + `SavedData` |
| `WorldAccess` | `topolib-mc-1.20.1/.../ServerWorldAccess` + `ServerLevel` |
| `StorageResolver` | `topolib-mc-1.20.1/.../StorageResolver` |
| 加载器 | `topolib-forge-1.20.1`：`@Mod`、`TopolibServer`、`TopolibForgeEvents` |
| GUI/网络 | `topolib-forge-1.20.1/client` + `net` |
| 物品/容器 | `topolib-forge-1.20.1/item` |

> 现状：`topolib-mc-1.20.1` / `topolib-forge-1.20.1` 这两个名字目前实际就是 1.20.1 适配器。
> 等 1.12.2 骨架验证后，再决定是否重命名为 `topolib-* -1.20.1`；重命名不影响公共 API。

## 5. 1.12.2 适配器目标

| 项 | 1.12.2 |
|---|---|
| Minecraft | `1.12.2` |
| Forge | `14.23.5.2860`（最终推荐版） |
| Java | 8 |
| 构建 | ForgeGradle 2.3（独立工程，避免污染根构建） |
| 映射 | `stable_39`（或团队固定映射） |
| NBT | `NBTTagCompound` |
| 存档 | `WorldSavedData` |
| 世界 | `WorldServer` |
| 注册 | `RegistryEvent` |
| 事件 | `MinecraftForge.EVENT_BUS` / `TickEvent.ServerTickEvent` |
| GUI | `GuiScreen` / `Container`（第一版可先不做） |
| 网络 | `SimpleNetworkWrapper`（第一版可先不做） |

### 1.12.2 第一批验收范围

先不做完整 GUI，只验证引擎链路：

1. 方块/方块实体能被解析为 `NodePos`；
2. `ResourceStorage` 能从一个 1.12.2 容器读写；
3. `DataStore` 能在 `WorldSavedData` 中保存/读取拓扑；
4. 服务端 tick 调用 `settle()` / `scan()`；
5. 事件在主线程派发；
6. 一个最小命令能创建/连接/查询节点；
7. 无 GUI、无网络包也能跑通。

GUI/网络作为第二批，避免第一版被 1.12.2 的 GUI API 拖死。

## 6. 模块命名

```text
topolib-adapter-forge-1.12.2/
  build.gradle              # 独立 ForgeGradle 2.3 工程；暂不加入根 settings
  src/main/java/.../v1_12_2/
    Forge1122Mod.java
    Forge1122WorldAccess.java
    Forge1122SavedData.java
    Forge1122NbtDataView.java
    Forge1122StorageResolver.java
  README.md
```

不直接把 1.12.2 加进根 `settings.gradle`：ForgeGradle 2.3 与根项目的 ModDevGradle 2.0 插件/Java 17 工具链冲突，先保持独立构建。

## 7. 版本矩阵

| 目标 | 加载器 | 优先级 | 状态 |
|---|---|---|---|
| 1.20.1 | Forge 47.x | P0 | ✅ Forge 当前 |
| 1.20.1 | Fabric 0.20.1 + Fabric API 0.92.12 | P0 | 服务端/存档/发现/命令/自测/链接器/payload/GUI 已接入；真实客户端 /topolib test + SetFilter 回包已验证 |
| 1.21.1 | Fabric 0.20.1 + Fabric API 0.116.18 | P1 | 服务端/存档/发现/命令/自测/链接器/payload/GUI 已接入；真实客户端 /topolib test + SetFilter 回包已验证 |
| 1.16.5 | Forge 36.2.42 | P1 | 服务端/存档/发现/命令/自测/链接器/payload/GUI 已完成；真实客户端经独立服务器回包验证 |
| 1.12.2 | Forge 14.23.5.2860 | P0 | 服务端/API/链接器/GUI/命令/Botania 真实容器消费者已验证；未替换 Botania 原传输网络 |
| 1.21.1 | Forge 52.1.21 | P1 | ✅ 服务端/存档/发现/命令/GUI/网络/Stack/过滤/链接器；独立服务端 + 本地真实客户端，`linker ... -> OK` |
| 1.21.1 | NeoForge 21.1.268 | P1 | 服务端/存档/容器/发现/命令/自测/payload/GUI/链接器已接入；真实 /topolib test + SetFilter 回包已验证，链接器逻辑 linked=true；真实鼠标/消费者待验收 |
| 1.18.2 | Forge 40.3.12 | P1 | ✅ 服务端/存档/命令/自测 + 真实客户端 GUI/网络；链接器鼠标未验收 |
| 1.18.2 | Fabric 0.14.21 + Fabric API 0.77.0 | P2 | ✅ 服务端/存档/发现/命令/自测 + 真实客户端 GUI/SetFilter 回包；链接器服务端 useOn 链路已验证；真实鼠标/消费者未验收 |
| 1.19.2 | Forge 43.5.2 | P1 | ✅ 服务端/存档/命令/自测 + 真实客户端 GUI/网络；链接器鼠标未验收 |
| 1.19.2 | Fabric 0.14.24 + Fabric API 0.76.1 | P2 | ✅ 服务端/存档/发现/命令/自测 + 真实客户端 GUI/SetFilter 回包；链接器服务端 useOn 链路已验证；真实鼠标/消费者未验收 |
| 1.7.10 | Forge | P3 | ✅ 服务端/存档/发现/链接器/GUI/网络（真实客户端过滤回包）；链接器真实鼠标未单独验收 |
| 1.6.4 | Forge | P3 | ✅ 手工 Gradle 2.14 + SpecialSource reobf；服务端/命令/存档/发现/GUI/网络/链接器/过滤器界面已通过真实客户端 |
| 26.x | NeoForge/新加载器 | P3 | ✅ 26.1.2 / 26.2 / 26.3 已完成真实客户端 GUI/网络（含 rc.2 Stack 方向） |

## 8. 验证要求

每个版本至少：

- `compileJava` 通过；
- 一个最小服务端自测（注册→连接→结算→存档）；
- 一个真实方块的容器读写；
- 启动日志无 `NoClassDefFoundError` / mixin 冲突；
- 在 README 标出“已验证”而不是“应该可用”。

## 9. 冻结约束

- 不改 `topolib-api` / `topolib-core` 的既有公共签名；
- 适配器需要新的核心钩子时，只做加法（新接口/新重载）；
- 版本相关逻辑一律留在适配器；
- 新增适配器不改变 `v0.2.0-beta.0` 的 JitPack 坐标含义。
