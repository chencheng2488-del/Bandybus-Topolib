# AGENTS.md — Topolib 交接与下一步

> 下一次会话先读本文件，再读 `VERSION_MATRIX.md`、`SELFTEST.md`。

## 0. 当前事实（2026-12-04）

- 仓库：`D:\JavaYY\InfWh Transplant\libraries\Topolib`
- 分支：`main`，最新提交以 `git log -1` 为准
- **Forge 1.7.10 已完成真实客户端 GUI/网络/过滤回包验证**
- **Forge 1.6.4 客户端 GUI/网络已完成真实客户端验收；链接器已通过客户端右键路径验收；过滤器界面仍未接**
- 不要提交/上传：
  - `docs/MOD_INTRO_zh_CN.md`
  - `docs/MOD_INTRO_en.md`

## 1. 原则

- 不再扩新版本；先只处理 1.6.4。
- 不面向结果编程，不假通过；没有日志/截图就不算。
- 不用 `JAVA_TOOL_OPTIONS` 给整个 Gradle 设代理。
- 需要下载时命令行加 `-Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=7890`
  和对应 https 参数。
- 不删除用户未跟踪的介绍/脚本。

## 2. 完成度

完整完成：

```text
Forge:    1.7.10 / 1.12.2 / 1.16.5 / 1.18.2 / 1.19.2 / 1.20.1 / 1.21.1
Fabric:   1.16.5 / 1.18.2 / 1.19.2 / 1.20.1 / 1.21.1
NeoForge: 1.20.4 / 1.20.6
```

1.7.10 证据：

```text
topolib-adapter-forge-1.7.10/
docs/gui-filter-1.7.10-forge.png
SELFTEST.md -> 1.7.10 Forge
```

客户端日志：

```text
command_sent
[CHAT] [topolib] 已打开 -559 64 11
filter_sent
screenshot_saved
```

边界：链接器物品已注册；真实鼠标右键两次连接尚未单独验收。
发现自测是直接调用 `handlePlace`，不是玩家真实放置。

基本完成：

```text
NeoForge 1.20.1：服务端 + 真实客户端 GUI；过滤回包/消费者未验收
NeoForge 1.21.1：既有完整线；消费者待接
```

服务端线：

```text
NeoForge 1.21.4 / 1.21.8 / 1.21.11 / 26.1.2 / 26.2 / 26.3
```

未完成：

```text
Forge 1.6.4    服务端/命令/发现/存档、GUI/网络/链接器已跑通；过滤器界面未接
```

## 3. Forge 1.6.4：GUI/网络已真实客户端验收（链接器/过滤仍缺）

结果（2026-12-04）：Java8 + Gradle 2.14 + 官方 universal 安装器 + 手工 classpath，
最小 `@Mod` 已编译、服务端已加载并触发 `FMLServerStartingEvent`，日志：

```text
Forge Mod Loader has identified 4 mods to load
Forge Mod Loader has successfully loaded 4 mods
[SELFTEST164] server_starting
[SELFTEST164] source_ok=true sink_ok=true connect=OK linked=true
[SELFTEST164] core_failures=0
```

core 注册/连接 selftest 已通过（`core_failures=0`）；MCP 8.11 + SpecialSource 重混淆链路已跑通；真实 `/topolib here` 注册了 `minecraft:dim_0@0,0,0`，`/topolib stats` 返回 `nodes=1`；`/topolib scan` 走真实 `World.getBlockTileEntity`。存档已用 1.6.4 `WorldSavedData` 通过重启验证；2026-12-06 真实客户端 GUI/网络已通过：`screen_open` -> `[CHAT] gui requested` -> `client_screen=GuiTopolib164` -> 服务端 `ping 0 64 0` + 截图 `docs/gui-1.6.4-forge.png`。链接器已通过客户端右键路径验收（`linker ... result=OK`）；过滤器界面仍未接。

可用缓存：

```text
Forge 1.6.4 universal:
  D:\GradleHome\caches\modules-2\files-2.1\net.minecraftforge\forge\1.6.4-9.11.1.1345\...\forge-1.6.4-9.11.1.1345-universal.jar
Forge 1.6.4 sources:
  ...\forge-1.6.4-9.11.1.1345-src.zip
Minecraft 1.6.4:
  D:\GradleHome\caches\minecraft\net\minecraft\minecraft\1.6.4\minecraft-1.6.4.jar
ForgeGradle 1.2-SNAPSHOT:
  D:\GradleHome\caches\modules-2\files-2.1\net.minecraftforge.gradle\ForgeGradle\1.2-SNAPSHOT\
Gradle 2.14:
  D:\GradleHome\wrapper\dists\gradle-2.14-bin\...\gradle-2.14\bin\gradle.bat
```

步骤：

1. 建 `topolib-adapter-forge-1.6.4` 独立目录，Gradle 2.14 + Java 8
2. `build.gradle` 用 ForgeGradle 1.2-SNAPSHOT + `minecraft { version = "1.6.4-9.11.1.1345" }`
3. 先只编译一个 `@Mod` 最小类，不接 core
4. 工具链通过后，再接 core/api/graph 和最小服务端自测
5. 1.6.4 网络/GUI 不在“最小适配器”范围内，除非工具链和基础服务端都稳定

关键风险：

- 1.6.4 MCP mappings 未确认在本地缓存；若下载源已死，需要找可用映射或改为
  直接对 universal jar 的混淆名编译（不能假装成功）。
- 旧 Gradle 2.14 对新 JDK 不兼容，必须用 Java 8。
- ForgeGradle 1.2 的依赖仓库可能 404；只在真实失败时记录，不硬编“成功”。

验收：

```text
✅ 最小 1.6.4 mod 能编译出 jar
✅ 能启动 1.6.4 服务端
✅ /topolib 或自测日志出现
❌ 做不到就明确写 BLOCKED，不写“进行中”
```

## 4. Forge 1.21.1：GUI/网络/Stack/过滤/链接器已完成

Gradle `runServer` 仍不可用（`build/resources/main` 声明了不存在的 mod）；改用：
- 服务端：`topolib-forge-1.21.1/server/start_persist.bat`（独立 Forge 1.21.1，25575/RCON 25576）
- 客户端：`python topolib-forge-1.21.1/launch_1211_client.py --multiplayer`
  （从已安装 version JSON 拼 classpath，`-Dtopolib.gui1211=true`）
- 证据：`docs/gui-stack-1.21.1-forge.png`、`docs/gui-linker-1.21.1-forge.png`

## 5. 硬约束

- 先读文件，再改代码；不凭记忆猜 API。
- 每次改动：编译 + 自测 + 真实运行。
- 失败照实记录；没有日志/截图不算通过。
- 正式发布只打包完整线。
- push 失败先查代理/TUN，不要无限重试。

## 6. 当前阻塞

```text
1.6.4 过滤器界面：GUI/网络/链接器已通，过滤 UI 未接
测试内存：15.2GB 机器不要同时起多个客户端/服务端
```

## 7. 一句话

**1.7.10 已穿完；1.6.4 MCP 重混淆、真实命令、GUI/网络已跑通；1.21.1 GUI/过滤/Stack/链接器已闭环；1.6.4 过滤器界面是最后一块。**
