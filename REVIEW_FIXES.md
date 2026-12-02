# 代码审查修正状态

基线：`docs/archive/CODE_REVIEW_2026-11-30.md`（审查提交 `9318b29`；历史审计，不代表当前状态）

## 已修正

| 项 | 状态 | 证据 |
|---|---|---|
| P0 读档失败后仍保存 | 已修 | 7 个服务端入口加 `loadFailed`；Forge 1.12.2/1.16.5/1.18.2/1.19.2/1.20.1、NeoForge 1.21.1、Fabric 1.20.1/1.21.1 |
| P0 损坏 NBT 被原版回退后覆盖 | 已修 | `TopolibSavedData` / `Forge1122SavedData` 预校验；Fabric 1.20.1 损坏档实测哈希不变 |
| P1 collect 用模拟量入账 | 已修 | `Topology.collect()` 改用实际 `extract`；`LyingStorageConservationTest` |
| P2 `withX` 丢失 `uniqueStrongSource` | 已修 | `TopologySettingsReviewTest` |
| P1 scan 每条边全量 reconcile | 已缓解 | `scan()` 使用 batch；自动边回收单独协调；`ScanTest` 全过 |
| P3 静默坏过滤器 | 已修 | 读过滤器异常记录 WARNING + 节点位置 |
| P3 核心纯度只查 import | 已修 | 正文全限定名检查；覆盖 `topolib-mc-1.21.1` |
| P2 README 矩阵漂移 | 已修 | README 改为当前真实状态 |
| P2 `build.yml`/`ci.yml` 重复 | 已修 | `build.yml` 改为仅 `workflow_dispatch`，push/PR 唯一回归入口是 `ci.yml` |
| P1 `Topology` 职责过大 | 已修 | 持久化 → `TopologyPersistence`（661 行）；结算 → `TopologySettlement`（961 行）；扫描 → `TopologyScanner`（184 行）；Topology 3079 → 1699 行，公开 API 52 条不变 |
| P1 `settle()` 每 tick 全量排序/扫描 | 已修 | 排序结果按版本缓存；一次遍历构建网络成员表；无未归网节点时跳过全图并查集 |

## 未完成/明确保留

| 项 | 原因 |
|---|---|
| `settle()` 专项 benchmark | 行为/守恒测试全过，排序缓存逻辑已落地；还没有拆分前后同机基准数字，不能声称“快了多少倍” |
| 1.7.10 / 1.6.4 / 26.x | 未开始，不在当前支持承诺内。 |

## 验证命令

```text
./gradlew :topolib-core:test :topolib-graph:test :topolib-api:test --rerun-tasks
./gradlew :topolib-forge-1.20.1:compileJava :topolib-neoforge-1.21.1:compileJava \
  :topolib-fabric-1.20.1:compileJava :topolib-fabric-1.21.1:compileJava verifyCorePurity
```

旧适配器分别在自己的独立 Gradle 工程中 `build`；1.12.2 使用 `--offline`。

## 最终验证

- CI `46816300740`（0.2.0-beta.1）：9 个 job 全部通过（core、1.12.2、1.16.5、1.18.2、1.19.2、
  1.20.1 Forge、1.21.1 NeoForge、1.20.1 Fabric、1.21.1 Fabric）。
- 本地 `:topolib-core:test --rerun-tasks`：167 tests / 0 fail。
- MC 层：1.20.1 / 1.21.1 各 25 tests / 0 fail（`--offline`）。
- `verifyCorePurity` 通过；Forge/NeoForge/Fabric 根项目适配器 build 通过；
  1.12.2 / 1.16.5 / 1.18.2 / 1.19.2 独立工程 build 通过。
- 1.16.5 服务端自测：`SELFTEST1165 failures=0`。
- 1.16.5 真实客户端在 Topology 拆分后复测：server connect、`/topolib test`、`SetFilter`、
  `denyTypes` 回包、截图全部通过。
- Fabric 1.20.1 坏档：文件哈希启动前后不变；恢复原档后 `SELFTESTFABRIC failures=0`。

