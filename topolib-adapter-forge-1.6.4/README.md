# Topolib Forge 1.6.4 — 最小适配器

这不是完整功能线，只验证了 **Forge 1.6.4 旧工具链和最小模组入口**。

## 已验证

```text
Forge 1.6.4-9.11.1.1345
Gradle 2.14
Java 8
手工 classpath（不用 ForgeGradle）
```

结果：

```text
Forge Mod Loader has identified 4 mods to load
Forge Mod Loader has successfully loaded 4 mods
Done (0.765s)!
[SELFTEST164] server_starting
```

即：

- 最小 `@Mod` 类能编译成 jar
- Forge 1.6.4 服务端能识别并加载
- `FMLServerStartingEvent` 能触发并打印自测日志
- core/api/graph 状态机 selftest 通过：`core_failures=0`

## 为什么不用 ForgeGradle

真实失败记录：

```text
ForgeGradle 1.2: ForgeGradle 1.2 does not support forge 9.11.1.1345
ForgeGradle 1.0: userDevPackageDepConfig 无法解析
Forge 1.6.4 没有 userdev artifact，只有 universal + src
```

因此改用 **官方 Forge 1.6.4 installer 安装服务端**，
再用 Gradle 2.14 + Java 8 对手工 `libs/` 的 universal/MC jar 编译最小入口。

## 构建

准备：

```text
libs/forge-1.6.4-9.11.1.1345-universal.jar
libs/minecraft_server.1.6.4.jar
libs/minecraft-1.6.4.jar
```

运行：

```powershell
$env:JAVA_HOME="D:\Java\jdk8u504-b01"
D:\GradleHome\wrapper\dists\gradle-2.14-bin\...\gradle-2.14\bin\gradle.bat --no-daemon build
```

产物：

```text
build/libs/BandyBus_Topolib_1.6.4-Forge-0.2.0-beta.3.jar
```

## 运行服务端

```text
forge-installer-1.6.4.jar --installServer
java -jar minecraftforge-universal-1.6.4-9.11.1.1345.jar nogui
```

把构建 jar 放进 `mods/`，`eula.txt` 写 `eula=true`。

## MCP 8.11 重混淆链路

2026-12-04 已用 MCP 8.11 + SpecialSource 打通：

```text
MCP 8.11 server.srg/fields.csv/methods.csv
-> SpecialSource 重映射 Minecraft/Forge
-> 用 MCP 名称编译命令
-> SpecialSource -r 重混淆回发布 jar
```

真实服务端输入 `topolib` 命令结果：

```text
[SELFTEST164] server_starting
[SELFTEST164] command_registered
[SELFTEST164] source_ok=true sink_ok=true connect=OK linked=true
[SELFTEST164] command_invoked core_failures=0
[SELFTEST164] here [topolib] here=minecraft:dim_0@0,0,0 registered=true
[SELFTEST164] stats [topolib] nodes=1 networks=0
```

## 自动发现

- 区块加载：`ChunkEvent.Load` 扫描 `chunkTileEntityMap`
- 拆除：`BlockEvent.BreakEvent` 注销节点
- 1.6.4 没有 `BlockEvent.PlaceEvent`，放置由 `/topolib scan` 或后续“右键方块”事件补

## 边界

```text
✅ 工具链可构建
✅ 服务端可加载
✅ FML 生命周期回调
✅ core/api/graph 接入
⬜ 存档/命令
⬜ 发现/网络/GUI
```

1.6.4 的 `mcmod.info` 必须是：

```json
{
  "modinfoversion": 1,
  "modlist": [ { ... } ]
}
```

写成单个对象会被 FML 当成非 mod 文件注入 classpath。
