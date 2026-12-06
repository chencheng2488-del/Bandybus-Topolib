# Forge 1.12.2 适配器骨架

> 状态：**骨架，未编译**。  
> 目标不是立刻能进游戏，而是先把 1.12.2 的边界、构建方式和文件布局固定下来。

## 为什么独立工程

1.12.2 需要 ForgeGradle 2.3 + Java 8；根仓库使用 ModDevGradle 2.0 + Java 17。
两套构建插件/工具链不能塞进同一个根工程。

因此这里是一个**独立 Gradle 工程**，暂不加入根 `settings.gradle`。

## 构建前提

- JDK 8（不是 17）；
- 能访问 `maven.minecraftforge.net`；
- 首次构建会下载 1.12.2 + Forge 14.23.5.2860。

## 计划

```text
src/main/java/com/bandybus/topolib/adapter/forge/v1_12_2/
├── Forge1122Mod.java
├── Forge1122WorldAccess.java
├── Forge1122SavedData.java
├── Forge1122NbtDataView.java
└── Forge1122StorageResolver.java
```

第一批只做：

- 方块实体 → `NodePos`；
- 容器 → `ResourceStorage`；
- `WorldSavedData` → `DataStore`；
- 服务端 tick → `settle()` / `scan()`；
- 最小命令。

**不做 GUI/网络包**，第二批再补。

## 与核心的边界

- 只依赖 `topolib-graph/api/core` 的源码或未来独立 core artifact；
- 不 import 1.20.1 的任何类；
- 不复制引擎逻辑。

## 当前状态

![1.12.2 过滤界面](../docs/gui-filter-1.12.2.png)

- [x] 目录与 README
- [x] ForgeGradle 3 / Gradle 4.9 / JDK 8 构建通过
- [x] 可被 1.12.2 发现的 `@Mod` 入口 + `mcmod.info`
- [x] NBT `DataView`（`Forge1122NbtDataView`）
- [x] `WorldSavedData` → `DataStore`
- [x] `WorldAccess`（跨维度）
- [x] 服务端 tick / settle / scan / 定时保存
- [x] `/topolib status`、`/topolib test`
- [x] 无头服务端自测 `failures=0`
- [x] 消费者门面 `Forge1122Api` / `Forge1122NodeRegistration`
- [x] 方块/方块实体发现 `Forge1122Discovery`
- [x] 链接器物品 `bandybus_topolib:linker`
- [x] `IItemHandler` → `ResourceStorage` 视图
- [x] 注册→连接→结算整链路自测（假容器 + 真 WorldAccess）
- [x] GUI / 网络包（状态 + 过滤规则；服务端已自测）
- [x] 客户端自动打开界面并截图验证
- [ ] 真实消费者方块（库本身不应添加玩法内容）

## 包分类

```text
api/       Forge1122Api、NodeRegistration、NodeBindings、Discovery
data/      NbtDataView、SavedData
world/     WorldAccess、StorageResolver
item/      LinkerItem、ItemStorageView、Items
command/   /topolib
selftest/  无头服务端自测
```

首次构建命令：

```powershell
$env:JAVA_HOME = "D:\Java\jdk8u504-b01"
.\gradlew.bat --no-daemon build
```

无头自测：

```powershell
$env:GRADLE_OPTS = "-Dnet.minecraftforge.gradle.test_certs=false"
.\gradlew.bat --no-daemon runServer
# 日志里应出现 [SELFTEST1122] failures=0 / DONE
```

> Gradle 4.9 在服务端自己关闭时可能报 `Could not receive a message from the daemon`；
> 这是运行壳的退出问题。自测结果以日志里的 `failures=0` 为准。
