# Topolib rc.2 Handoff

## 当前状态

- `1.0.0-rc.1` 已发布：GitHub Release `v1.0.0-rc.1`，22 个 jar，tag 已推送。
- rc.2 GUI 已完成 16/16（旧文写 18 是把 rc.1 已完成的 Fabric 1.20.1/1.21.1 又算了一遍，
  这里按实际待办 16 个计）；每个版本都有真实 `stackmode=SOURCE` 回包 + 截图：
  - NeoForge 1.20.1 / 1.20.4 / 1.20.6 / 1.21.4 / 1.21.8 / 1.21.11 / 26.1.2 / 26.2 / 26.3
  - Forge 1.12.2 / 1.16.5 / 1.18.2 / 1.19.2
  - Fabric 1.16.5 / 1.18.2 / 1.19.2
- 证据在 `../../evidence/RC2_EVIDENCE.md`。
- rc.2 持久化：**22/22 已完成**（真实停服重启，见 `../../evidence/RC2_PERSISTENCE.md`）。
- 1.6.4：客户端 GUI/网络/链接器/过滤器界面均已完成（真实客户端）。
- 1.0.0 正式版：未开始。

## 仓库

`D:\JavaYY\InfWh Transplant\libraries\Topolib`

## rc.2 持久化 22/22（已完成）

```text
每个版本：自测建节点 -> 保存 -> 停服 -> 重启（不开自测）-> 日志 loaded N >= 2
```

证据与逐版本结果在 `../../evidence/RC2_PERSISTENCE.md`。为通过验收补的代码：

- 各适配器在模组初始化时注册测试节点类型（否则重启读档时未知类型会被丢掉）；
- NeoForge / Forge / Fabric 各服务端启动时输出
  `Topolib loaded {} nodes from save`；
- 1.7.10 修了服务端 tick 处理器未生效（注册 Class 而不是实例）和自测未显式
  `saveTo` 两个问题；
- Forge 1.21.1 用独立服务端 + jar 验收（Gradle `runServer` 的 mod 加载问题仍按
  AGENTS.md §4 绕过）。

## 已完成版本的实现参考

### Fabric 1.18.2 / 1.19.2

- `FabricTopolibCommand` 增加 `/topolib stackmode source|sink|both`
- `FabricEndpointScreen` 增加三个按钮
- `FabricClientAutoTest` 自动打开 GUI/点击/截图
- 1.19.2 使用 `ServerboundChatCommandPacket` + `FriendlyByteBuf` 手动写字段

### Fabric 1.16.5

- 独立构建，必须用 JDK17：

```powershell
cd topolib-fabric-1.16.5
$env:JAVA_HOME="D:\Java\jdk 17"
..\gradlew.bat -p . runServer
..\gradlew.bat -p . runClient
```

- 根项目 1.21.1 的 Java21 工具链会阻止 JDK17，必须走模块 `-p .`。
- 客户端环境变量：`TOPOLIB_GUI1165=true`。

### NeoForge 1.20.4

- 模块 `topolib-neoforge-1.20.4`，NeoForge `20.4.253`，Java 17
- `TopolibCommand` 增加 `/topolib stackmode source|sink|both`
- `/topolib test` 改为先在玩家脚下登记 `bandybus_topolib_test:ui` 节点再开界面：
  `stackmode` 按玩家方块位置找节点，命令建的节点与界面打开的节点必须同一个
- `TopolibEndpointScreen` 增加 Stack: src / sink / both 三个按钮；`State` 载荷新增
  `stackDirection`，服务端在 `stackmode` 后主动 `pushState`，界面显示「方向: SOURCE」
- `TopolibClientAutoTest` 用真实 `mouseClicked` 点按钮，等回包后拍 GUI 和聊天两张图
- 启动方式：服务端 `:topolib-neoforge-1.20.4:runServer`（不要开 selftest）；
  客户端 `TOPOLIB_GUI1204=true TOPOLIB_QUICKPLAY=1 ...:runClient`，连 `127.0.0.1:25566`
- 证据：`docs/gui-stack-1.20.4-neoforge.png`、`docs/chat-stack-1.20.4-neoforge.png`

### NeoForge 1.20.6

- 模块 `topolib-neoforge-1.20.6`，NeoForge `20.6.144`，Java 21，端口 `25567`
- 与 1.20.4 相同的命令/按钮/回包结构，但 payload 必须用 20.6 的 `StreamCodec`
  + `PayloadRegistrar.playToServer/playToClient`，不能套 1.20.4 的 `write/id`
- 客户端事件是 `ClientTickEvent.Post`；`State` 加字段要同步改 `CODEC`
- 证据：`docs/gui-stack-1.20.6-neoforge.png`、`docs/chat-stack-1.20.6-neoforge.png`

### NeoForge 1.21.4

- 模块 `topolib-neoforge-1.21.4`，NeoForge `21.4.161`，Java 21，端口 `25568`
- 与 1.20.6 同一套 `StreamCodec` payload 结构；1.21+ 的 `ResourceLocation` 用
  `fromNamespaceAndPath`，不能写 `new ResourceLocation(...)`
- 证据：`docs/gui-stack-1.21.4-neoforge.png`、`docs/chat-stack-1.21.4-neoforge.png`

### NeoForge 1.21.8

- 模块 `topolib-neoforge-1.21.8`，NeoForge `21.8.57`，Java 21，端口 `25569`
- 客户端发 payload 用 `net.neoforged.neoforge.client.network.ClientPacketDistributor`
  （不是 `PacketDistributor`）；服务端仍是 `PacketDistributor` 的 `sendToPlayer`
- 1.21.8 的 Screen 不再自己 `renderBackground`/铺面板底色，只加按钮和文字即可
- 证据：`docs/gui-stack-1.21.8-neoforge.png`、`docs/chat-stack-1.21.8-neoforge.png`

### NeoForge 1.21.11

- 模块 `topolib-neoforge-1.21.11`，NeoForge `21.11.48`，Java 21，端口 `25570`
- 1.21.9+ 的 `Screen.mouseClicked` 改成 `(MouseButtonEvent, boolean)`；自动点击要用
  `new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0))`，旧的 `(int,int,int)` 编译不过
- `ResourceLocation` 已改名 `Identifier`；screen 不铺面板底色，直接加按钮/文字
- 证据：`docs/gui-stack-1.21.11-neoforge.png`、`docs/chat-stack-1.21.11-neoforge.png`

### NeoForge 26.1.2

- 模块 `topolib-neoforge-26.1.2`，NeoForge `26.1.2.115`，Java 25，端口 `25571`
- 26.x 的 Screen 绘制入口是 `extractRenderState(GuiGraphicsExtractor, ...)`，
  文字用 `graphics.text(font, ...)`（不是 `render`/`drawString`）
- `Screen.mouseClicked` 仍要求 `(MouseButtonEvent, boolean)`；自动点击同 1.21.11
- Gradle 用 JDK 21 启动，编译/运行 toolchain 是 Java 25
- 证据：`docs/gui-stack-26.1.2-neoforge.png`、`docs/chat-stack-26.1.2-neoforge.png`

### NeoForge 26.2

- 模块 `topolib-neoforge-26.2`，NeoForge `26.2.0.95`，Java 25，端口 `25572`
- 26.2 删掉了 `Minecraft#screen`/`setScreen`/`getMainRenderTarget`：
  当前界面用 `minecraft.gui.screen()`，关界面用 `minecraft.gui.setScreen(null)`，
  截图用 `Screenshot.grab(gameDirectory, gameRenderer.mainRenderTarget(), cb)`
- 26.2 的自动截图已恢复（旧文档说“截图跳过”是因为没有跟着改 API）
- 证据：`docs/gui-stack-26.2-neoforge.png`、`docs/chat-stack-26.2-neoforge.png`

### NeoForge 26.3

- 模块 `topolib-neoforge-26.3`，NeoForge `26.3.0.119`，Java 25，端口 `25573`
- 与 26.2 同一套改法；**26.3 的 `InputConstants.MOUSE_BUTTON_LEFT` 变成 1**，
  自动点击要传常量，不能写死 0，否则按钮不响应
- 26.2 / 26.1.2 / 1.21.11 的自动点击也统一改成传常量（那几个版本里常量就是 0）
- 证据：`docs/gui-stack-26.3-neoforge.png`、`docs/chat-stack-26.3-neoforge.png`

### Forge 1.19.2

- 模块 `topolib-adapter-forge-1.19.2`（独立构建，Fore `1.19.2-43.5.2`，Java 17），
  端口 `25565`，独立 gradlew
- 服务端 `TOPOLIB_AUTOTEST1192=true`：玩家登录时 `TopolibTestNodes.create(player)`
  并在玩家脚下开界面；客户端 `TOPOLIB_GUI1192=true` 连接后点 Stack 按钮
- 1.19.2 的聊天命令要手写 `ServerboundChatCommandPacket`（`sendCommand` 不可用），
  写法与 Fabric 1.19.2 相同
- `State` 载荷加 `stackDirection`，`stackmode` 后服务端主动 `sendState`
- 证据：`docs/gui-stack-1.19.2-forge.png`、`docs/chat-stack-1.19.2-forge.png`

### Forge 1.18.2

- 模块 `topolib-adapter-forge-1.18.2`（独立构建，Forge `1.18.2-40.3.12`，Java 17），端口 `25565`
- 服务端 `TOPOLIB_AUTOTEST1182=true` 在玩家登录时建节点并开界面；客户端
  `TOPOLIB_GUI1182=true`
- 1.18.2 用 `player.chat("/topolib stackmode source")` 发命令（带斜杠的聊天包即命令），
  不需要 1.19 的手写签名包
- 证据：`docs/gui-stack-1.18.2-forge.png`、`docs/chat-stack-1.18.2-forge.png`

### Forge 1.16.5

- 模块 `topolib-adapter-forge-1.16.5`（独立构建，Forge `1.16.5-36.2.42`，Java 8），端口 `25565`
- 构建/运行必须用 **JDK 8**（`D:\Java\jdk8u504-b01`）+ `--offline`：JDK 8 在联网校验
  Forge maven 证书时会报 `Failed to validate certificate`，`--offline` 可跳过
- 服务端 `run/server.properties` 需要 `online-mode=false`，dev 客户端才能登录
- 客户端 `TOPOLIB_GUI1165=true`，点 Stack 按钮用 `CChatMessagePacket("/topolib stackmode source")`
- 客户端停服时 Gradle 报 `Could not receive a message from the daemon`，但游戏已正常
  退出、日志与截图已落盘（不是测试失败）
- 证据：`docs/gui-stack-1.16.5-forge.png`、`docs/chat-stack-1.16.5-forge.png`

### Forge 1.12.2

- 模块 `topolib-adapter-forge-1.12.2`（ForgeGradle 3 + Gradle 4.9，Forge
  `1.12.2-14.23.5.2860`，Java 8），端口 `25565`
- 构建/运行：`JAVA_HOME=D:\Java\jdk8u504-b01`、`GRADLE_OPTS=-Dnet.minecraftforge.gradle.test_certs=false`、
  `--offline --no-daemon`（JDK 8 的 Forge maven 证书校验会失败）
- 服务端 `run/server.properties` 需要 `online-mode=false`；`-Dtopolib.autotest1122=true`
  在玩家登录时临时 op（命令仍要求权限 2）
- `StateMessage`/`OpenGui` 的 discriminator 两端都要注册；专用服务端用 no-op handler
  占位（客户端真实 handler 由 `Forge1122ClientNetwork` 注册），否则服务端 sendTo 会报
  `Undefined discriminator`
- 客户端 `-Dtopolib.gui1122=true`：发 `/topolib test`、点 Stack 按钮、截图、停服
- 证据：`docs/gui-stack-1.12.2-forge.png`、`docs/chat-stack-1.12.2-forge.png`

### Fabric 1.19.2 命令包

```java
FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
buf.writeUtf("topolib stackmode source");
buf.writeInstant(Instant.now());
buf.writeLong(0L);
new ArgumentSignatures(Collections.emptyList()).write(buf);
buf.writeBoolean(false);
new LastSeenMessages.Update(new LastSeenMessages(Collections.emptyList()), Optional.empty()).write(buf);
player.connection.send(new ServerboundChatCommandPacket(buf));
```

### NeoForge 1.20.1

- 测试模块 `topolib-test-1.20.1`
- 服务端禁止 selftest：环境变量 `TOPOLIB_SELFTEST=false`
- 客户端 `TOPOLIB_GUI1201=true`，quickplay 进入
- `TopolibAutoShot` 自动打开 GUI/点击/截图

## 下一个阶段

rc.2 已发布：GUI（16/16）与持久化（22/22）完成；Forge 1.21.1 完整线已完成；
Forge 1.6.4 的 GUI/网络/链接器已完成。后续：

- rc.2 发布工程（版本号/CI/全矩阵构建/SHA/Release Notes/tag）；
- 1.0.0 正式版打包与发布。

## 注意

- 不要把 fake GUI 截图当作真实服务端回包。
- 每个 GUI 版本必须有：点击日志、`stackmode=SOURCE` 回包、截图。
- 持久化验收必须真的停服再重启，不能只用同进程 `loadFrom`。
- 1.6.4 的 MCP/SRG/reobf 链路与客户端启动方式见 `../../../AGENTS.md` §3；发布 jar 必须 reobf。
