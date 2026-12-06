# Topolib 1.0.0-rc.2

> 状态：预发布（pre-release）。rc.1 已发布，rc.2 为 GUI/持久化验收与 1.6.4/1.21.1 收尾版本。
> 证据：`../../evidence/RC2_EVIDENCE.md`、`../../evidence/RC2_PERSISTENCE.md`、`../../status/SELFTEST.md`；逐版本缺口见 `../../status/VERSION_MATRIX.md`。

## 本版重点

- **GUI/Stack 方向 16/16**：16 个带客户端的版本完成真实客户端点击 -> 命令 ->
  服务端回包 -> 截图，见 `../../evidence/RC2_EVIDENCE.md`。
- **持久化 22/22**：22 个 rc.1 适配器完成真实停服重启，启动日志
  `Topolib loaded N nodes from save`，见 `../../evidence/RC2_PERSISTENCE.md`。
- **Forge 1.6.4 纳入**：工具链、服务端、命令/存档/发现、客户端 GUI/网络/
  链接器/过滤器界面全部完成；发布 jar 为 SpecialSource reobf 版本。
- **Forge 1.21.1 完整线**：GUI/网络/Stack/方向/8 字段过滤/链接器，真实客户端回包。

## 适配器与资产

本版共 23 个适配器 jar（rc.1 的 22 个 + Forge 1.6.4）：

```text
Forge:    1.6.4 / 1.7.10 / 1.12.2 / 1.16.5 / 1.18.2 / 1.19.2 / 1.20.1 / 1.21.1
Fabric:   1.16.5 / 1.18.2 / 1.19.2 / 1.20.1 / 1.21.1
NeoForge: 1.20.1 / 1.20.4 / 1.20.6 / 1.21.1 / 1.21.4 / 1.21.8 / 1.21.11 / 26.1.2 / 26.2 / 26.3
```

资产：

- `BandyBus_Topolib_<MC>-<Loader>-1.0.0-rc.2.jar`
- `SHA256SUMS`（所有 jar）
- `rc2_jars.json`（路径、大小、SHA256）

## 安装

1. 选择与游戏版本、加载器匹配的 jar，放入 `mods/`。
2. 依赖：Forge / NeoForge / Fabric Loader + Fabric API（Fabric 版本）。
3. 客户端与服务端都需要安装同一个 jar；拓扑状态由服务端持久化。

Java 要求：

```text
Forge 1.6.4 / 1.7.10 / 1.12.2 / 1.16.5：Java 8
Forge 1.18.2 / 1.19.2 / 1.20.1：Java 17
Forge 1.21.1 / Fabric 1.21.1：Java 21
NeoForge 1.20.1 / 1.20.4 / 1.20.6：Java 17
NeoForge 1.21.1 ~ 26.3：Java 21（26.x 以对应加载器要求为准）
```

## 升级

- 拓扑数据格式未变；rc.1 存档可直接被 rc.2 读取。
- 1.6.4 是新增适配器，不涉及旧存档迁移。
- 若从更早 beta 升级，仍按原 `Topolib loaded N nodes from save` 日志确认读档。

## 已知限制

- Fabric 1.16.5 的“链接器真实鼠标”如仍未补验，会单独标注；Fabric 1.18.2/1.19.2\n  与 Forge 1.7.10/1.18.2/1.19.2 已补验。
- Forge 1.21.1 标准流体 N/A：平台无 `IFluidHandler` / `FluidStack` / `FluidTank`。
- Fabric 1.16.5 标准流体 N/A：`fabric-api 0.42.0+1.16` 无 Transfer API。
- Forge 1.21.1 的 Gradle `runServer` / `runClient` 在本机受 ForgeGradle 对
  `libraries.minecraft.net` 的证书校验失败影响；验收使用独立服务端 + 本地启动
  脚本，不影响发布 jar。

## SHA256

见同 Release 的 `SHA256SUMS` 与 `rc2_jars.json`。
