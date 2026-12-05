# Topolib NeoForge 1.21.11

NeoForge 1.21.11 服务端 + 真实客户端界面线。

```text
Minecraft 1.21.11
NeoForge 21.11.48
Java 21
```

构建：

```powershell
$env:JAVA_HOME="D:\Java\jdk-21"
.\..\gradlew.bat :topolib-neoforge-1.21.11:build
```

服务端自测：

```powershell
$env:TOPOLIB_SELFTEST="true"
.\..\gradlew.bat :topolib-neoforge-1.21.11:runServer
```

产物：

```text
build/libs/BandyBus_Topolib_1.21.11-NeoForge-0.2.0-beta.3.jar
```

## 范围

- NeoForge 生命周期、Codec SavedData、存档重载、命令、自测
- `/topolib stats`、`/topolib validate`
- `/topolib test`：在玩家脚下登记 `bandybus_topolib_test:ui` 测试节点并打开界面
- `/topolib stackmode source|sink|both`：设置玩家脚下节点的 Stack 方向
- `/topolib linkertest`：给予链接器
- 节点发现（区块/放置/拆除监听）、链接器物品
- GUI：类型/资源/维度/Owner 四组允许/禁止过滤；Stack: src / sink / both 三个方向按钮；
  状态里显示服务端推回的「方向」
- Payload 网络：`RequestState`、`State`（含 `stackDirection`）、`SetFilter`、`OpenGui`
- 真实客户端：独立服务器 + `quickPlayMultiplayer`，过滤回包与 Stack 方向回包均已验收

## 客户端自动验收

服务器（不跑 selftest，保持运行）：

```powershell
.\..\gradlew.bat :topolib-neoforge-1.21.11:runServer
```

客户端：

```powershell
$env:TOPOLIB_GUI12111="true"
$env:TOPOLIB_QUICKPLAY="1"
.\..\gradlew.bat :topolib-neoforge-1.21.11:runClient
```

客户端连接 `127.0.0.1:25570`，发送 `/topolib test`、`/topolib linkertest`，
真实点击 `Stack: src`，等 `stackmode=SOURCE` 回包后拍 GUI 和聊天两张图。

截图：`docs/gui-stack-1.21.11-neoforge.png`、`docs/chat-stack-1.21.11-neoforge.png`
（过滤回包旧证据：`docs/gui-filter-1.21.11-neoforge.png`）。

## 注意

1. `mc-1.21.11` 用 `Identifier`（不是 `ResourceLocation`）、`ResourceKey.identifier()`。
2. 1.21.9+ 的 `Screen.mouseClicked` 是 `(MouseButtonEvent, boolean)`；自动点击用
   `new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0))`。
3. 出生点所在区块不会再自动保持加载；自测先显式加载区块再注册节点。
