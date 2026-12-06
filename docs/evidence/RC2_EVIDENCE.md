# rc.2 验收证据

- GUI / Stack 方向：16/16，逐版本日志与截图见下方。
- 持久化（真实停服重启）：22/22，见 `./RC2_PERSISTENCE.md`。

## NeoForge 1.20.1（Forge-compatible 1.20.1 测试模块）

```text
[AUTOSHOT] created=8
[AUTOSHOT] screen_opened=1
[AUTOSHOT] stackmode_sent=source
[CHAT] stackmode=SOURCE
[AUTOSHOT] gui-status saved=2026-12-05_23.01.30.png
```

证据：真实客户端 quickPlay 单世界，打开 EndpointScreen，点击 Stack:src，服务端回包 stackmode=SOURCE，截图 3 张。

## NeoForge 1.20.4

```text
[TopolibGui1204] command_sent
[CHAT] test node at 2 101 8
[TopolibGui1204] stackmode_button=source
[TopolibGui1204] stack_click_sent=source
[CHAT] stackmode=SOURCE
[TopolibGui1204] state=State[pos=BlockPos{x=2, y=101, z=8}, typeId=bandybus_topolib_test:ui,
  network=-1, buffer=0, capacity=10000, links=0, stackDirection=SOURCE, filter=FilterData[...]]
[TopolibGui1204] screenshot: Saved screenshot as 2026-12-06_00.49.38.png
[TopolibGui1204] chat_screenshot: Saved screenshot as 2026-12-06_00.49.40.png
```

证据：独立 NeoForge `20.4.253` 服务端（`127.0.0.1:25566`）+ 真实客户端
quickPlayMultiplayer。`/topolib test` 在玩家脚下登记节点并打开
`TopolibEndpointScreen`；真实点击 `Stack: src` 按钮发出
`/topolib stackmode source`；服务端回 `stackmode=SOURCE` 并主动推回带
`stackDirection=SOURCE` 的 `State`；GUI 显示「方向: SOURCE」，收起界面后聊天栏
回包入镜。

截图：

- `docs/gui-stack-1.20.4-neoforge.png`
- `docs/chat-stack-1.20.4-neoforge.png`

## NeoForge 1.20.6

```text
[TopolibGui1206] command_sent
[CHAT] test node at -64 70 99
[TopolibGui1206] stackmode_button=source
[TopolibGui1206] stack_click_sent=source
[CHAT] stackmode=SOURCE
[TopolibGui1206] state=State[pos=BlockPos{x=-64, y=70, z=99}, typeId=bandybus_topolib_test:ui,
  network=-1, buffer=0, capacity=10000, links=0, stackDirection=SOURCE, filter=FilterData[...]]
[TopolibGui1206] screenshot: Saved screenshot as 2026-12-06_00.59.07.png
[TopolibGui1206] chat_screenshot: Saved screenshot as 2026-12-06_00.59.09.png
```

证据：独立 NeoForge `20.6.144` 服务端（`127.0.0.1:25567`）+ 真实客户端
quickPlayMultiplayer；payload 走 20.6 的 `StreamCodec`。点击 `Stack: src` 后服务端回
`stackmode=SOURCE` 并推回 `stackDirection=SOURCE`，GUI 显示「方向: SOURCE」。

截图：

- `docs/gui-stack-1.20.6-neoforge.png`
- `docs/chat-stack-1.20.6-neoforge.png`

## NeoForge 1.21.4

```text
[TopolibGui1214] command_sent
[CHAT] test node at -171 71 101
[TopolibGui1214] stackmode_button=source
[TopolibGui1214] stack_click_sent=source
[CHAT] stackmode=SOURCE
[TopolibGui1214] state=State[pos=BlockPos{x=-171, y=71, z=101}, typeId=bandybus_topolib_test:ui,
  network=-1, buffer=0, capacity=10000, links=0, stackDirection=SOURCE, filter=FilterData[...]]
[TopolibGui1214] screenshot: Saved screenshot as 2026-12-06_01.02.40.png
[TopolibGui1214] chat_screenshot: Saved screenshot as 2026-12-06_01.02.42.png
```

证据：独立 NeoForge `21.4.161` 服务端（`127.0.0.1:25568`）+ 真实客户端
quickPlayMultiplayer。点击 `Stack: src` 后服务端回 `stackmode=SOURCE` 并推回
`stackDirection=SOURCE`，GUI 显示「方向: SOURCE」。

截图：

- `docs/gui-stack-1.21.4-neoforge.png`
- `docs/chat-stack-1.21.4-neoforge.png`

## NeoForge 1.21.8

```text
[TopolibGui1218] command_sent
[CHAT] test node at 150 64 189
[TopolibGui1218] stackmode_button=source
[TopolibGui1218] stack_click_sent=source
[CHAT] stackmode=SOURCE
[TopolibGui1218] state=State[pos=BlockPos{x=150, y=64, z=189}, typeId=bandybus_topolib_test:ui,
  network=-1, buffer=0, capacity=10000, links=0, stackDirection=SOURCE, filter=FilterData[...]]
[TopolibGui1218] screenshot: Saved screenshot as 2026-12-06_01.06.28.png
[TopolibGui1218] chat_screenshot: Saved screenshot as 2026-12-06_01.06.30.png
```

证据：独立 NeoForge `21.8.57` 服务端（`127.0.0.1:25569`）+ 真实客户端
quickPlayMultiplayer。点击 `Stack: src` 后服务端回 `stackmode=SOURCE` 并推回
`stackDirection=SOURCE`，GUI 显示「方向: SOURCE」。

截图：

- `docs/gui-stack-1.21.8-neoforge.png`
- `docs/chat-stack-1.21.8-neoforge.png`

## NeoForge 1.21.11

```text
[TopolibGui12111] command_sent
[CHAT] test node at 1 88 -6
[TopolibGui12111] stackmode_button=source
[TopolibGui12111] stack_click_sent=source
[CHAT] stackmode=SOURCE
[TopolibGui12111] state=State[pos=BlockPos{x=1, y=88, z=-6}, typeId=bandybus_topolib_test:ui,
  network=-1, buffer=0, capacity=10000, links=0, stackDirection=SOURCE, filter=FilterData[...]]
[TopolibGui12111] screenshot: Saved screenshot as 2026-12-06_01.10.44.png
[TopolibGui12111] chat_screenshot: Saved screenshot as 2026-12-06_01.10.46.png
```

证据：独立 NeoForge `21.11.48` 服务端（`127.0.0.1:25570`）+ 真实客户端
quickPlayMultiplayer。点击 `Stack: src` 后服务端回 `stackmode=SOURCE` 并推回
`stackDirection=SOURCE`，GUI 显示「方向: SOURCE」。

截图：

- `docs/gui-stack-1.21.11-neoforge.png`
- `docs/chat-stack-1.21.11-neoforge.png`

## NeoForge 26.1.2

```text
[TopolibGui2612] command_sent
[CHAT] test node at -58 67 35
[TopolibGui2612] stackmode_button=source
[TopolibGui2612] stack_click_sent=source
[CHAT] stackmode=SOURCE
[TopolibGui2612] state=State[pos=BlockPos{x=-58, y=67, z=35}, typeId=bandybus_topolib_test:ui,
  network=-1, buffer=0, capacity=10000, links=0, stackDirection=SOURCE, filter=FilterData[...]]
[TopolibGui2612] screenshot: Saved screenshot as 2026-12-06_01.14.26.png
[TopolibGui2612] chat_screenshot: Saved screenshot as 2026-12-06_01.14.28.png
```

证据：独立 NeoForge `26.1.2.115` 服务端（`127.0.0.1:25571`）+ 真实客户端
quickPlayMultiplayer。点击 `Stack: src` 后服务端回 `stackmode=SOURCE` 并推回
`stackDirection=SOURCE`，GUI 显示「方向: SOURCE」。

截图：

- `docs/gui-stack-26.1.2-neoforge.png`
- `docs/chat-stack-26.1.2-neoforge.png`

## NeoForge 26.2

```text
[TopolibGui262] command_sent
[CHAT] test node at -4 72 -2
[TopolibGui262] stackmode_button=source
[TopolibGui262] stack_click_sent=source
[CHAT] stackmode=SOURCE
[TopolibGui262] state=State[pos=BlockPos{x=-4, y=72, z=-2}, typeId=bandybus_topolib_test:ui,
  network=-1, buffer=0, capacity=10000, links=0, stackDirection=SOURCE, filter=FilterData[...]]
[TopolibGui262] screenshot: Saved screenshot as 2026-12-06_01.18.12.png
[TopolibGui262] chat_screenshot: Saved screenshot as 2026-12-06_01.18.14.png
```

证据：独立 NeoForge `26.2.0.95` 服务端（`127.0.0.1:25572`）+ 真实客户端
quickPlayMultiplayer。点击 `Stack: src` 后服务端回 `stackmode=SOURCE` 并推回
`stackDirection=SOURCE`，GUI 显示「方向: SOURCE」。26.2 删除
`Minecraft#getMainRenderTarget`，截图改走 `gameRenderer.mainRenderTarget()` 后恢复，
不再跳过自动截图。

截图：

- `docs/gui-stack-26.2-neoforge.png`
- `docs/chat-stack-26.2-neoforge.png`

## NeoForge 26.3

```text
[TopolibGui263] command_sent
[CHAT] test node at -3 93 -10
[TopolibGui263] stackmode_button=source
[TopolibGui263] stack_click_sent=source
[CHAT] stackmode=SOURCE
[TopolibGui263] state=State[pos=BlockPos{x=-3, y=93, z=-10}, typeId=bandybus_topolib_test:ui,
  network=-1, buffer=0, capacity=10000, links=0, stackDirection=SOURCE, filter=FilterData[...]]
[TopolibGui263] screenshot: Saved screenshot as 2026-12-06_01.23.16.png
[TopolibGui263] chat_screenshot: Saved screenshot as 2026-12-06_01.23.18.png
```

证据：独立 NeoForge `26.3.0.119` 服务端（`127.0.0.1:25573`）+ 真实客户端
quickPlayMultiplayer。点击 `Stack: src` 后服务端回 `stackmode=SOURCE` 并推回
`stackDirection=SOURCE`，GUI 显示「方向: SOURCE」。26.3 把鼠标左键常量改成 1，
自动点击必须用 `InputConstants.MOUSE_BUTTON_LEFT`，写死 0 会点不动按钮。

截图：

- `docs/gui-stack-26.3-neoforge.png`
- `docs/chat-stack-26.3-neoforge.png`

## Forge 1.19.2

```text
[TopolibGuiForge1192] connect_started
[TopolibGuiForge1192] stackmode_button=source
[TopolibGuiForge1192] stack_click_sent=source
[CHAT] stackmode=SOURCE
[TopolibGuiForge1192] state=State[pos=BlockPos{x=1, y=63, z=38},
  typeId=bandybus_topolib_test:source, network=6, buffer=0, capacity=10000, links=1,
  stackDirection=SOURCE, filter=FilterData[...]]
[TopolibGuiForge1192] screenshot: Saved screenshot as 2026-12-06_01.27.48.png
[TopolibGuiForge1192] chat_screenshot: Saved screenshot as 2026-12-06_01.27.50.png
```

证据：独立 Forge `1.19.2-43.5.2` 服务端（`127.0.0.1:25565`，`TOPOLIB_AUTOTEST1192=true`
在玩家登录时建节点并开界面）+ 真实客户端。真实点击 `Stack: src` 按钮，经手写的
`ServerboundChatCommandPacket` 发出 `/topolib stackmode source`；服务端回
`stackmode=SOURCE` 并推回 `stackDirection=SOURCE`，GUI 显示「方向: SOURCE」。

截图：

- `docs/gui-stack-1.19.2-forge.png`
- `docs/chat-stack-1.19.2-forge.png`

## Forge 1.18.2

```text
[TopolibGuiForge1182] connect_started
[TopolibGuiForge1182] stackmode_button=source
[TopolibGuiForge1182] stack_click_sent=source
[CHAT] stackmode=SOURCE
[TopolibGuiForge1182] state=State[pos=BlockPos{x=-38, y=64, z=-54},
  typeId=bandybus_topolib_test:source, network=6, buffer=0, capacity=10000, links=1,
  stackDirection=SOURCE, filter=FilterData[...]]
[TopolibGuiForge1182] screenshot: Saved screenshot as 2026-12-06_01.32.07.png
[TopolibGuiForge1182] chat_screenshot: Saved screenshot as 2026-12-06_01.32.09.png
```

证据：独立 Forge `1.18.2-40.3.12` 服务端（`127.0.0.1:25565`，`TOPOLIB_AUTOTEST1182=true`
在玩家登录时建节点并开界面）+ 真实客户端。真实点击 `Stack: src` 按钮，经
`player.chat("/topolib stackmode source")` 走命令；服务端回 `stackmode=SOURCE` 并推回
`stackDirection=SOURCE`，GUI 显示「方向: SOURCE」。

截图：

- `docs/gui-stack-1.18.2-forge.png`
- `docs/chat-stack-1.18.2-forge.png`

## Forge 1.16.5

```text
[TopolibGui1165] connect_started
[TopolibGui1165] command_sent
[CHAT] test node at 229 64 138
[TopolibGui1165] stackmode_button=source
[TopolibGui1165] stack_click_sent=source
[CHAT] stackmode=SOURCE
[TopolibGui1165] state=type=bandybus_topolib_test:source stackDirection=SOURCE buffer=0/10000
[TopolibGui1165] screenshot: Saved screenshot as 2026-12-06_01.39.09.png
[TopolibGui1165] chat_screenshot: Saved screenshot as 2026-12-06_01.39.11.png
```

证据：独立 Forge `1.16.5-36.2.42` 服务端（`127.0.0.1:25565`，Java 8，
`online-mode=false`）+ 真实客户端。点击 `Stack: src` 后经
`CChatMessagePacket("/topolib stackmode source")` 走命令；服务端回
`stackmode=SOURCE` 并推回 `stackDirection=SOURCE`，GUI 显示「方向: SOURCE」。

截图：

- `docs/gui-stack-1.16.5-forge.png`
- `docs/chat-stack-1.16.5-forge.png`

## Forge 1.12.2

```text
[GUI1122] connect_started
[GUI1122] test_command_sent
[CHAT] [topolib] 已创建自测节点 -12 64 242；正在打开界面
[GUI1122] stackmode_button=source
[GUI1122] stack_click_sent=source
[CHAT] [topolib] stackmode=SOURCE
[GUI1122] state=type=bandybus_topolib_test:source stackDirection=SOURCE
[GUI1122] screenshot_saved
[GUI1122] screen_closed
[GUI1122] chat_screenshot_saved
[GUI1122] DONE
```

证据：独立 Forge `1.12.2-14.23.5.2860` 服务端（`127.0.0.1:25565`，Java 8，
`online-mode=false`，`-Dtopolib.autotest1122=true` 在登录时给玩家 op）+ 真实客户端。
客户端发 `/topolib test` 打开界面，真实点击 `Stack: src` 经聊天命令
`/topolib stackmode source`；服务端回 `stackmode=SOURCE` 并推回
`stackDirection=SOURCE`，GUI 显示「方向: SOURCE」。

截图：

- `docs/gui-stack-1.12.2-forge.png`
- `docs/chat-stack-1.12.2-forge.png`

## Fabric 1.18.2

```text
[AUTOSHOT] test_command_sent
[CHAT] test node at -10 76 -5
[AUTOSHOT] stack_click_sent
[CHAT] stackmode=SOURCE
[AUTOSHOT] screenshot 2026-12-05_23.13.54.png
```


## Fabric 1.19.2

```text
[AUTOSHOT] test_command_sent
[CHAT] test node at 9 72 39
[AUTOSHOT] stack_click_sent
[CHAT] stackmode=SOURCE
[AUTOSHOT] screenshot 2026-12-05_23.36.49.png
```


## Fabric 1.16.5（独立 JDK17 构建）

```text
[CHAT] test node: BlockPos{x=44, y=67, z=-198}
stack_click_sent
[CHAT] stackmode=SOURCE
[GUI1165] screenshot_saved 2026-12-06_00.33.09.png
```

