# AGENTS.md — Topolib 交接与下一步

> 这是给下一次会话的**第一入口**。开工前先读本文件，再读
> `VERSION_MATRIX.md`、`SELFTEST.md`。不要只看旧对话摘要。

## 0. 当前事实（2026-12-04）

- 仓库：`D:\JavaYY\InfWh Transplant\libraries\Topolib`
- 分支：`main`
- 最新提交：以 `git log -1` 为准
- 1.20.4 的 GUI/网络/链接器已完成并做过真实客户端验证。
- 工作区还有两个**不要提交/上传**的文件：
  - `docs/MOD_INTRO_zh_CN.md`（已修改）
  - `docs/MOD_INTRO_en.md`（未跟踪）
  这是用户要自己用的 MC百科介绍，明确要求不上传。

## 1. 先记住：不要再“铺新版本”

上一阶段的问题是**广度优先**：

```text
搭服务端骨架 → 构建/自测通过 → 开下一个版本
```

结果留下很多 `🟡`：能跑服务端，但没有 GUI/网络/链接器。

**禁止**：

- 不要再为了矩阵好看新建版本目录。
- 不要把只有服务端线的版本写成“完整支持”。
- 不要用 `JAVA_TOOL_OPTIONS` 给整个 Gradle 设代理；会破坏依赖解析。
  需要下载时，只在 Gradle 命令上加
  `-Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=7890` 等参数。
- 不要在适配新版本时直接改共享的 `topolib-mc-1.20.6`；先复制专用 mc 层。
- 不要删除用户未跟踪的介绍/脚本文件。

## 2. 当前完成度

完整完成（构建 + 服务端自测 + 真实客户端/网络验证）：

```text
Forge:    1.12.2 / 1.16.5 / 1.18.2 / 1.19.2 / 1.20.1
Fabric:   1.16.5 / 1.18.2 / 1.19.2 / 1.20.1 / 1.21.1
NeoForge: 1.20.4
```

NeoForge 1.20.4 的证据：

```text
topolib-neoforge-1.20.4/  build/libs/BandyBus_Topolib_1.20.4-NeoForge-0.2.0-beta.3.jar
docs/gui-filter-1.20.4-neoforge.png
SELFTEST.md -> 1.20.4 NeoForge
```

真实客户端日志已确认：

```text
command_sent
linker_command_sent
filter_sent
state=State[... denyTypes=bandybus_topolib_test:sink ...]
screenshot_saved
```

基本完成：

```text
NeoForge 1.20.1：服务端 + 真实客户端 GUI；过滤回包/消费者未验收
NeoForge 1.21.1：既有完整线；消费者待接
```

服务端线（不能叫完整）：

```text
Forge 1.7.10           服务端/存档/命令/自测
NeoForge 1.20.6        服务端 + 命令 + 发现（合成放置）
NeoForge 1.21.4        同上
NeoForge 1.21.8        同上
NeoForge 1.21.11       同上
NeoForge 26.1.2        服务端 + 命令 + 发现（合成放置）
NeoForge 26.2          同上
NeoForge 26.3          同上
```

未完成：

```text
Forge 1.21.1   编译通过，但 ForgeGradle runServer 不加载 classes；脚手架已删除
Forge 1.6.4    旧工具链阻塞
```

## 3. 下一件事：1.20.6 移植

目标：把 1.20.4 已验证的 client/net/item 线复制到
`topolib-neoforge-1.20.6`，再做真实客户端验证。

可复用的 1.20.4 文件：

```text
topolib-neoforge-1.20.4/src/main/java/com/bandybus/topolib/neoforge1204/
  client/TopolibClientAutoTest.java
  client/TopolibClientHooks.java
  client/TopolibEndpointScreen.java
  item/ContainerStorageView.java
  item/TopolibItems.java
  item/TopolibLinkerItem.java
  net/TopolibNetwork.java
  net/TopolibPayloads.java
  TopolibAccess.java
```

注意 1.20.6 与 1.20.4 的差异：

- 1.20.6 用 `META-INF/neoforge.mods.toml`，不是 `mods.toml`
- 1.20.6 的 `SavedData` 已用 Provider 版本，已有 `mc-1.20.6` 层
- 1.20.6 的 payload 注册 API 可能仍与 1.20.4 相同；
  先编译，按报错逐项改，不要直接套 1.21 的 `StreamCodec`
- 客户端事件在 1.20.6 仍是 `TickEvent.ClientTickEvent` 的 phase 形式
- `DeferredRegister.Items` / `DeferredItem` 在 1.20.6 可用；
  如果 1.20.6 运行时物品注册报错，回退到 `BuiltInRegistries.ITEM`

验收顺序：

1. 服务端编译 + `TOPOLIB_SELFTEST=true`，必须 `failures=0`
2. 客户端离线 GUI 截图
3. 独立服务器 + `quickPlayMultiplayer` 真实连接
4. `/topolib test` 打开界面
5. 写入过滤并确认回包 `denyTypes=...`
6. 截图保存到 `docs/gui-filter-1.20.6-neoforge.png`
7. 通过后才把 `VERSION_MATRIX.md` 的 1.20.6 改成 `✅`

命令模板：

```powershell
$env:JAVA_HOME="D:\Java\jdk-21"
$env:TOPOLIB_SELFTEST="true"
.\gradlew.bat "-Dhttp.proxyHost=127.0.0.1" "-Dhttp.proxyPort=7890" `
  "-Dhttps.proxyHost=127.0.0.1" "-Dhttps.proxyPort=7890" `
  :topolib-neoforge-1.20.6:runServer
```

客户端：

```powershell
$env:TOPOLIB_GUI1206="true"
$env:TOPOLIB_QUICKPLAY="1"
.\gradlew.bat ... :topolib-neoforge-1.20.6:runClient
```

真实客户端连接时，若卡在 `AddressCheck`，只在客户端 run 配置里加：

```text
-Dhttp.proxyHost=127.0.0.1
-Dhttp.proxyPort=1
-Dhttps.proxyHost=127.0.0.1
-Dhttps.proxyPort=1
-Dhttp.nonProxyHosts=127.0.0.1|localhost
```

这不是 Topolib 的修复，只是绕过原版网络阻塞。

## 4. 1.20.6 之后

```text
1.21.4 -> 1.21.8 -> 1.21.11
26.1.2 -> 26.2 -> 26.3
```

每次只复制已经过验证的实现；API 不同先编译，不要重写整体架构。

## 5. 可选的 Forge 1.21.1 诊断（不要占用整轮）

已知：

```text
ForgeGradle 6 编译成功
runServer 报：
constructed 0 mods: [], but had 1 mods specified: [bandybus_topolib]
The following classes are missing, but are reported in the mods.toml: [bandybus_topolib]
```

已试无效：

- `source sourceSets.main`
- `mods { bandybus_topolib { source sourceSets.main } }`
- 把 mc 层切到 1.20.6

下一步：

1. `runServer --info` 检查 `-Dfml.modFolders` 是否包含 `build/classes/java/main`
2. 对比 ForgeGradle 6 官方 run 配置
3. 实在不行就构建 jar 放进 `run/mods` 做纯 jar 验证
4. 仍不行就停

## 6. 硬约束

- 先读文件，再改代码；不要凭记忆猜 API。
- 每次改动都要**编译 + 自测 + 真实运行**。
- 失败照实记录；没有日志/截图不算通过。
- 只改本地介绍文档，不提交、不上传。
- 正式发布只打包完整线；`🟡` 不混进 Release。
- push 失败先检查代理/TUN，不要无限重试。

## 7. 一句话

**1.20.4 已经穿完；下一步把同一套复制到 1.20.6，仍然只有真实客户端 + 过滤回包都过了才配叫 ✅。**
