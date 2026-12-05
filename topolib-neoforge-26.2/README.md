# Topolib NeoForge 26.2

NeoForge 26.2 服务端 + 真实客户端界面线。

```text
Minecraft 26.2
NeoForge 26.2.0.95
Java 25
```

构建：

```powershell
$env:JAVA_HOME="D:\Java\jdk-21"
.\..\gradlew.bat :topolib-neoforge-26.2:build
```

服务端自测：

```powershell
$env:TOPOLIB_SELFTEST="true"
.\..\gradlew.bat :topolib-neoforge-26.2:runServer
```

产物：

```text
build/libs/BandyBus_Topolib_26.2-NeoForge-0.2.0-beta.3.jar
```

## 范围

- NeoForge 生命周期、Identifier SavedDataType、存档重载、命令、自测
- `/topolib stats`、`/topolib validate`
- `/topolib test`：在玩家脚下登记 `bandybus_topolib_test:ui` 测试节点并打开界面
- `/topolib stackmode source|sink|both`：设置玩家脚下节点的 Stack 方向
- `/topolib linkertest`：给予链接器
- 节点发现（区块/放置/拆除监听）、链接器物品
- GUI：类型/资源/维度/Owner 四组允许/禁止过滤；Stack: src / sink / both 三个方向按钮；
  状态里显示服务端推回的「方向」
- Payload 网络：`RequestState`、`State`（含 `stackDirection`）、`SetFilter`、`OpenGui`
- 真实客户端：独立服务器 + `quickPlayMultiplayer`，过滤回包与 Stack 方向回包均已验收；
  自动截图已恢复

## 客户端自动验收

服务器（不跑 selftest，保持运行）：

```powershell
.\..\gradlew.bat :topolib-neoforge-26.2:runServer
```

客户端：

```powershell
$env:TOPOLIB_GUI262="true"
$env:TOPOLIB_QUICKPLAY="1"
.\..\gradlew.bat :topolib-neoforge-26.2:runClient
```

客户端连接 `127.0.0.1:25572`，发送 `/topolib test`、`/topolib linkertest`，
真实点击 `Stack: src`，等 `stackmode=SOURCE` 回包后拍 GUI 和聊天两张图。

截图：`docs/gui-stack-26.2-neoforge.png`、`docs/chat-stack-26.2-neoforge.png`。

## 注意

1. Gradle 可以用 JDK 21 启动，但编译 toolchain 必须是 Java 25；游戏运行也是 Java 25。
2. 26.2 删掉了 `Minecraft.screen` / `setScreen` / `getMainRenderTarget`：
   - 当前界面：`minecraft.gui.screen()`
   - 关界面：`minecraft.gui.setScreen(null)`
   - 截图：`Screenshot.grab(gameDirectory, minecraft.gameRenderer.mainRenderTarget(), cb)`
3. Screen 绘制入口是 `extractRenderState(GuiGraphicsExtractor, ...)`，文字用 `graphics.text(...)`。
4. `Screen.mouseClicked` 是 `(MouseButtonEvent, boolean)`。
