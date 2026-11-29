# Changelog

## 0.2.0-beta.0 — 2026-11-29

公共 API 冻结版本。

### Added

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
