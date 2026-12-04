# Topolib NeoForge 1.20.4

NeoForge 1.20.4 完整服务端 + 客户端界面线。

```text
Minecraft 1.20.4
NeoForge 20.4.253
Java 17
```

构建：

```powershell
$env:JAVA_HOME="D:\Java\jdk-21"
.\..\gradlew.bat :topolib-neoforge-1.20.4:build
```

服务端自测：

```powershell
$env:TOPOLIB_SELFTEST="true"
.\..\gradlew.bat :topolib-neoforge-1.20.4:runServer
```

产物：

```text
build/libs/BandyBus_Topolib_1.20.4-NeoForge-0.2.0-beta.3.jar
```

## 范围

- NeoForge 生命周期、Codec 之前的 `SavedData`、存档、重载、自测
- `/topolib stats`、`/topolib validate`
- `/topolib test`：打开第一个已登记节点的界面
- `/topolib linkertest`：给予链接器
- 节点发现（区块/放置/拆除监听）
- 链接器物品
- GUI：类型/资源/维度/Owner 四组允许/禁止过滤
- Payload 网络：`RequestState`、`State`、`SetFilter`、`OpenGui`
- 真实客户端验证：独立服务器 + `quickPlayMultiplayer`，过滤写入后回包

## 客户端自动验收

先启动带自测但保持运行的服务器：

```powershell
$env:TOPOLIB_SELFTEST="true"
$env:TOPOLIB_KEEPSERVER="true"
.\..\gradlew.bat :topolib-neoforge-1.20.4:runServer
```

再启动客户端：

```powershell
$env:TOPOLIB_GUI1204="true"
$env:TOPOLIB_QUICKPLAY="1"
.\..\gradlew.bat :topolib-neoforge-1.20.4:runClient
```

客户端会连接 `127.0.0.1:25566`，发送 `/topolib test`、`/topolib linkertest`，写入过滤并截图。

截图：`docs/gui-filter-1.20.4-neoforge.png`。

## 注意

1. 元数据文件名是 `META-INF/mods.toml`；`neoforge.mods.toml` 是后续版本的命名。
2. 1.20.4 还没有 DataComponents；`ContainerStorageView` 用 `ItemStack.isSameItemSameTags`。
3. Payload 是 1.20.4 的 `write/id` + `FriendlyByteBuf.Reader`，不是 1.21 的 `StreamCodec`。
4. 链接器物品已注册、命令可给予，但“真实鼠标右键两次连接”尚未单独验收。
