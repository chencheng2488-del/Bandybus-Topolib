# Topolib 1.0.0

> 正式版（stable）。23 个适配器，覆盖 Forge 1.6.4 ~ 1.21.1、Fabric 1.16.5 ~ 1.21.1、
> NeoForge 1.20.1 ~ 26.3。证据见 `../status/SELFTEST.md`、`../status/VERSION_MATRIX.md`、`RC2_*.md`。

## 本版重点

- **1.6.4 完整化**：GUI Stack 方向按钮、`/topolib stackmode`、状态快照方向、
  完整 NBT `DataStore`（节点/连接/过滤/方向一起保存）、链接器贴图与中英文语言。
- **GUI/Stack 方向 16/16**：16 个带客户端的版本完成真实客户端点击 -> 命令 ->
  服务端回包 -> 截图。
- **持久化 22/22**：rc.1 的 22 个适配器真实停服重启验收；1.6.4 另做完整
  DataStore 重启验收。
- **Forge 1.21.1 完整线**：GUI/网络/Stack/过滤/链接器。
- **链接器真实鼠标**：Forge 1.7.10/1.18.2/1.19.2、Fabric 1.16.5/1.18.2/1.19.2 已补验。
- **NeoForge 1.20.1 过滤消费者**：`filter_consumer=true denied=0 allowed=3`。

## 适配器与资产

```text
Forge:    1.6.4 / 1.7.10 / 1.12.2 / 1.16.5 / 1.18.2 / 1.19.2 / 1.20.1 / 1.21.1
Fabric:   1.16.5 / 1.18.2 / 1.19.2 / 1.20.1 / 1.21.1
NeoForge: 1.20.1 / 1.20.4 / 1.20.6 / 1.21.1 / 1.21.4 / 1.21.8 / 1.21.11 / 26.1.2 / 26.2 / 26.3
```

资产：

- `BandyBus_Topolib_<MC>-<Loader>-1.0.0.jar`（23 个）
- `SHA256SUMS`
- `1.0.0_jars.json`

## 安装

1. 选择与游戏版本、加载器匹配的 jar，放入 `mods/`。
2. 客户端与服务端都需要安装同一个 jar；拓扑状态由服务端持久化。
3. Fabric 版本需要 Fabric Loader + Fabric API。

Java 要求：

```text
Forge 1.6.4 / 1.7.10 / 1.12.2 / 1.16.5：Java 8
Forge 1.18.2 / 1.19.2 / 1.20.1：Java 17
Forge 1.21.1 / Fabric 1.21.1：Java 21
NeoForge 1.20.1 / 1.20.4 / 1.20.6：Java 17
NeoForge 1.21.1 ~ 26.3：Java 21（26.x 以对应加载器要求为准）
```

## 升级

- 1.7.10 ~ 26.3 的拓扑数据格式未变；rc.1/rc.2 存档可直接读取。
- **1.6.4 存档格式在 1.0.0 升级为完整 DataStore**：rc.2 的 1.6.4 存档只含
  节点坐标，1.0.0 不会自动迁移；重新登记节点/过滤/方向即可（1.6.4 rc.2 仅发布过
  预发布包，影响范围有限）。
- 若从更早 beta 升级，启动日志 `Topolib loaded N nodes from save` 可确认读档。

## 已知限制

- Forge 1.21.1 标准流体 N/A：平台无 `IFluidHandler` / `FluidStack` / `FluidTank`。
- Fabric 1.16.5 标准流体 N/A：`fabric-api 0.42.0+1.16` 无 Transfer API。
- Forge 1.21.1 的 Gradle `runServer` / `runClient` 在本机受 ForgeGradle 对
  `libraries.minecraft.net` 的证书校验失败影响；验收使用独立服务端 + 本地启动
  脚本，不影响发布 jar。
- 1.6.4 构建需要本地 `libs/`（官方 client/server/universal jar）与 Gradle 2.14；
  发布 jar 已 reobf，可直接安装。

## SHA256

见同 Release 的 `SHA256SUMS` 与 `1.0.0_jars.json`。
