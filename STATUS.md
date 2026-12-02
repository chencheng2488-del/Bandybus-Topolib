# 当前状态

> 更新时间：2026-12-02 19:10 +08:00

## 当前可交付状态

- 最新提交：`8d6fbc9`（`release: 0.2.0-beta.2`）
- Release：`v0.2.0-beta.2`（pre-release，10 个适配器 jar + SHA256SUMS）
  https://github.com/chencheng2488-del/Bandybus-Topolib/releases/tag/v0.2.0-beta.2
- 新增：Fabric 1.18.2 / 1.19.2 服务端适配器
- 公开 API：52 条未变；Topology 已拆分 Persistence/Settlement/Scanner
- 基准：`BENCHMARKS.md`（beta.1 数据；Topology 拆分后 chain 10k settle p95 14 ms）

## 版本矩阵

| MC | Forge | Fabric | NeoForge |
|---|---|---|---|
| 1.12.2 | ✅ | — | — |
| 1.16.5 | ✅（真实客户端已验证） | ⬜ | — |
| 1.18.2 | 🟡 服务端线 | 🟡 服务端线 | — |
| 1.19.2 | 🟡 服务端线 | 🟡 服务端线 | — |
| 1.20.1 | ✅ | ✅ | 可选 |
| 1.21.1 | ⬜ | ✅ | ✅ |
| 1.6.4 / 1.7.10 / 26.x | ⬜ | ⬜ | ⬜ |

## 待办

1. 等 `forge-1-16-5` CI job 结果；本地 beta.2 selftest 已 `failures=0`，CI 该 job 目前长时间运行。
2. Fabric 1.18.2 / 1.19.2 补 GUI/网络/链接器；当前只有服务端线。
3. Fabric 1.16.5 尚未实现。
4. 1.7.10 / 1.6.4 / 26.x 未开始。
5. 如需严格性能结论，补同 JDK 的 settle A/B 基准。

## 文档

- 当前入口：`README.md`、`ADAPTERS.md`、`SELFTEST.md`、`DESIGN.md`、`PORTING.md`、`BENCHMARKS.md`
- 历史材料：`docs/archive/`（旧审查、旧基准、草稿）
