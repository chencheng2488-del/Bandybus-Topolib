# Topolib v0.2.0-beta.3（2026-12-04 同步）

本次同步把 `v0.2.0-beta.3` 的发布资产更新到当前源码，并补齐 1.7.10、Fabric 1.16.5、NeoForge 1.20.4 / 1.20.6。

## 本次新增/完成

- **Forge 1.7.10 完整线**：节点发现、链接器物品、GUI、`SimpleNetworkWrapper` 网络；真实客户端连接独立服务器并完成过滤回包。
- **Fabric 1.16.5 完整线**：节点发现、链接器、GUI、legacy channel 网络；真实客户端截图与回包。
- **NeoForge 1.20.4 / 1.20.6 完整线**：payload 网络、链接器、GUI、`/topolib test`；真实客户端过滤回包。
- **1.20.5+ 快速进入**：客户端测试自动跳过讲述者/无障碍引导，不再需要人工点“继续”。

## 真实运行证据

1.7.10：

```text
command_sent
[CHAT] [topolib] 已打开 -559 64 11
filter_sent
screenshot_saved
```

1.20.4 / 1.20.6：

```text
onboarding_dismissed
command_sent
filter_sent
state=State[... denyTypes=bandybus_topolib_test:sink ...]
screenshot_saved
```

服务端自测均为 `failures=0`。

## 发布文件

| Minecraft | 加载器 | 文件 |
|---|---|---|
| 1.7.10 | Forge | `BandyBus_Topolib_1.7.10-Forge-0.2.0-beta.3.jar` |
| 1.12.2 | Forge | `BandyBus_Topolib_1.12.2-Forge-0.2.0-beta.3.jar` |
| 1.16.5 | Forge | `BandyBus_Topolib_1.16.5-Forge-0.2.0-beta.3.jar` |
| 1.16.5 | Fabric | `BandyBus_Topolib_1.16.5-Fabric-0.2.0-beta.3.jar` |
| 1.18.2 | Forge | `BandyBus_Topolib_1.18.2-Forge-0.2.0-beta.3.jar` |
| 1.18.2 | Fabric | `BandyBus_Topolib_1.18.2-Fabric-0.2.0-beta.3.jar` |
| 1.19.2 | Forge | `BandyBus_Topolib_1.19.2-Forge-0.2.0-beta.3.jar` |
| 1.19.2 | Fabric | `BandyBus_Topolib_1.19.2-Fabric-0.2.0-beta.3.jar` |
| 1.20.1 | Forge | `BandyBus_Topolib_1.20.1-Forge-0.2.0-beta.3.jar` |
| 1.20.1 | Fabric | `BandyBus_Topolib_1.20.1-Fabric-0.2.0-beta.3.jar` |
| 1.20.4 | NeoForge | `BandyBus_Topolib_1.20.4-NeoForge-0.2.0-beta.3.jar` |
| 1.20.6 | NeoForge | `BandyBus_Topolib_1.20.6-NeoForge-0.2.0-beta.3.jar` |
| 1.21.1 | Fabric | `BandyBus_Topolib_1.21.1-Fabric-0.2.0-beta.3.jar` |
| 1.21.1 | NeoForge | `BandyBus_Topolib_1.21.1-NeoForge-0.2.0-beta.3.jar` |

`SHA256SUMS.txt` 包含以上所有资产的校验和。

## 已知边界

- **Forge 1.6.4 不包含在本次 Release**：目前只有可构建、可启动、可触发 FML 事件的最小适配器，core/命令/存档/网络未接，不能当作完整版本发布。
- Forge 1.21.1 仍未有可运行适配器。
- NeoForge 1.20.1 是“基本完成”（GUI 已验证，过滤回包/消费者未验收），未放入本次完整资产。
- NeoForge 1.21.4 / 1.21.8 / 1.21.11 / 26.x 仍是服务端线，不放入完整 Release。
- 链接器的**真实鼠标右键两次连接**仍未单独验收；发现层的真实玩家放置/拆除仍是后续项。
- 公共 API 仍冻结在 0.2.0 系列。
