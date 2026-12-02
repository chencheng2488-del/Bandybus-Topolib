# 当前状态 / 暂停记录

> 暂停时间：2026-12-02 13:40 +08:00
> 原因：用量峰时前主动暂停，等待下一窗口。

## 当前可交付状态

- 最新提交：`3e489e2`
- Release：`v0.2.0-beta.1`（pre-release，8 个适配器 jar + SHA256SUMS）
  https://github.com/chencheng2488-del/Bandybus-Topolib/releases/tag/v0.2.0-beta.1
- 最近 CI：`46817270005` 9/9 通过；本次归档/文档提交会再触发一次 CI，尚未等结果。
- 公开 API：52 条未变；Topology 已拆分 Persistence/Settlement/Scanner。
- 基准：`BENCHMARKS.md` 已更新为 beta.1 数据：
  - chain 10k `settle p95 = 14 ms`（历史归档为 68 ms，JDK 不同，非严格 A/B）

## 本次 20 分钟窗口完成

- `CODE_REVIEW_2026-11-30.md` 归档到 `docs/archive/`
- 旧 `BENCHMARKS.md` 归档为 `docs/archive/BENCHMARKS-2026-11-29.md`
- 未跟踪的 `ECOSYSTEM_PRIMER.md` / `GLOSSARY.md` 草稿归档
- 新增 `docs/archive/README.md` 说明归档原因与当前入口
- 新增当前 beta.1 基准并更新 `REVIEW_FIXES.md` 基线链接

## 恢复后优先级

1. 确认本次文档提交的 CI 结果。
2. 决定是否把归档草稿重新整理进入正式文档，或保持归档。
3. 继续版本矩阵：优先 Fabric 1.16.5 或 1.18.2/1.19.2（当前 Forge 1.18/1.19 只有服务端线）。
4. 如需严格性能结论，补多次运行/同 JDK 的 settle A/B 基准。

## 暂停约束

- 不再跑构建、不查 CI、不继续写代码，直到用户恢复。
- 工作区应保持干净；`docs/archive` 的历史文档不保证示例版本/状态与当前一致。
