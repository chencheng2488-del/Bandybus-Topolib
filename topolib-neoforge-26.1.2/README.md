# Topolib NeoForge 26.1.2

NeoForge 26.1.2 服务端骨架。

```text
Minecraft 26.1.2
NeoForge 26.1.2.115
Java 25
```

构建：

```powershell
$env:JAVA_HOME="D:\Java\jdk-21"
.\..\gradlew.bat :topolib-neoforge-26.1.2:build
```

服务端自测：

```powershell
$env:TOPOLIB_SELFTEST="true"
.\..\gradlew.bat :topolib-neoforge-26.1.2:runServer
```

产物：

```text
build/libs/BandyBus_Topolib_26.1.2-NeoForge-0.2.0-beta.3.jar
```

## 范围

- NeoForge 生命周期、Identifier SavedDataType、存档重载、只读命令、自测
- `mc-26.1.2` 从 1.21.11 移植：
  - `SavedDataType` 的 id 从 String 改为 `Identifier`
  - 复用 1.21.11 的 NBT / Codec / Identifier 适配
- 配置固定值
- 发现（合成放置）自测通过；真实玩家/GUI/网络未迁移

## 注意

Gradle 可以用 JDK 21 启动，但编译 toolchain 必须是 Java 25；游戏运行也是 Java 25。
