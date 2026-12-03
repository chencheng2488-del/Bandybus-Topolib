# Topolib NeoForge 26.3

NeoForge 26.3 服务端骨架。

```text
Minecraft 26.3
NeoForge 26.3.0.119
Java 25
```

构建：

```powershell
$env:JAVA_HOME="D:\Java\jdk-21"
.\..\gradlew.bat :topolib-neoforge-26.3:build
```

服务端自测：

```powershell
$env:TOPOLIB_SELFTEST="true"
.\..\gradlew.bat :topolib-neoforge-26.3:runServer
```

产物：

```text
build/libs/BandyBus_Topolib_26.3-NeoForge-0.2.0-beta.3.jar
```

## 范围

- NeoForge 生命周期、Identifier SavedDataType、存档重载、只读命令、自测
- 复用 `mc-26.1.2`
- 配置固定值
- 发现（合成放置）自测通过；真实玩家/GUI/网络未迁移
