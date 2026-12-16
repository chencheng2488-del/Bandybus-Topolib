# Changelog

## 1.0.4 - 2026-12-16

### Fixed

- All adapter jars now include `pack.mcmeta`, removing the Forge resource-pack warning
  `Failed to load a valid resourcePackInfo` on startup.
- 1.18.2 Forge Topolib jar rebuilt with pack format 8.
- JitPack tag updated to `v1.0.4-fix`.

## 1.0.2-fix — 2026-12-11

### Fixed

- 所有适配器 jar 的 `MANIFEST.MF` 补写 `Implementation-Version`。
  此前 `mods.toml` 的 `${file.jarVersion}` 在 Forge 中解析为 `0.0NONE`，
  导致依赖版本范围和模组列表版本显示错误。
- JitPack 发布切换到 `v1.0.2-fix` 资产；模组版本仍为 1.0.2，不升版本号。

## 1.0.0 — 2026-12-06

### Added

- **Forge 1.6.4 完整化**：GUI Stack 方向按钮、`/topolib stackmode`、状态快照方向；
  过滤/方向/连接随 core `DataStore` 持久化；补链接器 16×16 贴图与
  en_US/zh_CN 语言。
- **JitPack 全量发布**：`v1.0.2`，26 个模块（graph/api/core + 23 个适配器），
  坐标见 `docs/guides/JITPACK.md`。
- **Ars Nouveau 附属回归**：1.20.1 Forge 消费者用 1.0.0 编译通过；生产 Forge 服务器加载成功，事件审计 `settlements=837`、`topolib stats nodes=32`。
- **1.0.0 正式版**：23 个适配器全矩阵发布（Forge 1.6.4 ~ 1.21.1、Fabric、
  NeoForge）。

### Fixed

- 1.6.4 世界存档从“仅节点坐标”改为完整拓扑数据（节点/连接/过滤/方向），
  停服重启后状态保留。

## 1.0.0-rc.2 — 2026-12-06

### Added

- **GUI/Stack 方向 16/16**：NeoForge 1.20.1/1.20.4/1.20.6/1.21.4/1.21.8/1.21.11/
  26.1.2/26.2/26.3，Forge 1.12.2/1.16.5/1.18.2/1.19.2，Fabric 1.16.5/1.18.2/1.19.2。
  每个版本真实客户端点击 `Stack: src` -> `/topolib stackmode` -> 服务端回包 ->
  截图；证据 `./docs/evidence/RC2_EVIDENCE.md`。
- **持久化 22/22**：全部适配器真实停服重启，启动日志
  `Topolib loaded N nodes from save`；证据 `./docs/evidence/RC2_PERSISTENCE.md`。
- **Forge 1.21.1 完整线**：GUI/网络/Stack 方向/8 字段过滤/链接器；独立服务端 +
  本地客户端启动脚本。
- **Forge 1.6.4 客户端 GUI/网络/链接器**：真实客户端 OpenGui + Ping + 链接器
  两次右键建链；仅过滤器 UI 未接。
- rc.2 验收脚本放 `tools/rc2-persist/`。

### Fixed

- 测试节点类型改为模组初始化时注册，避免重启读档时被当成未知类型丢弃。
- 各服务端启动打印读档节点数，便于重启验收。
- 1.7.10 服务端 tick 处理器改为注册实例；自测结束前显式 `saveTo`。
- Forge 1.6.4：客户端官方 jar/隐藏 server jar；发布 jar 必须 reobf；
  截图改到客户端 tick 线程；链接器坐标经自定义包传递。
- Forge 1.21.1：补 `pack.mcmeta`、语言文件和 linker 物品模型。

## 0.2.0-beta.4 — 2026-12-05

### Added

- **多资源栈抽象**：`ResourceStack`（key/variant/amount）、`StackStorage`
  （contents/insert/extract/valid/label）、`StackDirection`（SOURCE/SINK/BOTH）。
  `ResourceKey` / `ResourceStorage` 保留为单资源兼容层，既有调用不需要改。
- **物品适配器**：Forge 1.12.2 / 1.16.5 / 1.18.2 / 1.19.2 / 1.20.1 / 1.21.1，
  Fabric 1.16.5 / 1.18.2 / 1.19.2 / 1.20.1 / 1.21.1，NeoForge 1.20.1 ~ 26.3。
- **流体适配器**：Forge 1.12.2 ~ 1.20.1，Fabric 1.18.2 ~ 1.21.1，
  NeoForge 1.20.4 / 1.20.6 / 1.21.1 ~ 26.3（1.21.11 / 26.x 走新 transfer API）。
- **方块容器发现**：物品/流体双资源发现；Forge 1.12.2/1.16.5/1.18.2/1.19.2/1.20.1、
  Fabric 1.18.2 ~ 1.21.1、NeoForge 1.20.1 ~ 26.3 有真实 `fluid_discovery=true` 证据。
- **方向控制/GUI**：`/topolib stackmode source|sink|both`；Forge 1.20.1、
  Fabric 1.20.1/1.21.1、NeoForge 1.21.1 完成真实玩家点击 -> 命令 -> 回包截图验收。
- **过滤**：源节点与目标节点都执行 `denyResources`；真实断言
  `source_filter_moved=0` / `target_filter_moved=0`。

### Known limits

- Forge 1.21.1+ 标准流体：jar 中无 `IFluidHandler`/`FluidStack`/`FluidTank`，明确不支持。
- Fabric 1.16.5 标准流体：`fabric-api 0.42.0+1.16` 无 Transfer API，明确不支持。

## 0.2.0-beta.3 — 2026-12-02

### Fixed

- **P0 存档保护**：Forge 1.12.2/1.16.5/1.18.2/1.19.2/1.20.1、NeoForge 1.21.1、Fabric
  1.20.1/1.21.1 在读档失败后禁止自动保存和关闭保存，避免空/半载入拓扑覆盖原文件。
- **P0 NBT 损坏保护**：`TopolibSavedData` / `Forge1122SavedData` 在交给原版
  `computeIfAbsent` / `getOrLoadData` 之前先只读校验 NBT 根；损坏文件不再被原版回退成空实例后覆盖。
  已用 Fabric 1.20.1 实测：损坏档案启动后哈希不变，普通档案 selftest 仍为 0 失败。
- **P1 守恒**：`Topology.collect()` 以实际 `extract` 量入账，不再用模拟量；
  容器拒绝/退款不足的部分计入损耗，并校验 `extract` / `insert` 返回边界。
- **P2 设置丢字段**：`TopologySettings` 的 `withDefaultTransferRate`、`withNetworkCapacity`、
  `withMaxNodesPerNetwork`、`withMaxNodesPerPlayer`、`withAllowCreativeStorage`、
  `withEnabled`、`withDefaultEdgeAttrs` 均保留 `uniqueStrongSource`。
- **P1 扫描**：`scan()` 内自动连边走 batch，一次扫描只做一次结构性协调；
  自动边回收仍单独协调一次。

### Changed

- Topology 门面拆分：持久化 → TopologyPersistence（661 行）、结算 → TopologySettlement（961 行）、扫描 → TopologyScanner（184 行）；Topology 3079 → 1699 行，公开 API 52 条不变。
- settle() 排序/网络成员扫描优化：排序按版本缓存、一次遍历建成员表、无未归网节点时跳过全图并查集。


- `verifyCorePurity` 同时检查正文中的全限定 Minecraft/加载器引用，并覆盖 `topolib-mc-1.21.1`。
- README 兼容矩阵更新为当前真实适配状态，不再把规划写成已实现。

### Verification

- Forge 1.16.5 真实客户端：独立服务器连接、/topolib test、SetFilter、带 denyTypes 的 State 回包与 GUI 截图全部通过。

### Tests

- 新增 `LyingStorageConservationTest`：模拟抽取 10、实际只给 5 的容器不能再凭空多出 5。
- 新增 `TopologySettingsReviewTest`：`uniqueStrongSource` 经过其它 `withX` 不丢失。

## 0.2.0-beta.0 — 2026-11-29

公共 API 冻结版本。

### Added

- Forge 1.18.2 / 1.19.2 接入节点发现/链接器/GUI/网络，真实客户端回包已验证。
- Forge 1.7.10 服务端适配器（RetroFuturaGradle）：存档/命令/自测通过。
- Fabric 1.16.5 适配器：Yarn 映射、存档/命令/自测、发现/链接器、GUI/网络；真实客户端过滤回包与截图通过。
- NeoForge 1.20.1 适配器：复用 Forge 1.20.1 层；服务端/存档/重载自测 + 真实客户端 GUI/命令打开；过滤回包未验收。
- NeoForge 1.20.4 GUI/网络/链接器：真实客户端过滤回包通过。
- NeoForge 1.20.4 服务端骨架：NeoForge 20.4.253 加载/存档/重载/命令 stats 自测通过；发现/GUI/网络未迁移。
- NeoForge 1.20.6 GUI/网络/链接器：真实客户端过滤回包，快速进入时自动跳过无障碍引导。
- NeoForge 1.20.6 服务端骨架：NeoForge 20.6.144 加载/存档/重载/命令 stats 自测通过；发现/GUI/网络未迁移。
- NeoForge 1.21.4 服务端骨架：NeoForge 21.4.161 加载/存档/重载/命令 stats 自测通过；发现/GUI/网络未迁移。
- NeoForge 1.21.8 服务端骨架：Codec SavedData；加载/存档/重载/命令 stats 自测通过；发现/GUI/网络未迁移。
- NeoForge 1.21.11 服务端骨架：Identifier 命名、Codec SavedData、命令 stats；加载/存档/重载自测通过；发现/GUI/网络未迁移。
- NeoForge 26.1.2 服务端骨架：Identifier SavedDataType、命令 stats；加载/存档/重载自测通过；发现/GUI/网络未迁移。
- NeoForge 26.2/26.3 服务端骨架：加载/存档/重载/命令 stats 自测通过；发现/GUI/网络未迁移。
- Forge 1.6.4：RFG 不支持，旧 ForgeGradle 1.2 工具链待修。
- Fabric 1.19.2 适配器：服务端/存档/发现/命令/自测 + GUI/网络真实客户端回包；链接器真实消费者未验收。
- Fabric 1.18.2 适配器：服务端/存档/发现/命令/自测 + GUI/网络真实客户端回包；链接器真实消费者未验收。

- 拓扑事件 API：
  - `NodeRegisteredEvent` / `NodeUnregisteredEvent`
  - `LinkChangedEvent`
  - `NetworkChangedEvent`
  - `SettlementEvent`
  - `EventBus` + 可关闭订阅；监听器异常隔离
- 每节点过滤器：
  - `NodeFilterSpec`（类型 / 资源 / 维度 / Owner 白黑名单）
  - NBT 持久化与坏数据回退
  - 通用过滤页与客户端/服务端同步
  - `connect` 现在真正执行 `NodeFilter.accepts()` 的资源限制
- `Topology.batch(...)`：批量连接只协调一次网络
- Forge 侧 `TopolibApi.events(ServerLevel)`

### Changed

- 新节点登记不再做无意义的全量 `reconcile`
- 版本号改为 `0.2.0-beta.0`；公共 API 冻结

### Fixed

- 1.12.2 生产（reobf）jar 在真实世界保存时 `AbstractMethodError`：
  `DataStore.markDirty()` 与 `WorldSavedData.markDirty()` 重名，后者被 reobf 成 SRG；
  SPI 改为 `markChanged()`，适配器内部再调用 `super.markDirty()`。

### Performance

- 10k isolated 登记 12 ms（此前 204 s）
- 5k chain batch 构建 29 ms，结算 p95 36 ms
- 10k chain 结算 p95 68 ms；不承诺每 tick

### Verification

- 369 个单元测试通过
- `topolib-test-1.20.1` 无头服务器自测 `failures=0`
- GUI 自动截图：状态页 / 设置页 / 过滤页

### Compatibility

- Forge 1.20.1 / Java 17
- 稳定 API 冻结；`Topology.batch` 与底层 SPI 仍标为实验
- 10k 每 tick、多资源、多加载器不在本版本承诺内
