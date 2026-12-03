# Topolib NeoForge 1.21.4

NeoForge 1.21.4 服务端骨架。

```text
Minecraft 1.21.4
NeoForge 21.4.161
Java 21
```

构建：

```powershell
$env:JAVA_HOME="D:\Java\jdk-21"
.\..\gradlew.bat :topolib-neoforge-1.21.4:build
```

服务端自测：

```powershell
$env:TOPOLIB_SELFTEST="true"
.\..\gradlew.bat :topolib-neoforge-1.21.4:runServer
```

产物：

```text
build/libs/BandyBus_Topolib_1.21.4-NeoForge-0.2.0-beta.3.jar
```

## 范围

- NeoForge 生命周期、存档、重载、只读命令、自测
- 复用 `mc-1.20.6` 的 SavedData/命令代码；1.21.4 编译通过
- 配置固定值
- 发现（合成放置事件）自测通过；真实玩家/GUI/网络未迁移

## 注意

1.21.4 使用 `META-INF/neoforge.mods.toml`。
