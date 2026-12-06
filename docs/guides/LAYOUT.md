# 仓库结构

Topolib 是“多 MC 版本 × 多加载器”的库，目录按构建方式分两类，不是随意平铺。

## 根 Gradle 多模块

由根 `settings.gradle` 管理，统一 `./gradlew build`：

```text
topolib-graph              零依赖图内核
topolib-api                公共 API / 值类型
topolib-core               注册表、结算、扫描、持久化 SPI
topolib-mc-<mc>            某个 MC 世代的 MC 适配（仅 1.20.1/1.20.4/1.20.6/1.21.1/1.21.8/1.21.11/26.1.2）
topolib-forge-1.20.1       Forge 1.20.1 适配器（根模块）
topolib-forge-1.21.1       Forge 1.21.1 适配器（根模块）
topolib-fabric-<mc>        Fabric 适配器（1.16.5 ~ 1.21.1）
topolib-neoforge-<mc>      NeoForge 适配器（1.20.1 ~ 26.3）
topolib-test-1.20.1        测试载体
```

## 独立构建的旧加载器适配器

`topolib-adapter-forge-<mc>` 各自带 Gradle wrapper，必须单独构建：

```text
1.6.4   Gradle 2.14 + Java 8 + 手工 classpath + SpecialSource reobf
1.7.10  RetroFuturaGradle（Gradle 9.x + Java 25 驱动）
1.12.2  ForgeGradle 2.x + Java 8
1.16.5  ForgeGradle 5 + Java 8
1.18.2  ForgeGradle 5 + Java 17
1.19.2  ForgeGradle 5 + Java 17
```

原因：这些世代的 ForgeGradle/工具链与根项目（ModDevGradle/Loom、
Java 21）冲突，强行合并会让根构建和 CI 都不可用。

## 为什么根目录看起来“模块很多”

- 每个 MC 版本/加载器组合是独立 jar，必须有独立模块；
- 旧世代工具链不能进根构建，所以多出 6 个 `topolib-adapter-forge-*`；
- `topolib-mc-*` 是跨加载器复用的 MC 层，不是重复适配器。

## 已知的命名不一致

- 旧世代用 `topolib-adapter-forge-<mc>`，新世代用 `topolib-forge-<mc>`。
  这是历史原因（一个是独立构建，一个是根模块）；短期保留，长期可统一为
  `topolib-forge-<mc>` / `topolib-adapter-forge-<mc>` 二者之一。
- 独立适配器各自带 `gradlew`，根目录也有 wrapper；它们服务不同构建入口，
  不是重复文件。
- 发布元数据（`rc1_jars.json`、历史 Release Notes）在
  `docs/releases/history/`，不在根目录。
