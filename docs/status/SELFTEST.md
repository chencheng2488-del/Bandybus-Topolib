# Topolib 游戏内自测

> 运行载体：`topolib-test` · Forge 1.20.1 · 无头服务器
> 命令：`./gradlew :topolib-test-1.20.1:runServer --offline`
> 结果：2026-11-29，`failures=0`，`DONE`

> rc.2 持久化验收（2026-12-06）：22 个版本全部做了“自测写节点 -> 停服 ->
> 重启读档”，启动日志 `Topolib loaded N nodes from save`，N >= 2。
> 逐版本结果与命令见 `../evidence/RC2_PERSISTENCE.md`。

## 覆盖内容

| 场景 | 断言 |
|---|---|
| 服务器就绪 | `TopolibServer.isReady=true` |
| 节点注册 | 源/汇登记，节点数正确 |
| 连接与结算 | 源内容进入汇节点缓冲，源清空 |
| 自动扫描 | 扫描建边、排除表记录/生效/重置 |
| 存档往返 | 真实 `TopolibSavedData` 保存后重载，节点数不变 |
| 边属性 | 容量 30、损耗 10%：缓冲 27 + 损耗 3 = 30 |
| 物品适配 | `IItemHandler → ResourceStorage` 容量/插入/提取/过滤 |
| 事件 API | 真实服务器里收到注册/连接/网络/结算事件 |
| 过滤器 | `denyType` 让 connect 返回 `FILTERED`，清空后恢复 |
| 批量连接 | `batch` 内 connect，批末建立网络 |
| 加载器配置 | 配置容量 10000 进入核心参数 |

## 运行输出（节选）

```text
[SELFTEST] ready=true
[SELFTEST] sink_buffer=100   [OK]
[SELFTEST] scanned=1   [OK]
[SELFTEST] reload=true   [OK]
[SELFTEST] edge_buffer=27   [OK]
[SELFTEST] edge_capacity=30   [OK]
[SELFTEST] event_registered=2   [OK]
[SELFTEST] event_links=1   [OK]
[SELFTEST] event_networks=1   [OK]
[SELFTEST] event_settlements=1   [OK]
[SELFTEST] filter_denied=FILTERED   [OK]
[SELFTEST] filter_cleared=OK   [OK]
[SELFTEST] batch_connect=OK   [OK]
[SELFTEST] batch_linked=true   [OK]
[SELFTEST] failures=0
[SELFTEST] DONE
```

## GUI 截图

自动截图：`./gradlew :topolib-test-1.20.1:runClient --offline`（系统属性 `topolib.autoshot=true`）。

过滤页（自动打开并截图）：

![Topolib 过滤页](../gui-filter.png)

运行状态页：

![Topolib 状态页](../gui-status.png)

截图只能证明版面/控件存在；输入、点击、保存后重启仍需玩家验收。

## 1.7.10 Forge

```text
cd topolib-forge-1.7.10
$env:TOPOLIB_SELFTEST="true"
gradle --no-daemon runServer
```

实测 2026-12-04，RetroFuturaGradle 2.0.6 + Gradle 9.2 + JDK 8 运行、Java 25 驱动 RFG：

```text
[SELFTEST1710] server_started
[SELFTEST1710] register_source   [OK]
[SELFTEST1710] register_sink     [OK]
[SELFTEST1710] connect           [OK]
[SELFTEST1710] nodes=2           [OK]
[SELFTEST1710] discovery_place   [OK]
[SELFTEST1710] linker_item       [OK]
[SELFTEST1710] failures=0
[SELFTEST1710] DONE
```

真实客户端（2026-12-04）用：

```text
gradle --no-daemon runServer                 # 保持运行，TOPOLIB_KEEPSERVER=true
gradle --no-daemon runClient --mcArgs=--server --mcArgs=127.0.0.1 --mcArgs=--port --mcArgs=25565
```

客户端日志：

```text
command_sent
[CHAT] [topolib] 已打开 -559 64 11
filter_sent
screenshot_saved
```

![Forge 1.7.10 真实客户端过滤回包](../gui-filter-1.7.10-forge.png)

产物：

```text
BandyBus_Topolib_1.7.10-Forge-0.2.0-beta.3.jar
229230 bytes
```

链接器真实鼠标（2026-12-06）：

```text
client: link_positions -559 97 8 / -557 97 8
client: click -559 97 8
client: linker_click_a
client: click -557 97 8
client: linker_click_b
server: [SELFTEST1710] linker minecraft:overworld@-559,97,8 -> minecraft:overworld@-557,97,8 result=OK
```

服务端 `linkertest` 登记两个节点并把坐标通过 `LinkTestMessage` 发给客户端，
客户端用 `PlayerControllerMP.onPlayerRightClick` 走真实右键路径点击两次；
不再依赖两端各自对玩家坐标取整。

![Forge 1.7.10 链接器真实鼠标](../gui-linker-1.7.10-forge.png)

边界：发现自测走的是直接调用 `handlePlace`，不是玩家真实放置事件。
发现自测走的是直接调用 `handlePlace`，不是玩家真实放置事件。

## 1.12.2 适配器

```text
cd topolib-forge-1.12.2
./gradlew.bat runServer
```

2026-11-29 实测：

```text
[SELFTEST1122] nbt_*                 [OK]
[SELFTEST1122] topology_load         [OK]
[SELFTEST1122] world_loaded          [OK]
[SELFTEST1122] transfer_connect      [OK]
[SELFTEST1122] transfer_source_empty [OK]
[SELFTEST1122] transfer_sink_buffer  [OK]
[SELFTEST1122] failures=0
[SELFTEST1122] DONE
```

真实消费者（Botania 1.12.2 附属，`-Dtopolib.bridge.selftest=true`）：

```text
[infwhat_botania]: Topolib bridge registered: Botania mana pool consumer
[infwhat_botania]: [BRIDGE-SELFTEST] pool=BlockPos{x=194, y=62, z=242} tile=true nodes=3 storage=0/1000000
```

这条验证了：

- 真实 Botania `TilePool` 被放置；
- Topolib 立即登记节点；
- `storageAt` 返回真实容器，容量来自 `TilePool`；
- 没有把 Botania 公共 API 不支持的 extract 伪造成成功。

rc.2 Stack 方向（2026-12-06，独立服务器 `127.0.0.1:25565` + 真实客户端）：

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

构建/运行要点：JDK 8（`D:\Java\jdk8u504-b01`）、`--offline --no-daemon`、
`GRADLE_OPTS=-Dnet.minecraftforge.gradle.test_certs=false`；服务端
`online-mode=false` + `-Dtopolib.autotest1122=true`（登录时临时 op，命令仍要求权限 2）；
客户端 `-Dtopolib.gui1122=true`。真实点击 `Stack: src` 经
`/topolib stackmode source` 回包并推回 `stackDirection=SOURCE`。

![1.12.2 Forge Stack 方向 GUI](../gui-stack-1.12.2-forge.png)

![1.12.2 Forge stackmode 聊天回包](../chat-stack-1.12.2-forge.png)

## 1.20.1 Fabric 客户端

`	ext
TOPOLIB_GUI1201=true TOPOLIB_QUICKPLAY=testworld ./gradlew :topolib-fabric-1.20.1:runClient
`

`	ext
command_sent
[CHAT] test node at 9 97 10
filter_sent
state=... typeId=bandybus_topolib_test:source, network=3, buffer=0, capacity=10000, links=1,
          denyTypes=bandybus_topolib_test:sink
screenshot_saved
`

![1.20.1 Fabric 过滤回包](../gui-filter-1.20.1-fabric.png)

### 坏存档保护

2026-11-30 在 Fabric 1.20.1 的 `run/world/data/bandybus_topolib_topology_v1.dat`
写入非法 NBT 后启动服务端：

```text
检测到损坏的拓扑存档，已禁止读写以保护原文件
java.util.zip.ZipException: Not in GZIP format
[SELFTESTFABRIC] failures=1
```

这是**预期失败**：坏档必须在自测中报错，而不是假装成功。
关键验证是启动前后文件哈希一致：

```text
BEFORE=CB4AA8B0...
AFTER=CB4AA8B0...
UNCHANGED=True
```

恢复原文件后，普通 selftest 重新回到 `failures=0`。

## 1.16.5 Forge

```text
TOPOLIB_SELFTEST=true ./gradlew runServer
```

实测 2026-11-30：

```text
[SELFTEST1165] register_source   [OK]
[SELFTEST1165] register_sink     [OK]
[SELFTEST1165] connect           [OK]
[SELFTEST1165] sink_buffer=100   [OK]
[SELFTEST1165] source_empty=0    [OK]
[SELFTEST1165] reload            [OK]
[SELFTEST1165] nodes_after_reload=2 [OK]
[SELFTEST1165] failures=0
[SELFTEST1165] DONE
```

### 真实客户端 GUI / 网络

2026-12-02 使用独立 1.16.5 专用服务器 + 客户端自动连接：

```text
Server: Done (6.655s)! For help, type "help"
Client: Connecting to 127.0.0.1, 25565
Connected to a modded server.
command_sent
[CHAT] test node at 229 64 138
filter_sent
state=bandybus_topolib_test:source filter.deny=bandybus_topolib_test:sink buffer=0/10000
screenshot_saved
```

GUI 已实际显示 `禁止类型 = bandybus_topolib_test:sink`。

![1.16.5 Forge 过滤回包](../gui-filter-1.16.5-forge.png)

rc.2 Stack 方向（2026-12-06，独立服务器 `127.0.0.1:25565` + 真实客户端）：

```text
connect_started
command_sent
[CHAT] test node at 229 64 138
stackmode_button=source
stack_click_sent=source
[CHAT] stackmode=SOURCE
state=type=bandybus_topolib_test:source stackDirection=SOURCE buffer=0/10000
screenshot_saved
chat_screenshot_saved
```

客户端点 `Stack: src` 按钮经 `CChatMessagePacket("/topolib stackmode source")` 走命令；
服务端回包并推回 `stackDirection=SOURCE`。注意 1.16.5 的构建/运行要用 Java 8 且加
`--offline`（JDK 8 的 Forge maven 证书校验会失败）。

![1.16.5 Forge Stack 方向 GUI](../gui-stack-1.16.5-forge.png)

![1.16.5 Forge stackmode 聊天回包](../chat-stack-1.16.5-forge.png)

2026-12-02 `0.2.0-beta.1`（Topology 拆分后）在相同独立服务器上复测：

```text
command_sent
[CHAT] test node at 229 64 138
filter_sent
state=bandybus_topolib_test:source filter.deny=bandybus_topolib_test:sink
screenshot_saved
```

说明拆分后真实客户端链路未回归。


## 1.16.5 payload / GUI

SimpleChannel 的 RequestState / State / SetFilter / OpenGui 已注册；服务端自测仍为 failures=0。
真实客户端点击/回包已在独立服务器 + beta.1 构建上验证；见上一节。

## 1.18.2 Forge

```text
TOPOLIB_SELFTEST=true ./gradlew runServer
```

实测 2026-11-30：

```text
[SELFTEST1182] register_source   [OK]
[SELFTEST1182] register_sink     [OK]
[SELFTEST1182] connect           [OK]
[SELFTEST1182] sink_buffer=100   [OK]
[SELFTEST1182] source_empty=0    [OK]
[SELFTEST1182] reload            [OK]
[SELFTEST1182] nodes_after_reload=2 [OK]
[SELFTEST1182] failures=0
[SELFTEST1182] DONE
```

2026-12-02：接入节点发现、链接器、GUI/网络；独立服务器 + 客户端自动连接通过：

```text
connect_started
filter_sent
state=State[... denyTypes=bandybus_topolib_test:sink ...]
screenshot_saved
```

![1.18.2 Forge 过滤回包](../gui-filter-1.18.2-forge.png)

rc.2 Stack 方向（2026-12-06，独立服务器 `127.0.0.1:25565` + 真实客户端）：

```text
connect_started
stackmode_button=source
stack_click_sent=source
[CHAT] stackmode=SOURCE
state=State[pos=BlockPos{x=-38, y=64, z=-54}, typeId=bandybus_topolib_test:source,
  network=6, buffer=0, capacity=10000, links=1, stackDirection=SOURCE, filter=...]
screenshot_saved
chat_screenshot_saved
```

`TOPOLIB_AUTOTEST1182=true` 让服务端在玩家登录时建节点并开界面；真实点击
`Stack: src` 按钮经 `player.chat("/topolib stackmode source")` 走命令，服务端回包并
主动推回 `stackDirection=SOURCE`。

![1.18.2 Forge Stack 方向 GUI](../gui-stack-1.18.2-forge.png)

![1.18.2 Forge stackmode 聊天回包](../chat-stack-1.18.2-forge.png)

链接器真实鼠标（2026-12-06）：

```text
client: linkertest_sent
client: [CHAT] linkertest a=minecraft:overworld@-37,63,-54 b=minecraft:overworld@-35,63,-54
client: linker_click_a
client: linker_click_b
server: [SELFTEST1182] linker minecraft:overworld@-37,63,-54 -> minecraft:overworld@-35,63,-54 result=OK
```

服务端 `linkertest` 在玩家脚边登记 source/sink 并发链接器；客户端通过
`MultiPlayerGameMode.useItemOn` 走真实右键路径点击 A/B。

![1.18.2 Forge 链接器真实鼠标](../gui-linker-1.18.2-forge.png)

## 1.19.2 Forge

```text
TOPOLIB_SELFTEST=true ./gradlew runServer
```

实测 2026-11-30：

```text
[SELFTEST1192] register_source   [OK]
[SELFTEST1192] register_sink     [OK]
[SELFTEST1192] connect           [OK]
[SELFTEST1192] sink_buffer=100   [OK]
[SELFTEST1192] source_empty=0    [OK]
[SELFTEST1192] reload            [OK]
[SELFTEST1192] nodes_after_reload=2 [OK]
[SELFTEST1192] failures=0
[SELFTEST1192] DONE
```

2026-12-02：接入节点发现、链接器、GUI/网络；独立服务器 + 客户端自动连接通过：

```text
connect_started
filter_sent
state=State[... denyTypes=bandybus_topolib_test:sink ...]
screenshot_saved
```

![1.19.2 Forge 过滤回包](../gui-filter-1.19.2-forge.png)

rc.2 Stack 方向（2026-12-06，独立服务器 `127.0.0.1:25565` + 真实客户端）：

```text
connect_started
stackmode_button=source
stack_click_sent=source
[CHAT] stackmode=SOURCE
state=State[pos=BlockPos{x=1, y=63, z=38}, typeId=bandybus_topolib_test:source,
  network=6, buffer=0, capacity=10000, links=1, stackDirection=SOURCE, filter=...]
screenshot_saved
chat_screenshot_saved
```

`TOPOLIB_AUTOTEST1192=true` 让服务端在玩家登录时建节点并开界面；真实点击
`Stack: src` 按钮经手写的 `ServerboundChatCommandPacket` 走
`/topolib stackmode source`，服务端回包并主动推回 `stackDirection=SOURCE`。

![1.19.2 Forge Stack 方向 GUI](../gui-stack-1.19.2-forge.png)

![1.19.2 Forge stackmode 聊天回包](../chat-stack-1.19.2-forge.png)

链接器真实鼠标（2026-12-06）：

```text
client: linkertest_sent
client: [CHAT] linkertest a=minecraft:overworld@2,62,38 b=minecraft:overworld@4,62,38
client: linker_click_a
client: linker_click_b
server: [SELFTEST1192] linker minecraft:overworld@2,62,38 -> minecraft:overworld@4,62,38 result=OK
```

服务端 `linkertest` 在玩家脚边登记 source/sink 并发链接器；客户端通过
`MultiPlayerGameMode.useItemOn` 走真实右键路径点击 A/B。

![1.19.2 Forge 链接器真实鼠标](../gui-linker-1.19.2-forge.png)

## 1.16.5 Fabric

```text
TOPOLIB_SELFTEST=true ./gradlew runServer
```

实测 2026-12-03，Yarn `1.16.5+build.10`、Fabric Loader 0.14.24、Fabric API 0.42.0+1.16：

```text
[SELFTESTFABRIC1165] register_source   [OK]
[SELFTESTFABRIC1165] register_sink     [OK]
[SELFTESTFABRIC1165] connect           [OK]
[SELFTESTFABRIC1165] sink_buffer=100   [OK]
[SELFTESTFABRIC1165] nodes_after_settle=2 [OK]
[SELFTESTFABRIC1165] failures=0
[SELFTESTFABRIC1165] DONE
```

产物：

```text
BandyBus_Topolib_1.16.5-Fabric-0.2.0-beta.3.jar
228804 bytes
```

真实客户端已连接独立服务器，`/topolib test` 打开节点界面，写入过滤后回包 `deny=bandybus_topolib_test:ui`，截图 `docs/gui-filter-1.16.5-fabric.png`。

链接器真实鼠标（2026-12-06）：

```text
client: linkertest_sent
client: [CHAT] linkertest a=minecraft:overworld@49,66,-203 b=minecraft:overworld@51,66,-203
client: linker_click_a
client: linker_click_b
server: [SELFTESTFABRIC] linker minecraft:overworld@49,66,-203 -> minecraft:overworld@51,66,-203 result=OK
```

客户端通过 `ClientPlayerInteractionManager.interactBlock` 走真实右键路径点击 A/B。

![1.16.5 Fabric 链接器真实鼠标](../gui-linker-1.16.5-fabric.png)

## 1.18.2 Fabric

```text
TOPOLIB_SELFTEST=true ./gradlew :topolib-fabric-1.18.2:runServer
```

实测 2026-12-02（服务端线，首次加入矩阵）：

```text
[SELFTESTFABRIC] register_source   [OK]
[SELFTESTFABRIC] register_sink     [OK]
[SELFTESTFABRIC] connect           [OK]
[SELFTESTFABRIC] sink_buffer=100   [OK]
[SELFTESTFABRIC] source_empty=0    [OK]
[SELFTESTFABRIC] reload            [OK]
[SELFTESTFABRIC] nodes_after_reload=2 [OK]
[SELFTESTFABRIC] failures=0
[SELFTESTFABRIC] DONE
```

产物：

```text
BandyBus_Topolib_1.18.2-Fabric-0.2.0-beta.3.jar
```

### 真实客户端 GUI / 网络

2026-12-02 使用独立 1.18.2 Fabric 服务器 + 客户端自动连接：

```text
Connecting to 127.0.0.1, 25567
connect_started
filter_sent
state=State[pos=BlockPos{x=5, y=83, z=-1},
  typeId=bandybus_topolib_test:source, network=1, buffer=0, capacity=10000,
  links=1, filter=FilterData[allowTypes=, denyTypes=bandybus_topolib_test:sink, ...]]
screenshot_saved
```

![1.18.2 Fabric 过滤回包](../gui-filter-1.18.2-fabric.png)

链接器真实鼠标（2026-12-06）：

```text
client: linkertest_sent
client: [CHAT] linkertest a=minecraft:overworld@10,69,10 b=minecraft:overworld@12,69,10
client: linker_click_a
client: linker_click_b
server: [SELFTESTFABRIC] linker minecraft:overworld@10,69,10 -> minecraft:overworld@12,69,10 result=OK
```

客户端通过 `MultiPlayerGameMode.useItemOn` 走真实右键路径点击 A/B。

![1.18.2 Fabric 链接器真实鼠标](../gui-linker-1.18.2-fabric.png)

## 1.19.2 Fabric

```text
TOPOLIB_SELFTEST=true ./gradlew :topolib-fabric-1.19.2:runServer
```

实测 2026-12-02（服务端线，首次加入矩阵）：

```text
[SELFTESTFABRIC] register_source   [OK]
[SELFTESTFABRIC] register_sink     [OK]
[SELFTESTFABRIC] connect           [OK]
[SELFTESTFABRIC] sink_buffer=100   [OK]
[SELFTESTFABRIC] source_empty=0    [OK]
[SELFTESTFABRIC] reload            [OK]
[SELFTESTFABRIC] nodes_after_reload=2 [OK]
[SELFTESTFABRIC] failures=0
[SELFTESTFABRIC] DONE
```

产物：

```text
BandyBus_Topolib_1.19.2-Fabric-0.2.0-beta.2.jar
232554 bytes
```

### 真实客户端 GUI / 网络

2026-12-02 使用独立 1.19.2 Fabric 服务器 + 客户端自动连接：

```text
Connecting to 127.0.0.1, 25566
connect_started
filter_sent
state=State[pos=BlockPos{x=5, y=66, z=35},
  typeId=bandybus_topolib_test:source, network=1, buffer=0, capacity=10000,
  links=1, filter=FilterData[allowTypes=, denyTypes=bandybus_topolib_test:sink, ...]]
screenshot_saved
```

链接器真实鼠标（2026-12-06）：

```text
client: linkertest_sent
client: [CHAT] linkertest a=minecraft:overworld@-5,63,25 b=minecraft:overworld@-3,63,25
client: linker_click_a
client: linker_click_b
server: [SELFTESTFABRIC] linker minecraft:overworld@-5,63,25 -> minecraft:overworld@-3,63,25 result=OK
```

GUI 已显示节点状态与禁止类型；客户端通过 `MultiPlayerGameMode.useItemOn` 走真实右键路径。

![1.19.2 Fabric 链接器真实鼠标](../gui-linker-1.19.2-fabric.png)

![1.19.2 Fabric 过滤回包](../gui-filter-1.19.2-fabric.png)

## 1.20.1 Fabric

```text
TOPOLIB_SELFTEST=true ./gradlew :topolib-fabric-1.20.1:runServer
```

实测 2026-11-30：

```text
[SELFTESTFABRIC] register_source   [OK]
[SELFTESTFABRIC] register_sink     [OK]
[SELFTESTFABRIC] connect           [OK]
[SELFTESTFABRIC] sink_buffer=100   [OK]
[SELFTESTFABRIC] source_empty=0    [OK]
[SELFTESTFABRIC] reload            [OK]
[SELFTESTFABRIC] nodes_after_reload=2 [OK]
[SELFTESTFABRIC] failures=0
[SELFTESTFABRIC] DONE
```

## 1.21.1 Fabric

```text
TOPOLIB_SELFTEST=true ./gradlew :topolib-fabric-1.21.1:runServer
```

实测 2026-11-30：

```text
[SELFTESTFABRIC] register_source   [OK]
[SELFTESTFABRIC] register_sink     [OK]
[SELFTESTFABRIC] connect           [OK]
[SELFTESTFABRIC] sink_buffer=100   [OK]
[SELFTESTFABRIC] source_empty=0    [OK]
[SELFTESTFABRIC] reload            [OK]
[SELFTESTFABRIC] nodes_after_reload=2 [OK]
[SELFTESTFABRIC] failures=0
[SELFTESTFABRIC] DONE
```

### 客户端 GUI / 网络

```text
TOPOLIB_GUI1211=true ./gradlew :topolib-fabric-1.21.1:runClient --args="--quickPlaySingleplayer testworld"
```

实测 2026-11-30：

```text
Starting integrated minecraft server version 1.21.1
Player360 joined the game
command_sent
filter_sent
state=... typeId=bandybus_topolib_test:source, network=3, buffer=0, capacity=10000, links=1,
          denyTypes=bandybus_topolib_test:sink
screenshot_saved
```

![1.21.1 Fabric 过滤回包](../gui-filter-1.21.1-fabric.png)

## 1.20.1 NeoForge

```text
TOPOLIB_SELFTEST=true ./gradlew :topolib-neoforge-1.20.1:runServer
```

复用 Forge 1.20.1 适配层，NeoForge `47.1.106`。实测 2026-12-03：

```text
[SELFTESTNEO1201] register_source   [OK]
[SELFTESTNEO1201] register_sink     [OK]
[SELFTESTNEO1201] connect           [OK]
[SELFTESTNEO1201] sink_buffer=100   [OK]
[SELFTESTNEO1201] nodes_after_settle=2 [OK]
[SELFTESTNEO1201] reload            [OK]
[SELFTESTNEO1201] nodes_after_reload=2 [OK]
[SELFTESTNEO1201] failures=0
[SELFTESTNEO1201] DONE
```

产物：

```text
BandyBus_Topolib_1.20.1-NeoForge-0.2.0-beta.3.jar
289473 bytes
```

客户端 GUI 已自动验收（`TOPOLIB_QUICKPLAY=1 TOPOLIB_GUI1201=true`）：`/topolib test` 打开 `EndpointScreen`，截图 `docs/gui-filter-1.20.1-neoforge.png`。过滤回包尚未在该适配器验收。

## 1.20.4 NeoForge

```text
TOPOLIB_SELFTEST=true ./gradlew :topolib-neoforge-1.20.4:runServer
```

NeoForge `20.4.253`，Minecraft 1.20.4。服务端实测 2026-12-04：

```text
[SELFTESTNEO1204] register_source   [OK]
[SELFTESTNEO1204] register_sink     [OK]
[SELFTESTNEO1204] connect           [OK]
[SELFTESTNEO1204] sink_buffer=100   [OK]
[SELFTESTNEO1204] nodes_after_settle=2 [OK]
[SELFTESTNEO1204] reload            [OK]
[SELFTESTNEO1204] nodes_after_reload=2 [OK]
[SELFTESTNEO1204] discovery_place  [OK]
[SELFTESTNEO1204] linker_item      [OK]
[SELFTESTNEO1204] command_stats=1   [OK]
[SELFTESTNEO1204] failures=0
[SELFTESTNEO1204] DONE
```

真实客户端（2026-12-04，独立服务器 `127.0.0.1:25566` + quickPlayMultiplayer）：

```text
topolib.quickplay=true
command_sent
linker_command_sent
filter_sent
state=State[pos=..., typeId=bandybus_topolib_test:discovery,
  network=-1, buffer=0, capacity=10000, links=0,
  filter=FilterData[... denyTypes=bandybus_topolib_test:sink ...]]
screenshot_saved
```

说明 `/topolib test` 打开界面、`RequestState` 回包、`SetFilter` 写回、`State` 再回包都通了。

![NeoForge 1.20.4 真实客户端过滤回包](../gui-filter-1.20.4-neoforge.png)

rc.2 Stack 方向（2026-12-06，独立服务器 `127.0.0.1:25566` + 真实客户端）：

```text
command_sent
[CHAT] test node at 2 101 8
stackmode_button=source
stack_click_sent=source
[CHAT] stackmode=SOURCE
state=State[pos=BlockPos{x=2, y=101, z=8}, typeId=bandybus_topolib_test:ui,
  network=-1, buffer=0, capacity=10000, links=0, stackDirection=SOURCE, filter=...]
screenshot_saved
chat_screenshot_saved
```

`/topolib test` 先在玩家脚下登记测试节点再开界面；真实点击 `Stack: src` 按钮走
`/topolib stackmode source`，服务端回包并主动推回 `stackDirection=SOURCE`。

![NeoForge 1.20.4 Stack 方向 GUI](../gui-stack-1.20.4-neoforge.png)

![NeoForge 1.20.4 stackmode 聊天回包](../chat-stack-1.20.4-neoforge.png)

产物：

```text
BandyBus_Topolib_1.20.4-NeoForge-0.2.0-beta.3.jar
240831 bytes
```

链接器物品已注册并通过 `linker_item` 自测；真实鼠标右键链路仍未单独验收。

## 1.20.6 NeoForge

```text
TOPOLIB_SELFTEST=true ./gradlew :topolib-neoforge-1.20.6:runServer
```

NeoForge `20.6.144`，Minecraft 1.20.6，Java 21。服务端实测 2026-12-04：

```text
[SELFTESTNEO1206] register_source   [OK]
[SELFTESTNEO1206] register_sink     [OK]
[SELFTESTNEO1206] connect           [OK]
[SELFTESTNEO1206] sink_buffer=100   [OK]
[SELFTESTNEO1206] nodes_after_settle=2 [OK]
[SELFTESTNEO1206] reload            [OK]
[SELFTESTNEO1206] nodes_after_reload=2 [OK]
[SELFTESTNEO1206] discovery_place   [OK]
[SELFTESTNEO1206] linker_item       [OK]
[SELFTESTNEO1206] command_stats=1   [OK]
[SELFTESTNEO1206] failures=0
[SELFTESTNEO1206] DONE
```

真实客户端（2026-12-04，独立服务器 `127.0.0.1:25567` + quickPlayMultiplayer，
并且把 `options.txt` 的 `onboardAccessibility` 设回 `true` 复现首次进入）：

```text
onboarding_dismissed
command_sent
linker_command_sent
filter_sent
state=State[... typeId=bandybus_topolib_test:source, network=5, links=1,
  filter=FilterData[... denyTypes=bandybus_topolib_test:sink ...]]
screenshot_saved
```

快速进入时弹出的讲述者/无障碍引导由客户端自动按“继续”，不再需要手点；
`onboardAccessibility` 随后被写回 `false`。

![NeoForge 1.20.6 真实客户端过滤回包](../gui-filter-1.20.6-neoforge.png)

rc.2 Stack 方向（2026-12-06，独立服务器 `127.0.0.1:25567` + 真实客户端）：

```text
command_sent
[CHAT] test node at -64 70 99
stackmode_button=source
stack_click_sent=source
[CHAT] stackmode=SOURCE
state=State[pos=BlockPos{x=-64, y=70, z=99}, typeId=bandybus_topolib_test:ui,
  network=-1, buffer=0, capacity=10000, links=0, stackDirection=SOURCE, filter=...]
screenshot_saved
chat_screenshot_saved
```

`/topolib test` 先在玩家脚下登记测试节点再开界面；真实点击 `Stack: src` 按钮走
`/topolib stackmode source`，服务端回包并主动推回 `stackDirection=SOURCE`。

![NeoForge 1.20.6 Stack 方向 GUI](../gui-stack-1.20.6-neoforge.png)

![NeoForge 1.20.6 stackmode 聊天回包](../chat-stack-1.20.6-neoforge.png)

产物：

```text
BandyBus_Topolib_1.20.6-NeoForge-0.2.0-beta.3.jar
243490 bytes
```

1.20.6 的元数据需要 `META-INF/neoforge.mods.toml`。

## 1.21.4 NeoForge

```text
TOPOLIB_SELFTEST=true ./gradlew :topolib-neoforge-1.21.4:runServer
```

NeoForge `21.4.161`，Minecraft 1.21.4，Java 21。实测 2026-12-04：

```text
[SELFTESTNEO1214] register_source   [OK]
[SELFTESTNEO1214] register_sink     [OK]
[SELFTESTNEO1214] connect           [OK]
[SELFTESTNEO1214] sink_buffer=100   [OK]
[SELFTESTNEO1214] nodes_after_settle=2 [OK]
[SELFTESTNEO1214] reload            [OK]
[SELFTESTNEO1214] nodes_after_reload=2 [OK]
[SELFTESTNEO1214] discovery_place   [OK]
[SELFTESTNEO1214] linker_item       [OK]
[SELFTESTNEO1214] command_stats=1   [OK]
[SELFTESTNEO1214] failures=0
[SELFTESTNEO1214] DONE
```

真实客户端（2026-12-04，独立服务器 `127.0.0.1:25568` + quickPlayMultiplayer）：

```text
onboarding_dismissed
command_sent
linker_command_sent
filter_sent
state=State[... typeId=bandybus_topolib_test:source, network=5, links=1,
  filter=FilterData[... denyTypes=bandybus_topolib_test:sink ...]]
screenshot_saved
```

![NeoForge 1.21.4 真实客户端过滤回包](../gui-filter-1.21.4-neoforge.png)

rc.2 Stack 方向（2026-12-06，独立服务器 `127.0.0.1:25568` + 真实客户端）：

```text
command_sent
[CHAT] test node at -171 71 101
stackmode_button=source
stack_click_sent=source
[CHAT] stackmode=SOURCE
state=State[pos=BlockPos{x=-171, y=71, z=101}, typeId=bandybus_topolib_test:ui,
  network=-1, buffer=0, capacity=10000, links=0, stackDirection=SOURCE, filter=...]
screenshot_saved
chat_screenshot_saved
```

`/topolib test` 先在玩家脚下登记测试节点再开界面；真实点击 `Stack: src` 按钮走
`/topolib stackmode source`，服务端回包并主动推回 `stackDirection=SOURCE`。

![NeoForge 1.21.4 Stack 方向 GUI](../gui-stack-1.21.4-neoforge.png)

![NeoForge 1.21.4 stackmode 聊天回包](../chat-stack-1.21.4-neoforge.png)

产物：

```text
BandyBus_Topolib_1.21.4-NeoForge-0.2.0-beta.3.jar
243805 bytes
```

产物：

```text
BandyBus_Topolib_1.21.4-NeoForge-0.2.0-beta.3.jar
202428 bytes
```

真实客户端 GUI/payload 已验收（2026-12-04 过滤回包，2026-12-06 Stack 方向）；

## 1.21.8 NeoForge

NeoForge `21.8.57`，Minecraft 1.21.8，Java 21。实测 2026-12-04：

```text
[SELFTESTNEO1218] register_source   [OK]
[SELFTESTNEO1218] register_sink     [OK]
[SELFTESTNEO1218] connect           [OK]
[SELFTESTNEO1218] sink_buffer=100   [OK]
[SELFTESTNEO1218] nodes_after_settle=2 [OK]
[SELFTESTNEO1218] reload            [OK]
[SELFTESTNEO1218] nodes_after_reload=2 [OK]
[SELFTESTNEO1218] discovery_place   [OK]
[SELFTESTNEO1218] linker_item       [OK]
[SELFTESTNEO1218] command_stats=1   [OK]
[SELFTESTNEO1218] failures=0
[SELFTESTNEO1218] DONE
```

真实客户端（2026-12-04，独立服务器 `127.0.0.1:25569` + quickPlayMultiplayer）：

```text
command_sent
linker_command_sent
filter_sent
state=State[... typeId=bandybus_topolib_test:source, network=5, links=1,
  filter=FilterData[... denyTypes=bandybus_topolib_test:sink ...]]
screenshot_saved
```

![NeoForge 1.21.8 真实客户端过滤回包](../gui-filter-1.21.8-neoforge.png)

rc.2 Stack 方向（2026-12-06，独立服务器 `127.0.0.1:25569` + 真实客户端）：

```text
command_sent
[CHAT] test node at 150 64 189
stackmode_button=source
stack_click_sent=source
[CHAT] stackmode=SOURCE
state=State[pos=BlockPos{x=150, y=64, z=189}, typeId=bandybus_topolib_test:ui,
  network=-1, buffer=0, capacity=10000, links=0, stackDirection=SOURCE, filter=...]
screenshot_saved
chat_screenshot_saved
```

`/topolib test` 先在玩家脚下登记测试节点再开界面；真实点击 `Stack: src` 按钮走
`/topolib stackmode source`，服务端回包并主动推回 `stackDirection=SOURCE`。

![NeoForge 1.21.8 Stack 方向 GUI](../gui-stack-1.21.8-neoforge.png)

![NeoForge 1.21.8 stackmode 聊天回包](../chat-stack-1.21.8-neoforge.png)

产物：

```text
BandyBus_Topolib_1.21.8-NeoForge-0.2.0-beta.3.jar
244073 bytes
```


```text
TOPOLIB_SELFTEST=true ./gradlew :topolib-neoforge-1.21.8:runServer
```

NeoForge `21.8.57`，Minecraft 1.21.8，Java 21。实测 2026-12-03：

```text
[SELFTESTNEO1218] register_source   [OK]
[SELFTESTNEO1218] register_sink     [OK]
[SELFTESTNEO1218] connect           [OK]
[SELFTESTNEO1218] sink_buffer=100   [OK]
[SELFTESTNEO1218] nodes_after_settle=2 [OK]
[SELFTESTNEO1218] reload            [OK]
[SELFTESTNEO1218] nodes_after_reload=2 [OK]
[SELFTESTNEO1218] command_stats=1   [OK]
[SELFTESTNEO1218] failures=0
[SELFTESTNEO1218] DONE
```

产物：

```text
BandyBus_Topolib_1.21.8-NeoForge-0.2.0-beta.3.jar
202689 bytes
```

服务端骨架；`SavedData` 已改为 Codec + `SavedDataType`；发现/GUI/网络尚未迁移。

## 1.21.11 NeoForge

NeoForge `21.11.48`，Minecraft 1.21.11，Java 21。实测 2026-12-04：

```text
[SELFTESTNEO12111] register_source   [OK]
[SELFTESTNEO12111] register_sink     [OK]
[SELFTESTNEO12111] connect           [OK]
[SELFTESTNEO12111] sink_buffer=100   [OK]
[SELFTESTNEO12111] nodes_after_settle=2 [OK]
[SELFTESTNEO12111] reload            [OK]
[SELFTESTNEO12111] nodes_after_reload=2 [OK]
[SELFTESTNEO12111] discovery_place   [OK]
[SELFTESTNEO12111] linker_item       [OK]
[SELFTESTNEO12111] command_stats=1   [OK]
[SELFTESTNEO12111] failures=0
[SELFTESTNEO12111] DONE
```

真实客户端（2026-12-04，独立服务器 `127.0.0.1:25570` + quickPlayMultiplayer；
测试前在 `run/options.txt` 写 `onboardAccessibility:false`）：

```text
command_sent
linker_command_sent
filter_sent
state=State[... typeId=bandybus_topolib_test:source, network=7, links=1,
  filter=FilterData[... denyTypes=bandybus_topolib_test:sink ...]]
screenshot_saved
```

![NeoForge 1.21.11 真实客户端过滤回包](../gui-filter-1.21.11-neoforge.png)

rc.2 Stack 方向（2026-12-06，独立服务器 `127.0.0.1:25570` + 真实客户端）：

```text
command_sent
[CHAT] test node at 1 88 -6
stackmode_button=source
stack_click_sent=source
[CHAT] stackmode=SOURCE
state=State[pos=BlockPos{x=1, y=88, z=-6}, typeId=bandybus_topolib_test:ui,
  network=-1, buffer=0, capacity=10000, links=0, stackDirection=SOURCE, filter=...]
screenshot_saved
chat_screenshot_saved
```

`/topolib test` 先在玩家脚下登记测试节点再开界面；真实点击 `Stack: src` 按钮走
`/topolib stackmode source`，服务端回包并主动推回 `stackDirection=SOURCE`。

![NeoForge 1.21.11 Stack 方向 GUI](../gui-stack-1.21.11-neoforge.png)

![NeoForge 1.21.11 stackmode 聊天回包](../chat-stack-1.21.11-neoforge.png)

产物：

```text
BandyBus_Topolib_1.21.11-NeoForge-0.2.0-beta.3.jar
244263 bytes
```
## 26.1.2 NeoForge

NeoForge `26.1.2.115`，Minecraft 26.1.2，Java 25。实测 2026-12-04：

```text
[SELFTESTNEO2612] register_source   [OK]
[SELFTESTNEO2612] register_sink     [OK]
[SELFTESTNEO2612] connect           [OK]
[SELFTESTNEO2612] sink_buffer=100   [OK]
[SELFTESTNEO2612] nodes_after_settle=2 [OK]
[SELFTESTNEO2612] reload            [OK]
[SELFTESTNEO2612] nodes_after_reload=2 [OK]
[SELFTESTNEO2612] discovery_place   [OK]
[SELFTESTNEO2612] linker_item       [OK]
[SELFTESTNEO2612] command_stats=1   [OK]
[SELFTESTNEO2612] failures=0
[SELFTESTNEO2612] DONE
```

真实客户端（2026-12-04，独立服务器 `127.0.0.1:25571` + quickPlayMultiplayer；
测试前在 `run/options.txt` 写 `onboardAccessibility:false`）：

```text
command_sent
linker_command_sent
filter_sent
state=State[... filter=FilterData[... denyTypes=bandybus_topolib_test:sink ...]]
screenshot_saved
```

![NeoForge 26.1.2 真实客户端过滤回包](../gui-filter-26.1.2-neoforge.png)

rc.2 Stack 方向（2026-12-06，独立服务器 `127.0.0.1:25571` + 真实客户端）：

```text
command_sent
[CHAT] test node at -58 67 35
stackmode_button=source
stack_click_sent=source
[CHAT] stackmode=SOURCE
state=State[pos=BlockPos{x=-58, y=67, z=35}, typeId=bandybus_topolib_test:ui,
  network=-1, buffer=0, capacity=10000, links=0, stackDirection=SOURCE, filter=...]
screenshot_saved
chat_screenshot_saved
```

`/topolib test` 先在玩家脚下登记测试节点再开界面；真实点击 `Stack: src` 按钮走
`/topolib stackmode source`，服务端回包并主动推回 `stackDirection=SOURCE`。

![NeoForge 26.1.2 Stack 方向 GUI](../gui-stack-26.1.2-neoforge.png)

![NeoForge 26.1.2 stackmode 聊天回包](../chat-stack-26.1.2-neoforge.png)

产物：

```text
BandyBus_Topolib_26.1.2-NeoForge-0.2.0-beta.3.jar
244339 bytes
```
## 26.2 NeoForge

NeoForge `26.2.0.95`，Minecraft 26.2，Java 25。实测 2026-12-04：

```text
[SELFTESTNEO262] register_source   [OK]
[SELFTESTNEO262] register_sink     [OK]
[SELFTESTNEO262] connect           [OK]
[SELFTESTNEO262] sink_buffer=100   [OK]
[SELFTESTNEO262] nodes_after_settle=2 [OK]
[SELFTESTNEO262] reload            [OK]
[SELFTESTNEO262] nodes_after_reload=2 [OK]
[SELFTESTNEO262] discovery_place   [OK]
[SELFTESTNEO262] linker_item       [OK]
[SELFTESTNEO262] command_stats=1   [OK]
[SELFTESTNEO262] failures=0
[SELFTESTNEO262] DONE
```

真实客户端（2026-12-04，独立服务器 `127.0.0.1:25572` + quickPlayMultiplayer；
测试前在 `run/options.txt` 写 `onboardAccessibility:false`）：

```text
command_sent
linker_command_sent
filter_sent
state=State[... typeId=bandybus_topolib_test:source, network=4, links=1,
  filter=FilterData[... denyTypes=bandybus_topolib_test:sink ...]]
screenshot_skipped
```

26.2 移除了 `Minecraft.screen` / `getMainRenderTarget`；rc.2 已改用
`minecraft.gui.screen()` 与 `gameRenderer.mainRenderTarget()`，自动截图恢复。

rc.2 Stack 方向（2026-12-06，独立服务器 `127.0.0.1:25572` + 真实客户端）：

```text
command_sent
[CHAT] test node at -4 72 -2
stackmode_button=source
stack_click_sent=source
[CHAT] stackmode=SOURCE
state=State[pos=BlockPos{x=-4, y=72, z=-2}, typeId=bandybus_topolib_test:ui,
  network=-1, buffer=0, capacity=10000, links=0, stackDirection=SOURCE, filter=...]
screenshot_saved
chat_screenshot_saved
```

`/topolib test` 先在玩家脚下登记测试节点再开界面；真实点击 `Stack: src` 按钮走
`/topolib stackmode source`，服务端回包并主动推回 `stackDirection=SOURCE`。

![NeoForge 26.2 Stack 方向 GUI](../gui-stack-26.2-neoforge.png)

![NeoForge 26.2 stackmode 聊天回包](../chat-stack-26.2-neoforge.png)

产物：

```text
BandyBus_Topolib_26.2-NeoForge-0.2.0-beta.3.jar
243600 bytes
```
## 26.3 NeoForge

NeoForge `26.3.0.119`，Minecraft 26.3，Java 25。实测 2026-12-04：

```text
[SELFTESTNEO263] register_source   [OK]
[SELFTESTNEO263] register_sink     [OK]
[SELFTESTNEO263] connect           [OK]
[SELFTESTNEO263] sink_buffer=100   [OK]
[SELFTESTNEO263] nodes_after_settle=2 [OK]
[SELFTESTNEO263] reload            [OK]
[SELFTESTNEO263] nodes_after_reload=2 [OK]
[SELFTESTNEO263] discovery_place   [OK]
[SELFTESTNEO263] linker_item       [OK]
[SELFTESTNEO263] command_stats=1   [OK]
[SELFTESTNEO263] failures=0
[SELFTESTNEO263] DONE
```

真实客户端（2026-12-04，独立服务器 `127.0.0.1:25573` + quickPlayMultiplayer；
测试前在 `run/options.txt` 写 `onboardAccessibility:false`、`server.properties` 写 `white-list=false`）：

```text
command_sent
linker_command_sent
filter_sent
state=State[... filter=FilterData[... denyTypes=bandybus_topolib_test:sink ...]]
screenshot_skipped
```

rc.2 Stack 方向（2026-12-06，独立服务器 `127.0.0.1:25573` + 真实客户端）：

```text
command_sent
[CHAT] test node at -3 93 -10
stackmode_button=source
stack_click_sent=source
[CHAT] stackmode=SOURCE
state=State[pos=BlockPos{x=-3, y=93, z=-10}, typeId=bandybus_topolib_test:ui,
  network=-1, buffer=0, capacity=10000, links=0, stackDirection=SOURCE, filter=...]
screenshot_saved
chat_screenshot_saved
```

`/topolib test` 先在玩家脚下登记测试节点再开界面；真实点击 `Stack: src` 按钮走
`/topolib stackmode source`，服务端回包并主动推回 `stackDirection=SOURCE`。
26.3 的鼠标左键常量是 1，自动点击用 `InputConstants.MOUSE_BUTTON_LEFT`。

![NeoForge 26.3 Stack 方向 GUI](../gui-stack-26.3-neoforge.png)

![NeoForge 26.3 stackmode 聊天回包](../chat-stack-26.3-neoforge.png)

产物：

```text
BandyBus_Topolib_26.3-NeoForge-0.2.0-beta.3.jar
243604 bytes
```

## 1.21.1 Forge

Forge `52.1.21`，Minecraft 1.21.1，Java 21。2026-12-06 真实客户端（独立服务端
25575 + 本地 Forge 1.21.1 客户端）：

```text
client: here_sent
client: command_sent
client: stack_click_sent=source
client: state=type=bandybus_topolib_test:source stackDirection=SOURCE
client: filter_click_sent
client: screenshot_saved
client: screen_closed
client: chat_screenshot_saved
client: DONE
server: [SELFTEST1211] filter_set minecraft:overworld@-124,73,-294 allowTypes=[bandybus_topolib_test:sink] denyTypes=[]
```

聊天回包：

```text
[topolib] here minecraft:overworld@-124,73,-294 added=false
[topolib] gui requested
[topolib] stackmode=SOURCE
```

![Forge 1.21.1 Stack 方向 GUI](../gui-stack-1.21.1-forge.png)

![Forge 1.21.1 stackmode 聊天回包](../chat-stack-1.21.1-forge.png)

启动：

- 服务端：`topolib-forge-1.21.1/server/start_persist.bat`（RCON 25576）
- 客户端：`python topolib-forge-1.21.1/launch_1211_client.py --multiplayer`
  （从已安装的 1.21.1-forge 版本 JSON 拼 classpath，`-Dtopolib.gui1211=true`）

GUI：节点状态（类型/网络/缓冲/连接/方向）、8 个过滤字段（允许/禁止 ×
类型/资源/维度/Owner）、应用/关闭、Stack src/sink/both。自动测试真实点击
`Stack: src` 与「应用」；服务端回 `stackmode=SOURCE` 并推回快照，过滤写入服务端。

链接器（同一真实客户端，2026-12-06）：

```text
client: linkertest_sent
client: linker_click_a
client: linker_click_b
client: linker_chat_screenshot_saved
server: [SELFTEST1211] linker minecraft:overworld@-123,72,-294 minecraft:overworld@-121,72,-294 -> OK
server: 节点 78  网络 1  版本 4
         Network#246  缓冲 0/10000  节点 2
```

`linkertest` 在玩家脚边放两个方块、登记 source/sink 节点并发链接器物品；客户端用
`MultiPlayerGameMode.useItemOn` 走真实右键路径点击 A/B，服务端 `LinkerItem.useOn`
建链。语言文件 `assets/bandybus_topolib/lang/*.json` + `pack.mcmeta` 已补，
连接提示正常显示（截图里 actionbar 是 `Connected ...`）。

![Forge 1.21.1 链接器连接](../gui-linker-1.21.1-forge.png)

边界：GUI/过滤/链接器都走真实客户端路径；点击由客户端 `mouseClicked` /
`useItemOn` 触发，未用操作系统级鼠标事件（与 rc.2 其它版本同一口径）。

## 1.6.4 Forge

Forge `1.6.4-9.11.1.1345`，Java 8，手工 classpath（不用 ForgeGradle）。
2026-12-06 真实客户端验收：

```text
[CLIENT] Dev joined the game                         （服务端）
[CLIENT] [SELFTEST164] screen_open                   （客户端）
[CHAT] [topolib] gui requested                       （客户端）
[CLIENT] [SELFTEST164] client_screen=GuiTopolib164   （客户端）
[CLIENT] [SELFTEST164] screenshot_saved              （客户端）
[SERVER] [SELFTEST164] ping 0 64 0                   （服务端）
```

![Forge 1.6.4 真实客户端 GUI](../gui-1.6.4-forge.png)

启动方式：

```text
服务端：topolib-forge-1.6.4\run_server_164.bat（端口 25579）
客户端：topolib-forge-1.6.4\run_client_164.bat（自动 --server 进服）
```

关键修复：

- 发布 jar 必须用 SpecialSource 按 `mcp-combined.srg` 反向重混淆（`-r`），
  否则 `CommandHandler` 注册命令时 `AbstractMethodError`；
- 客户端必须用官方 1.6.4 client jar；`libs/` 下不能放 server jar，否则 FML
  按 server 类打 binpatch，全部 checksum 不符；
- 截图必须在客户端 tick 线程（`ITickHandler`）里调 `ScreenShotHelper`，
  普通线程会抛 `No OpenGL context found`；
- 客户端启动参数加 `--server 127.0.0.1 --port 25579` 自动进服。

链接器（同一真实客户端，2026-12-06）：

```text
client: link_positions 25 71 286 / 27 71 286
client: linker_click_a
client: linker_click_b
server: [topolib] linkertest a=minecraft:dim_0@25,71,286 b=minecraft:dim_0@27,71,286
server: [SELFTEST164] linker minecraft:dim_0@25,71,286 -> minecraft:dim_0@27,71,286 result=OK
```

`linkertest` 把两个坐标通过自定义包发给客户端（客户端不读自身位置字段），
客户端用 `PlayerControllerMP.onPlayerRightClick` 走真实右键路径点击两次；
服务端 `LinkerItem.onItemUse` 建链，聊天显示「已选择」「已连接」。

![Forge 1.6.4 链接器连接](../gui-linker-1.6.4-forge.png)

过滤器界面（同一真实客户端，2026-12-06）：

```text
client: filter_sent allowTypes=bandybus_topolib_test:sink
client: filter_click_sent
server: [SELFTEST164] filter_set minecraft:dim_0@24,72,286 allowTypes=[bandybus_topolib_test:sink] denyTypes=[]
```

`/topolib filtertest` 在玩家位置登记节点并打开界面；客户端设置「允许类型」并点击
「应用」，走 `mouseClicked -> GuiButton -> actionPerformed -> SetFilter` 真实路径，
服务端 `setNodeFilter` 后回推状态。界面显示类型/网络/缓冲/连接与 8 个过滤字段。

![Forge 1.6.4 过滤器界面](../gui-filter-1.6.4-forge.png)

Stack 方向 / 持久化（2026-12-06，最终 reobf jar）：

```text
client: stackmode_sent=source
client: stack_click_sent=source direction=SOURCE
server: [SELFTEST164] stackmode=source minecraft:dim_0@24,72,286
server: [SELFTEST164] filter_set ... allowTypes=[bandybus_topolib_test:sink]
--- 停服重启 ---
server: [SELFTEST164] statetest minecraft:dim_0@24,72,286 direction=SOURCE allowTypes=[bandybus_topolib_test:sink]
```

1.6.4 改用 core 的完整 `DataStore`（NBT 视图），节点/连接/过滤/方向一起落盘；
`world_gui3/data/bandybus_topolib.dat` 里能读到 `allowTypes`、`stackDirection`，
重启后 `statetest` 仍返回 `direction=SOURCE allowTypes=[sink]`；1.0.0 reobf jar
再读该 rc.2 存档仍为 `direction=SOURCE allowTypes=[sink]`。

![Forge 1.6.4 方向与过滤](../gui-direction-1.6.4-forge.png)

边界：GUI/网络/链接器/过滤器/方向/持久化均已通过真实客户端验收。

## rc.2 总体验收（2026-12-06）

- GUI/Stack 方向 **16/16**；持久化 **22/22**（真实停服重启）。逐版本证据见
  `../evidence/RC2_EVIDENCE.md`、`../evidence/RC2_PERSISTENCE.md`。
- Forge 1.21.1：完整线（GUI/网络/Stack/过滤/链接器）。
- Forge 1.6.4：客户端 GUI/网络/链接器/过滤器/方向/持久化已完成（真实客户端）。
- rc.1 历史（2026-12-05）：22 个适配器构建、21 个版本 selftest
  `failures=0`、4 个代表 GUI、核心/1.20.1 持久化；tag `v1.0.0-rc.1`。

## 1.20.1 Forge + Ars Nouveau 附属回归（2026-12-06）

真实消费者：`addons/Ars Nouveau/Forge/1.20.1`（Infinity What: Ars Additions，独立仓库）。

- 编译：用 Topolib `1.0.0` 的 deobf 开发产物替换 JitPack `v0.2.0-beta.0` 后，
  `./gradlew build` **BUILD SUCCESSFUL**，产物
  `Infwhat_Ars_Additions-1.20.1-Forge-1.1.0.jar`（274,897 bytes）。
- 运行：生产 Forge 服务器（Forge `47.4.10`，Java 17）加载
  `BandyBus_Topolib_1.20.1-Forge-1.0.0.jar` + Ars `4.12.7` + Curios `5.14.1` +
  GeckoLib `4.8.6` + MixinExtras `0.5.5` + `infwhat-1.20.1-forge-2.2.0`。

```text
[Server thread/INFO] [minecraft/DedicatedServer]: Done (21.532s)!
[Server thread/INFO] [TopolibServer]: Topolib loaded 0 nodes from save
[TopolibEventAudit]: Topolib 事件审计已安装
RCON infwhatars events -> [infwhat_ars] events settlements=837 networks=0 links=0 lastMoved=0 lastLost=0 lastCreated=0
RCON topolib stats    -> 节点 32  网络 0  版本 33
```

后续消费者已切到 JitPack：`com.github.chencheng2488-del.Bandybus-Topolib:topolib-forge-1.20.1:v1.0.2`，
`mods.toml` 下限 `[1.0.0,)`；Ars 附属版本 1.1.1 构建通过（`Infwhat_Ars_Additions-1.20.1-Forge-1.1.1.jar`）。
JitPack 产物 SHA256 与 1.0.0 Release 的 1.20.1 jar 相同：

```text
CE186FC3FD0F31479180C84DA9162B21662D33011B7AF780103E6E9A065AE29B
```
结论：1.0.0 的 Forge 1.20.1 公共 API、事件总线、命令在真实 Ars 附属中编译与运行均通过；
`settlements=837` 说明 Ars 侧的结算事件已实际走 Topolib。

> 说明：开发环境 `runServer`（ModDevGradle userdev）会在 Curios mixin 的
> refmap 上失败（第三方 dev 映射问题）；上述运行使用**生产 Forge 服务器 + 正式
> jar**，与玩家环境一致。
