# Topolib 性能基准

> 运行日期：2026-12-02 · JDK 21.0.9 · `-Xmx2g`
> 机器：AMD Ryzen 9 9955HX（16C/32T）· Windows
> 代码：`0.2.0-beta.1`（Topology 已拆分 + settle 缓存/成员表优化）
> 复现：`./gradlew :topolib-core:benchmark --offline`

历史基线（拆分前）已归档到
[docs/archive/BENCHMARKS-2026-11-29.md](../archive/BENCHMARKS-2026-11-29.md)，
用于对照，不代表当前实现。

## 1. 场景

| 场景 | 说明 |
|---|---|
| **isolated** | 注册 N 个互不连接的节点；测登记、存档、读档、空转结算 |
| **chain** | 注册 N 个源/汇交替节点，串成一条链；测构建、存档、读档、结算 |

`chain` 的构建走 `Topology.batch(...)`，把 N 次 `connect` 的网络协调压成一次。
`settle` 为 20 次采样，表中是 p50/p95。

## 2. 结果

| 场景 | 节点数 | 构建/登记 | 存档 | 读档 | settle p50 | settle p95 | 已用堆 |
|---|---:|---:|---:|---:|---:|---:|---:|
| isolated | 1,000 | 6 | 11 | 27 | 1 | 4 | 14 MB |
| isolated | 5,000 | 3 | 47 | 45 | 2 | 3 | 81 MB |
| isolated | 10,000 | 4 | 51 | 126 | 2 | 3 | 82 MB |
| chain（batch） | 1,000 | 25 | 10 | 7 | 2 | 3 | 127 MB |
| chain（batch） | 5,000 | 14 | 55 | 59 | 7 | 12 | 179 MB |
| chain（batch） | 10,000 | 29 | 147 | 115 | 10 | 14 | 222 MB |

## 3. 与历史基线的对比

历史数据（JDK 17，拆分前）见归档：

| 场景 | 旧 settle p95 | 当前 settle p95 | 说明 |
|---|---:|---:|---|
| chain 1,000 | 8 ms | 3 ms | 排序/成员扫描减少 |
| chain 5,000 | 36 ms | 12 ms | 同上 |
| chain 10,000 | 68 ms | 14 ms | 从“超过 50 ms tick”回到 tick 预算内 |

注意：机器和 JDK 不完全相同（旧 17 / 新 21），这不是严格的 A/B；
但同一基准脚本、同一机器家族下，数量级改善与 settle 的排序缓存/成员表优化一致。
历史 isolated 数据也因登记路径优化而明显下降。

## 4. 结论

- **1k 网络**：构建 25 ms、结算 p95 3 ms，安全；
- **5k 网络**：batch 构建 14 ms、结算 p95 12 ms；
- **10k 网络**：batch 构建 29 ms、结算 p95 14 ms；本次样本已低于 50 ms tick。
- 不 batch 的批量 `connect` 仍是 O(N²)，只适合交互式逐条连接。

## 5. 已知瓶颈

1. 不带 batch 的批量 `connect` 每次全量 `reconcile`，建网退化到 O(N²)；
2. `reconcile` 自身仍是 O(N)；
3. 基准是纯 JVM 假世界，不含 Minecraft 区块加载、方块实体 tick、网络同步；
4. 单次运行，未做多轮统计显著性；堆占用只作数量级参考。

## 6. 测量边界

- `settle` 只测引擎循环，不含消费者容器实现开销；
- 机器和 JDK 不同，绝对值会变；比较同一脚本的规模趋势和同机对照才有意义；
- 本基准没有覆盖 1.12.2 的 reobf 生产 jar、真实存档 I/O、GUI/网络线程。
