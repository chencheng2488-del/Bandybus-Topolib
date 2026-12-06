# rc.2 持久化验收（22/22，2026-12-06）

本文件记录 rc.2 的**真实重启**持久化验收，不是同一进程内的 `saveTo`/`loadFrom` 自测。

## 方法

每个版本两阶段：

1. **Phase A（写入）**：启动真实服务器跑该版本的自测，自测创建测试节点
   （`bandybus_topolib_test:source` / `sink` 等）并落盘；停服。
2. **Phase B（重启读取）**：用同一个世界重启服务器，**不开自测**；读取启动日志里的
   `Topolib loaded N nodes from save`，要求 `N >= 2`。

判定：日志行来自服务端启动时真正从 `SavedData` 读档（在 chunk 发现之前），
`N >= 2` 说明 Phase A 的 source/sink 节点跨进程存活。

辅助脚本：`rc2_persist_one.ps1`（两阶段跑批）、`rc2_rcon.py`（RCON），
日志 `rc2_persist_<版本>_A.log` / `_B.log`（`*.log` 不入库）。

## 结果

| 版本 | 加载器 | Phase A | 重启后加载 | 结果 |
|---|---|---|---|---|
| 1.20.1 | NeoForge | selftest OK | `Topolib loaded 2 nodes from save` | ✅ |
| 1.20.4 | NeoForge | selftest OK | `Topolib loaded 14 nodes from save` | ✅ |
| 1.20.6 | NeoForge | selftest OK | `Topolib loaded 6 nodes from save` | ✅ |
| 1.21.1 | NeoForge | selftest OK | `Topolib loaded 5 nodes from save` | ✅ |
| 1.21.4 | NeoForge | selftest OK | `Topolib loaded 5 nodes from save` | ✅ |
| 1.21.8 | NeoForge | selftest OK | `Topolib loaded 5 nodes from save` | ✅ |
| 1.21.11 | NeoForge | selftest OK | `Topolib loaded 5 nodes from save` | ✅ |
| 26.1.2 | NeoForge | selftest OK | `Topolib loaded 5 nodes from save` | ✅ |
| 26.2 | NeoForge | selftest OK | `Topolib loaded 5 nodes from save` | ✅ |
| 26.3 | NeoForge | selftest OK | `Topolib loaded 5 nodes from save` | ✅ |
| 1.7.10 | Forge | selftest OK（补了显式 save） | `Topolib loaded 2 nodes from save` | ✅ |
| 1.12.2 | Forge | selftest OK | `Topolib 1.12.2 loaded 12 nodes` | ✅ |
| 1.16.5 | Forge | selftest OK | `Topolib loaded 2 nodes from save` | ✅ |
| 1.18.2 | Forge | selftest OK | `Topolib loaded 2 nodes from save` | ✅ |
| 1.19.2 | Forge | selftest OK | `Topolib loaded 2 nodes from save` | ✅ |
| 1.20.1 | Forge | selftest OK | `Topolib loaded 14 nodes from save` | ✅ |
| 1.21.1 | Forge | 独立服务端手工写入 | `Topolib loaded 4 nodes from save` | ✅ |
| 1.16.5 | Fabric | selftest OK | `Topolib loaded 2 nodes from save` | ✅ |
| 1.18.2 | Fabric | selftest OK | `Topolib loaded 2 nodes from save` | ✅ |
| 1.19.2 | Fabric | selftest OK | `Topolib loaded 3 nodes from save` | ✅ |
| 1.20.1 | Fabric | selftest OK | `Topolib loaded 3 nodes from save` | ✅ |
| 1.21.1 | Fabric | selftest OK | `Topolib loaded 3 nodes from save` | ✅ |

## 验收中发现并修掉的问题

1. **测试节点类型必须在读档前注册**。Fabric、Forge 1.16.5/1.18.2/1.19.2、
   1.12.2、1.7.10、NeoForge 1.20.1 原先只在自测运行时注册
   `bandybus_topolib_test:source/sink`，重启时读档看到未知类型会把节点丢掉
   （表现为 `loaded 0/1`）。已改为在模组初始化时注册测试类型，读档顺序正确。
2. **1.7.10 服务端 tick 处理器没有生效**。`FMLCommonHandler.bus()`
   注册的是 `Forge1710Server.class`（Class 对象），静态 `onServerTick` 不会被扫描，
   周期保存/`ensureStarted` 都不跑。改为注册实例并把 `onServerTick` 改成实例方法；
   同时在 1.7.10 自测结束前显式 `saveTo`，不依赖停服保存。
3. **Forge 1.21.1 的 Gradle `runServer` 起不来**（
   `build/resources/main` 声明了不存在的 mod），按 AGENTS.md §4 改用
   **独立 Forge 1.21.1 服务端 + jar 放 `mods/`** 验收：RCON 放箱子发现节点，
   再把方块换成空气（节点保留、无方块可被重新发现），`save-all` 后重启，
   读档 4 个节点。
4. 各版本启动时增加 `Topolib loaded {} nodes from save` 日志（1.12.2 原有
   类似日志），作为重启验收的可核对证据。

## 说明

- NeoForge 1.20.4 / Forge 1.20.1 的加载数是 14：世界里此前自测留下的容器节点
  也在存档里，数量大于 2，结论不变。
- 该验收只覆盖拓扑节点持久化（节点、类型、连接、方向等由核心存档承载）；
  不覆盖玩家实机操作与 GUI，那些在 `./RC2_EVIDENCE.md`。
