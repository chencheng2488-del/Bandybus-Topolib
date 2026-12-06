# AGENTS.md — Topolib 交接与下一步

> 下一次会话先读本文件，再读 `./docs/status/VERSION_MATRIX.md`、`./docs/status/SELFTEST.md`。

## 0. 当前事实（2026-12-06）

- 仓库：`D:\JavaYY\InfWh Transplant\libraries\Topolib`，分支 `main`。
- `1.0.0` 已发布（23 个 jar，tag `v1.0.0`）。  
  https://github.com/chencheng2488-del/Bandybus-Topolib/releases/tag/v1.0.0
- **rc.2 GUI/Stack 方向 16/16、持久化 22/22（真实停服重启）已完成**，
  证据：`./docs/evidence/RC2_EVIDENCE.md`、`./docs/evidence/RC2_PERSISTENCE.md`。
- **Forge 1.21.1 功能线已完成**（GUI / 网络 / Stack / 过滤 / 链接器，
  真实客户端回包 + 截图）。
- **Forge 1.6.4 功能线已完成**：工具链、服务端、命令/存档/发现、客户端
  GUI/网络、链接器、过滤器、Stack 方向、完整 NBT 持久化、贴图/语言
  （真实客户端回包 + 截图）。
- 不要提交/上传：
  - `./docs/MOD_INTRO_zh_CN.md`
  - `./docs/MOD_INTRO_en.md`
- 不要删除用户未跟踪的介绍/脚本；`reference/`、各版本的 `client/`、`server/`、
  `run/` 是本地测试环境，已被 gitignore。

## 1. 原则

- 不面向结果编程，不假通过；没有日志/截图就不算。
- 每次改动：编译 + 自测 + 真实运行（有 GUI/网络的版本必须真实客户端）。
- 不用 `JAVA_TOOL_OPTIONS` 给整个 Gradle 设代理；下载需要代理时在命令行加
  `-Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=7890` 和对应 https 参数。
- 正式发布只打包完整线；公开 API 冻结在 0.2.0 系列。
- push 失败先查代理/TUN，不要无限重试。

## 2. 完成度

### 完整线（构建 + 服务端自测 + 真实客户端/网络）

```text
Forge:    1.6.4 / 1.7.10 / 1.12.2 / 1.16.5 / 1.18.2 / 1.19.2 / 1.20.1 / 1.21.1
Fabric:   1.16.5 / 1.18.2 / 1.19.2 / 1.20.1 / 1.21.1
NeoForge: 1.20.1 / 1.20.4 / 1.20.6 / 1.21.1 / 1.21.4 / 1.21.8 / 1.21.11 / 26.1.2 / 26.2 / 26.3
```

### 证据入口

- GUI/Stack：`./docs/evidence/RC2_EVIDENCE.md`、`./docs/status/SELFTEST.md`
- 持久化：`./docs/evidence/RC2_PERSISTENCE.md`
- 1.6.4：`./docs/status/SELFTEST.md` 的「1.6.4 Forge」小节、
  `docs/gui-1.6.4-forge.png`、`docs/gui-linker-1.6.4-forge.png`、`docs/gui-filter-1.6.4-forge.png`、`docs/gui-direction-1.6.4-forge.png`
- 1.21.1：`./docs/status/SELFTEST.md` 的「1.21.1 Forge」小节、
  `docs/gui-stack-1.21.1-forge.png`、`docs/gui-linker-1.21.1-forge.png`

## 3. Forge 1.6.4：功能线已完成

工具链：

```text
Forge 1.6.4-9.11.1.1345 + Java 8 + Gradle 2.14 + 官方 universal
手工 classpath（ForgeGradle 1.2 对 9.11.1.1345 不可用）
```

构建/发布：

```powershell
$env:JAVA_HOME="D:\Java\jdk8u504-b01"
D:\GradleHome\wrapper\dists\gradle-2.14-bin\...\gradle-2.14\bin\gradle.bat --no-daemon build
# 必须重混淆后才能进游戏，否则命令注册 AbstractMethodError：
java -jar SpecialSource-1.11.0-shaded.jar -i BandyBus_Topolib_1.6.4-Forge-1.0.0.jar ^
  -o ...-reobf.jar -m mcp-combined.srg -r
```

运行：

```text
服务端：topolib-adapter-forge-1.6.4\run_server_164.bat（端口 25579）
客户端：topolib-adapter-forge-1.6.4\run_client_164.bat（--server 127.0.0.1 --port 25579）
```

真实客户端证据：

```text
[CLIENT] [SELFTEST164] screen_open
[CHAT]   [topolib] gui requested
[CLIENT] [SELFTEST164] client_screen=GuiTopolib164
[CLIENT] [SELFTEST164] screenshot_saved
[SERVER] [SELFTEST164] ping 0 64 0
[SERVER] [SELFTEST164] linker minecraft:dim_0@25,71,286 -> minecraft:dim_0@27,71,286 result=OK
```

已踩过的坑（不要重复）：

- 客户端必须用官方 1.6.4 client jar；`libs/` 下不能放 server jar（现改名为
  `libs/minecraft_server.1.6.4.jar.disabled`），否则 FML 按 server 类打补丁，
  所有 checksum 不符。
- 1.6.4 发布 jar 必须 SpecialSource `-r` 重混淆；否则 `ICommand` 注册
  `AbstractMethodError`。
- 重混淆映射不覆盖继承成员：不要在 mod 代码里直接访问 `posX`/`worldObj`/
  `inventory`/`getEntityWorld`/`getPlayerCoordinates`；用坐标包（`link_positions`）
  或声明类 Owner（`EntityPlayer base = player; base.inventory...`）。
- 1.6.4 的截图必须在客户端 tick 线程（`ITickHandler`）里调 `ScreenShotHelper`，
  普通线程会抛 `No OpenGL context found`。

过滤器/方向已接通：`filtertest` 开界面，客户端 8 字段 + 应用 + Stack src/sink/both；
服务端 `filter_set ... allowTypes=[sink]`、`stackmode=source`（截图
`docs/gui-filter-1.6.4-forge.png`、`docs/gui-direction-1.6.4-forge.png`）。

## 4. Forge 1.21.1：完整线已完成

Gradle `runServer` / `runClient` 在本机不可用：ForgeGradle 配置阶段对
`libraries.minecraft.net` 的证书校验失败（TLS 拦截）；即使绕过 TLS，还会遇到
`build/resources/main` 被当成 mod 的旧问题。验收统一用独立服务端 + 本地启动脚本：

```text
服务端：topolib-forge-1.21.1/start_persist.bat（独立 Forge 1.21.1，25575 / RCON 25576）
客户端：python topolib-forge-1.21.1/launch_1211_client.py --multiplayer
        （从已安装版本 JSON 拼 classpath，-Dtopolib.gui1211=true）
```

证据：

```text
client: stack_click_sent=source -> state=... stackDirection=SOURCE
client: filter_click_sent
server: [SELFTEST1211] filter_set ... allowTypes=[bandybus_topolib_test:sink]
client: linker_click_a / linker_click_b
server: [SELFTEST1211] linker ... -> OK
        （节点 78 网络 1；Network#... 节点 2）
```

实现要点：

- 网络：`RequestState` / `StateSnapshot` / `SetFilter` / `OpenGui` / `Ping`；
- 命令：`/topolib stackmode source|sink|both`、`/topolib linkertest`；
- 界面：状态 + 方向 + 8 个过滤字段 + Stack src/sink/both；
- 资源：`pack.mcmeta` + `assets/bandybus_topolib/lang/*.json` + linker 模型；
- 链接器：客户端 `MultiPlayerGameMode.useItemOn` 两次右键，服务端 `LinkerItem` 建链。

## 5. rc.2 证据

- GUI/Stack 16 个版本：`./docs/evidence/RC2_EVIDENCE.md`（每个版本 `stackmode=SOURCE` + 截图）。
- 持久化 22 个版本：`./docs/evidence/RC2_PERSISTENCE.md`（真实停服重启，日志
  `Topolib loaded N nodes from save`）。
- 为持久化验收补的代码：测试节点类型在模组初始化时注册；各服务端启动打印
  读档节点数；1.7.10 tick 处理器注册实例、自测显式 `saveTo`。

## 6. 硬约束

- 先读文件，再改代码；不凭记忆猜 API。
- 每次改动：编译 + 自测 + 真实运行。
- 失败照实记录；没有日志/截图不算通过。
- 正式发布只打包完整线。
- 测试内存：15.2GB 机器不要同时起多个客户端/服务端。

## 7. 当前阻塞 / 下一步

```text
1. 1.21.1 Gradle runServer 的 TLS 证书/环境问题（已用独立服务端 + 本地启动脚本绕过）
```

## 8. 一句话

**1.0.0 已发布（23 个适配器，含 1.6.4）。**
