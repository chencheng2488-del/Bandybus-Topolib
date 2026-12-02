# Topolib 性能基准

> 运行日期：2026-11-29 · JDK 17.0.12 · `-Xmx2g`
> 机器：AMD Ryzen 9 9955HX（16C/32T）· 15.2 GB RAM · Windows
> 复现：`./gradlew :topolib-core:benchmark --offline`

## 1. 场景

两组：

| 场景 | 说明 |
|---|---|
| **isolated** | 注册 N 个互不连接的节点；测登记、存档、读档、空转结算 |
| **chain** | 注册 N 个源/汇交替节点，串成一条链；测构建、存档、读档、结算 |

`chain` 的构建包含 N 次 `connect`；基准通过 `Topology.batch(...)` 把 N 次网络协调
压成一次，否则逐条 `connect` 是 **O(N²)** 的构造（5k 约 57 秒）。

所有数值单位为毫秒；`settle` 是 20 次采样的 p50/p95。

## 2. 结果

| 场景 | 节点数 | 构建/登记 | 存档 | 读档 | settle p50 | settle p95 | 已用堆 |
|---|---:|---:|---:|---:|---:|---:|---:|
| isolated | 1,000 | 14 | 23 | 64 | 2 | 17 | 13 MB |
| isolated | 5,000 | 11 | 131 | 121 | 6 | 9 | 115 MB |
| isolated | 10,000 | 14 | 109 | 300 | 6 | 19 | 59 MB |
| chain（batch） | 1,000 | 51 | 17 | 15 | 6 | 8 | 116 MB |
| chain（batch） | 5,000 | 29 | 73 | 118 | 26 | 36 | 281 MB |
| chain（batch） | 10,000 | 67 | 338 | 180 | 27 | 68 | 215 MB |

> 登记耗时在 isolated 里只有十几毫秒：此前每次 `register` 都全量 `reconcile`，
> 10k 登记要 204 秒；现在新节点没有边时跳过协调，登记变成近似线性。
>
> chain 使用 `Topology.batch(...)` 把 N 次 `connect` 的协调压成一次；不 batch 时
> 仍是 O(N²)，5k 建链约 57 秒。

## 3. 结论

- **1k 网络**：构建 51 ms、结算 p95 8 ms，安全；
- **5k 网络**：batch 构建 29 ms、结算 p95 36 ms；**B2 目标可用**；
- **10k 网络**：batch 构建 67 ms、结算 p95 68 ms；构建可以，但结算超过 50 ms tick，
  不能承诺 10k 每 tick 结算；
- 不带 batch 的批量 `connect` 仍是 O(N²)，只适合交互式逐条连接。

### 已知瓶颈

1. `connect` 不 batch 时每次都全量 `reconcile`，批量建边是 O(N²)；
2. `reconcile` 自身是 O(N)；
3. settle 在 10k 链上 p95 68 ms，超过 20 TPS 的单 tick 预算。

### 建议

- 1.0 性能承诺写 **5k 节点/网络（batch 建网，结算 p95 < 50 ms）**；
- 10k 只承诺“可构建/可存档”，不承诺每 tick 结算；
- 文档里明确：批量脚本必须走 `Topology.batch`，否则建网会退化到 O(N²)；
- 后续若要 10k/每 tick，先优化 settle 的分配循环，再复测本基准。

## 4. 测量边界

- 这是纯 JVM 假世界，不含 Minecraft 区块加载、方块实体 tick、网络同步；
- `settle` 只测引擎循环，不含消费者容器实现的开销；
- 堆占用受 GC 影响，只作数量级参考；
- 机器和 JDK 不同，绝对值会变；比较同一台机器上的规模趋势才有意义。
