# Topolib NeoForge 1.20.6

NeoForge 1.20.6 完整服务端 + 客户端界面线。

```text
Minecraft 1.20.6
NeoForge 20.6.144
Java 21
```

构建：

```powershell
$env:JAVA_HOME="D:\Java\jdk-21"
.\..\gradlew.bat :topolib-neoforge-1.20.6:build
```

服务端自测：

```powershell
$env:TOPOLIB_SELFTEST="true"
.\..\gradlew.bat :topolib-neoforge-1.20.6:runServer
```

产物：

```text
build/libs/BandyBus_Topolib_1.20.6-NeoForge-0.2.0-beta.3.jar
```

## 范围

- NeoForge 生命周期、Provider 版 `SavedData`、存档、重载、自测
- `/topolib stats`、`/topolib validate`
- `/topolib test`：在玩家脚下登记 `bandybus_topolib_test:ui` 测试节点并打开界面
- `/topolib stackmode source|sink|both`：设置玩家脚下节点的 Stack 方向
- `/topolib linkertest`：给予链接器
- 节点发现（区块/放置/拆除监听）
- 链接器物品
- GUI：类型/资源/维度/Owner 四组允许/禁止过滤；Stack: src / sink / both 三个方向按钮；
  状态里显示服务端推回的「方向」
- Payload 网络：`RequestState`、`State`（含 `stackDirection`）、`SetFilter`、`OpenGui`
- 真实客户端已连接独立服务器完成过滤回包；rc.2 起点击 Stack 按钮后收到
  `stackmode=SOURCE` 聊天回包与 `stackDirection=SOURCE` 的 `State`

## 客户端自动验收

服务器（不跑 selftest，保持运行）：

```powershell
.\..\gradlew.bat :topolib-neoforge-1.20.6:runServer
```

客户端：

```powershell
$env:TOPOLIB_GUI1206="true"
$env:TOPOLIB_QUICKPLAY="1"
.\..\gradlew.bat :topolib-neoforge-1.20.6:runClient
```

客户端连接 `127.0.0.1:25567`，发送 `/topolib test`、`/topolib linkertest`，
真实点击 `Stack: src`，等 `stackmode=SOURCE` 回包后拍 GUI 和聊天两张图。

## 快速进入的引导界面

1.20.5+ 在首次快速进入时可能先弹 `AccessibilityOnboardingScreen`
（讲述者/无障碍设置）。测试客户端检测到该界面时会自动：

```text
options.onboardAccessibility = false
options.save()
screen.onClose()
```

然后继续 quickplay，不需要人工点击。日志里会看到 `onboarding_dismissed`。

截图：`docs/gui-stack-1.20.6-neoforge.png`、`docs/chat-stack-1.20.6-neoforge.png`
（过滤回包旧证据：`docs/gui-filter-1.20.6-neoforge.png`）。

## 注意

1. 元数据文件名是 `META-INF/neoforge.mods.toml`。
2. 1.20.6 已进入 DataComponents 时代，`ContainerStorageView` 使用 `isSameItemSameComponents`。
3. Payload 注册和 `StreamCodec` 已按 20.6 API 编译通过；不要套 1.20.4 的 `write/id` 写法。
4. 链接器物品已注册并通过 `linker_item` 自测；真实鼠标右键两次连接仍未单独验收。
