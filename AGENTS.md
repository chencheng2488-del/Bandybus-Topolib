# AGENTS.md — Topolib 交接与下一步

> 这是给下一次会话的**第一入口**。开工前先读本文件，再读
> `VERSION_MATRIX.md`、`SELFTEST.md`。不要只看旧对话摘要。

## 0. 当前事实（2026-12-03）

- 仓库：`D:\JavaYY\InfWh Transplant\libraries\Topolib`
- 分支：`main`
- 最新提交：`9baea08 docs: 修正 26.x 版本矩阵`
- 已推送；本轮 target 范围内的 goal 已标记完成。
- 工作区还剩两个**不要提交/上传**的文件：
  - `docs/MOD_INTRO_zh_CN.md`（已修改）
  - `docs/MOD_INTRO_en.md`（未跟踪）
  这是用户要自己用的 MC百科介绍，明确要求不上传。

## 1. 先记住：不要再“铺新版本”了

上一阶段的问题不是版本少，而是**广度优先**：

```text
搭服务端骨架 → 构建/自测通过 → 开下一个版本
```

结果留下很多 `🟡`：能跑服务端，但没有 GUI/网络/链接器。

**明天禁止**：

- 不要为了“矩阵好看”再建新的 NeoForge/Forge 版本目录。
- 不要把只有服务端线的版本写成“完整支持”。
- 不要用 `JAVA_TOOL_OPTIONS` 给整个 Gradle 设代理；它会让依赖解析也走代理而失败。测试客户端只在 run JVM 参数里加 fail-fast proxy。
- 不要为了适配新版本直接改共享的 `topolib-mc-1.20.6`；先复制出目标版本专用 mc 层，避免回归其他版本。
- 不要删除用户未跟踪的介绍/脚本文件。

## 2. 当前完成度

### 完整完成

```text
Forge:  1.12.2 / 1.16.5 / 1.18.2 / 1.19.2 / 1.20.1
Fabric: 1.16.5 / 1.18.2 / 1.19.2 / 1.20.1 / 1.21.1
```

判定标准：构建 + 服务端自测 + 至少一次真实客户端/网络验证。
Fabric 1.16.5 还有真实 GUI 截图：

```text
docs/gui-filter-1.16.5-fabric.png
```

### 基本完成

```text
NeoForge 1.20.1：服务端 + 真实客户端 GUI；过滤回包/消费者未验收
NeoForge 1.21.1：既有完整线；消费者待接
```

### 服务端线（不能叫完整）

```text
Forge 1.7.10           服务端/存档/命令/自测
NeoForge 1.20.4        服务端 + /topolib 命令 + 发现（合成放置）
NeoForge 1.20.6        同上
NeoForge 1.21.4        同上
NeoForge 1.21.8        同上
NeoForge 1.21.11       同上
NeoForge 26.1.2        服务端 + 命令 + 发现（合成放置）
NeoForge 26.2          同上
NeoForge 26.3          同上
```

### 未完成

```text
Forge 1.21.1   编译通过，但 ForgeGradle runServer 不加载 classes；脚手架已删除
Forge 1.6.4    旧工具链阻塞；RFG 不支持 1.6.4，旧 ForgeGradle 依赖死链
```

## 3. 明天第一件事

**不要先开 26.x，也不要先修 Forge 1.21.1。**
先二选一，做穿一个：

### 推荐：把 NeoForge 1.20.4 做成完整线

现状：

```text
topolib-neoforge-1.20.4
  服务端生命周期 / 存档 / 重载
  /topolib stats / validate
  NodeBindings / NodeDiscovery（合成放置通过）
  还没有 GUI/网络/链接器/过滤回包
```

目标：

- 从 `topolib-forge-1.20.1` 的 `client/`、`net/`、`menu/`、`item/` 移植
- 注意 NeoForge 20.4 使用 `net.neoforged` 包，不是 `net.minecraftforge`
  - `net.neoforged.neoforge.network`（payload/通道）
  - `net.neoforged.neoforge.client`
  - `net.neoforged.neoforge.common`
- 保留现有 `TopolibServer` 的存档/命令/自测
- 真实客户端验证：
  - 独立服务器 + 客户端连接
  - `/topolib test` 打开界面
  - 过滤字段写入并回包
  - 截图保存到 `docs/`
- 通过后才把 `VERSION_MATRIX.md` 的 1.20.4 改成 `✅`

验收命令（参考现有模块）：

```powershell
$env:JAVA_HOME="D:\Java\jdk-21"
$env:TOPOLIB_SELFTEST="true"
.\gradlew.bat :topolib-neoforge-1.20.4:runServer
```

客户端测试时，如果再次卡在 `ConnectScreen` 的 `AddressCheck`，只在客户端 run 配置里加：

```text
-Dhttp.proxyHost=127.0.0.1
-Dhttp.proxyPort=1
-Dhttps.proxyHost=127.0.0.1
-Dhttps.proxyPort=1
-Dhttp.nonProxyHosts=127.0.0.1|localhost
```

这是绕过原版服务器地址检查的网络阻塞，不是 Topolib 的修复。

### 备选：修 Forge 1.21.1 的 runServer

已知事实：

```text
ForgeGradle 6 编译成功
runServer 报：
constructed 0 mods: [], but had 1 mods specified: [bandybus_topolib]
The following classes are missing, but are reported in the mods.toml: [bandybus_topolib]
```

已经试过但**无效**：

- `source sourceSets.main`
- `mods { bandybus_topolib { source sourceSets.main } }`
- 把 mc 层切到 1.20.6

下一步诊断顺序：

1. 用 `runServer --info` 确认 `-Dfml.modFolders` 是否包含 `build/classes/java/main`
2. 对比 ForgeGradle 6 官方 run 配置，确认 `mods` 块位置/语法
3. 若 source 模式仍不加载 classes，改为构建 jar 后放进 `run/mods` 做一次纯 jar 验证
4. 仍不行就停，不要在这一个版本上耗尽整个会话

## 4. 第二件事（1.20.4 完成后）

把同一套 GUI/网络移植到 **1.20.6**。
两个版本的 `SavedData` 已分别适配，不要混用 mc 层。

然后按顺序：

```text
1.21.4 -> 1.21.8 -> 1.21.11
26.1.2 -> 26.2 -> 26.3
```

每次只复制经过验证的实现；不要重写。

## 5. 不要忘记的硬约束

- 先 `preflight` / 读文件，再改代码；不要凭记忆猜 API。
- 每次 API 变化都要**编译 + 自测 + 真实运行**，失败照实记录。
- 任何“通过”必须有日志/截图/产物，不接受“应该可以”。
- 只改本地介绍文档，不提交、不上传。
- 发布前只打包完整线；`🟡` 不要混进正式 Release。
- 如果 push 失败，先检查本机代理/TUN；不要反复硬重试到超时。

## 6. 有用的文件

```text
VERSION_MATRIX.md       逐版本真实状态
SELFTEST.md             各版本自测命令与日志
ADAPTERS.md             适配器矩阵
USAGE.md / API.md       接入文档
docs/gui-filter-*.png   真实客户端截图
topolib-fabric-1.16.5/  刚补完的 Fabric 1.16.5
topolib-neoforge-1.20.4/ 下一个要补完整的 NeoForge
```

## 7. 一句话

**停止扩版本，先把 1.20.4 做完整；只有真实客户端和过滤回包都过了，才配叫 ✅。**
