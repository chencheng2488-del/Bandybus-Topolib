# AGENTS.md — Topolib 交接与下一步

> 下一次会话先读本文件，再读 `VERSION_MATRIX.md`、`SELFTEST.md`。
> 不要只看旧对话摘要。

## 0. 当前事实（2026-12-04）

- 仓库：`D:\JavaYY\InfWh Transplant\libraries\Topolib`
- 分支：`main`
- 最新提交：以 `git log -1` 为准
- 1.20.4 / 1.20.6 的 GUI、网络、链接器、过滤回包已完成真实客户端验证。
- 快速进入时弹出的讲述者/无障碍引导已由客户端测试自动跳过。
- 不要提交/上传：
  - `docs/MOD_INTRO_zh_CN.md`（已修改）
  - `docs/MOD_INTRO_en.md`（未跟踪）

## 1. 原则

不要再“广度优先”铺新版本。先把一个版本做穿，再复制到同代。

禁止：

- 为了矩阵好看新建版本目录
- 把服务端线写成“完整支持”
- 用 `JAVA_TOOL_OPTIONS` 给整个 Gradle 设代理
- 直接改共享 `topolib-mc-1.20.6` 适配新版本
- 删除用户未跟踪的介绍/脚本

需要下载时，只在 Gradle 命令上加：

```text
-Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=7890
-Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=7890
```

## 2. 当前完成度

完整完成（构建 + 服务端自测 + 真实客户端/网络验证）：

```text
Forge:    1.12.2 / 1.16.5 / 1.18.2 / 1.19.2 / 1.20.1
Fabric:   1.16.5 / 1.18.2 / 1.19.2 / 1.20.1 / 1.21.1
NeoForge: 1.20.4 / 1.20.6
```

证据：

```text
docs/gui-filter-1.20.4-neoforge.png
docs/gui-filter-1.20.6-neoforge.png
SELFTEST.md -> 1.20.4 / 1.20.6
```

1.20.6 的客户端日志确认：

```text
onboarding_dismissed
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

服务端线：

```text
Forge 1.7.10
NeoForge 1.21.4 / 1.21.8 / 1.21.11 / 26.1.2 / 26.2 / 26.3
```

未完成：

```text
Forge 1.21.1   编译通过但 runServer 不加载 classes；脚手架已删除
Forge 1.6.4    旧工具链阻塞
```

## 3. 下一件事：1.21.4 移植

目标：把 1.20.6 已验证的 client/net/item 线复制到
`topolib-neoforge-1.21.4`。

可直接复用：

```text
topolib-neoforge-1.20.6/src/main/java/com/bandybus/topolib/neoforge1206/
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

1.21.4 注意：

- 已有 `mc-1.21.4` 层，不要改用 1.20.6 层
- 元数据 `META-INF/neoforge.mods.toml`
- `ResourceLocation` 仍是 1.21.4 形态；`Identifier` 是 1.21.11 才切换
- payload / `StreamCodec` 与 20.6 接近，先编译再按报错改
- 客户端事件用 `ClientTickEvent.Post`
- 快速进入的 onboarding 自动跳过代码要一起复制

验收：

1. 服务端 `TOPOLIB_SELFTEST=true`，`failures=0`
2. 离线 GUI 截图
3. 独立服务器 + `quickPlayMultiplayer` 真实连接
4. `/topolib test` 打开界面
5. 写入过滤并回包 `denyTypes=...`
6. 截图 `docs/gui-filter-1.21.4-neoforge.png`
7. 通过后才把矩阵改成 `✅`

端口建议：

```text
1.21.4 -> 25568
1.21.8 -> 25569
1.21.11 -> 25570
26.x -> 25571+
```

客户端 run 配置：

```groovy
client {
    client()
    systemProperty 'topolib.gui1214', System.getenv('TOPOLIB_GUI1214') ?: 'false'
    def quick = System.getenv('TOPOLIB_QUICKPLAY')
    systemProperty 'topolib.quickplay', quick ? 'true' : 'false'
    if (quick) programArguments.addAll('--quickPlayMultiplayer', '127.0.0.1:25568')
    if (System.getenv('TOPOLIB_GUI1214')) {
        jvmArguments.addAll('-Dhttp.proxyHost=127.0.0.1', '-Dhttp.proxyPort=1',
                '-Dhttps.proxyHost=127.0.0.1', '-Dhttps.proxyPort=1',
                '-Dhttp.nonProxyHosts=127.0.0.1|localhost')
    }
}
```

## 4. 快速进入的引导界面

1.20.5+ 首次快速进入可能先弹 `AccessibilityOnboardingScreen`。
已验证的处理：

```text
options.onboardAccessibility = false
options.save()
screen.onClose()
```

必须在 `onTick` 里检测并调用 `onClose()`，不要只 `setScreen(null)`；
后者会丢掉 quickplay 的后续 runnable。日志关键字：

```text
onboarding_dismissed
```

复制到 1.21.4/1.21.8/1.21.11 时保留这段。

## 5. 可选：Forge 1.21.1 诊断

已知：

```text
constructed 0 mods: [], but had 1 mods specified: [bandybus_topolib]
The following classes are missing, but are reported in the mods.toml: [bandybus_topolib]
```

已试无效：`source sourceSets.main`、`mods {}`、切 mc 层。

下一步：

1. `runServer --info` 查 `-Dfml.modFolders` 是否含 `build/classes/java/main`
2. 对比 ForgeGradle 6 官方 run 配置
3. 构建 jar 放进 `run/mods` 做纯 jar 验证
4. 仍不行就停

## 6. 硬约束

- 先读文件，再改代码；不凭记忆猜 API。
- 每次改动：编译 + 自测 + 真实运行。
- 失败照实记录；没有日志/截图不算通过。
- 只改本地介绍文档，不提交、不上传。
- 正式发布只打包完整线。
- push 失败先查代理/TUN，不要无限重试。

## 7. 一句话

**1.20.4/1.20.6 已穿完；下一步 1.21.4，复制已验证实现，incl. onboarding 自动跳过。**
