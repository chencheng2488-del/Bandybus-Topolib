# Topolib Forge 1.6.4

Forge `1.6.4-9.11.1.1345` 适配器。当前已完成**服务端 + 真实客户端 GUI/网络/链接器/过滤器界面**。

## 已验证

```text
工具链：Java 8 + Gradle 2.14 + 官方 Forge universal + 手工 classpath
服务端：FML 加载、core selftest、/topolib here/scan/stats、发现、WorldSavedData 存档
客户端：OpenGui -> GuiTopolib164 -> Ping 回服务端（真实客户端 + 截图）
链接器：客户端两次右键 -> LinkerItem 建链（result=OK）\n过滤：GUI 8 字段 -> SetFilter -> 服务端 filter_set allowTypes=[sink]
方向：GUI Stack src/sink/both -> stackmode，重启后仍保留（完整 NBT DataStore）
```

证据：

```text
[CLIENT] [SELFTEST164] screen_open
[CHAT]   [topolib] gui requested
[CLIENT] [SELFTEST164] client_screen=GuiTopolib164
[SERVER] [SELFTEST164] ping 0 64 0
[SERVER] [SELFTEST164] linker minecraft:dim_0@25,71,286 -> minecraft:dim_0@27,71,286 result=OK
```

截图：[`../docs/gui-1.6.4-forge.png`](../docs/gui-1.6.4-forge.png)、
[`../docs/gui-linker-1.6.4-forge.png`](../docs/gui-linker-1.6.4-forge.png)。

## 构建

准备（本地 `libs/`，不入库）：

```text
libs/forge-1.6.4-9.11.1.1345-universal.jar
libs/minecraft_server.1.6.4.jar（编译用；客户端启动时要保持隐藏，见下）
libs/minecraft-1.6.4.jar
```

```powershell
$env:JAVA_HOME="D:\Java\jdk8u504-b01"
D:\GradleHome\wrapper\dists\gradle-2.14-bin\...\gradle-2.14\bin\gradle.bat --no-daemon build
```

产物 `build/libs/BandyBus_Topolib_1.6.4-Forge-1.0.0.jar` 是 MCP 名称，**不能直接进游戏**，
必须用 SpecialSource 按 `mcp-combined.srg` 反向重混淆：

```powershell
java -jar SpecialSource-1.11.0-shaded.jar `
  -i build\libs\BandyBus_Topolib_1.6.4-Forge-1.0.0.jar `
  -o build\libs\BandyBus_Topolib_1.6.4-Forge-1.0.0-reobf.jar `
  -m mcp-combined.srg -r
```

否则命令注册会抛 `AbstractMethodError`。

## 运行

```text
服务端：run_server_164.bat（25579，mods/ 放 reobf jar）
客户端：run_client_164.bat（Java 8，--server 127.0.0.1 --port 25579）
```

客户端注意事项：

- 必须使用官方 1.6.4 client jar，不能用重映射的 `mcp-minecraft_client.jar`。
- `libs/` 下不能有 `minecraft_server*.jar`，否则 FML 会按 server 类打补丁并报
  checksum 不符。仓库里用 `libs/minecraft_server.1.6.4.jar.disabled` 保存该文件。
- 截图必须在客户端 tick 线程（`ITickHandler`）里做，普通线程会
  `No OpenGL context found`。

## 关键坑（重混淆映射）

`mcp-combined.srg` 不覆盖继承成员，mod 代码不要直接访问 `posX` / `worldObj` /
`inventory` / `getEntityWorld` / `getPlayerCoordinates`：

- 位置信息通过自定义包 `link_positions` 由服务端下发；
- 需要 `inventory` 时用声明类 Owner：`EntityPlayer base = player; base.inventory...`。

## 边界

```text
✅ 工具链/构建/重混淆
✅ 服务端/命令/存档/发现
✅ 客户端 GUI/网络
✅ 链接器（客户端右键路径）
✅ 过滤器界面（8 字段 + 应用）
✅ Stack 方向（命令 + GUI + 状态快照）
✅ 完整持久化（节点/连接/过滤/方向）
```
