# Topolib NeoForge 1.21.11

NeoForge 1.21.11 服务端骨架。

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

- NeoForge 生命周期、Codec SavedData、存档重载、只读命令、自测
- `mc-1.21.11` 从 1.21.8 移植：
  - `ResourceLocation` → `Identifier`
  - `ResourceKey.location()` → `identifier()`
  - `Level.getRespawnData()` 取出生点
- 配置固定值
- 发现（合成放置事件）自测通过；真实玩家/GUI/网络未迁移

## 注意

1.21.11 的测试里，出生点所在区块不会再自动保持加载；自测先显式加载区块再注册节点，否则容器解析为空，`sink_buffer` 会是 0。这不是结算失败。
