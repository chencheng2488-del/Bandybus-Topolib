# Topolib Forge 1.21.1

Forge `52.1.21` / Minecraft 1.21.1 适配器。**完整线**：服务端 + 真实客户端
GUI/网络/Stack 方向/8 字段过滤/链接器均已通过。

## 已验证

```text
GUI/网络：/topolib gui -> OpenGui -> TopolibScreen1211 -> RequestState/StateSnapshot
Stack：点击 Stack: src -> /topolib stackmode source -> 快照 stackDirection=SOURCE
过滤：界面 8 字段 -> SetFilter -> 服务端 setNodeFilter（allowTypes=[sink]）
链接器：客户端 useItemOn 两次右键 -> LinkerItem -> result=OK（网络 1 / 节点 2）
```

证据：[`../docs/gui-stack-1.21.1-forge.png`](../docs/gui-stack-1.21.1-forge.png)、
[`../docs/gui-linker-1.21.1-forge.png`](../docs/gui-linker-1.21.1-forge.png)，
日志见 `../docs/status/SELFTEST.md` 的「1.21.1 Forge」。

## 启动

Gradle `runServer` / `runClient` 目前不可用（`build/resources/main` 被当成 mod，
报 mods not found），用独立服务端 + 本地启动脚本：

```text
服务端：start_persist.bat（进入 server/ 独立安装，25575 / RCON 25576）
客户端：python launch_1211_client.py --multiplayer
```

`launch_1211_client.py` 从已安装的 `client/versions/1.21.1-forge-52.1.21` JSON
拼 classpath，并加 `-Dtopolib.gui1211=true`；客户端自动进服并跑完整验收。

## 构建

```powershell
$env:JAVA_HOME="D:\Java\jdk-21"
.\gradlew.bat :topolib-forge-1.21.1:build
```

产物 `build/libs/BandyBus_Topolib_1.21.1-Forge-1.0.0-rc.1.jar`，放进
`server/mods/` 和 `client/mods/` 各一份。

## 实现要点

- `net/TopolibSimpleNetwork`：`OpenGui` / `RequestState` / `StateSnapshot` /
  `SetFilter` / `Ping`；
- `client/TopolibClientHooks1211`：状态 + 方向 + 8 个过滤字段 + Stack 按钮；
- `client/TopolibClientAutoTest1211`：自动点 Stack、应用过滤、截图、链接器右键；
- `TopolibCommand`：`stackmode`、`linkertest`；
- 资源：`pack.mcmeta` + `assets/bandybus_topolib/lang/*.json` + linker 物品模型。

## 边界

```text
✅ 服务端/命令/存档/发现
✅ GUI/网络/Stack/过滤/链接器（真实客户端）
⛔ 标准流体：平台无 IFluidHandler/FluidStack/FluidTank
```
