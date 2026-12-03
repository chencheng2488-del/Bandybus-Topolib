# Topolib NeoForge 1.20.6

NeoForge 1.20.6 服务端骨架。

```text
Minecraft 1.20.6
NeoForge 20.6.144
Java 21
```

构建：

```powershell
$env:JAVA_HOME="D:\Java\jdk-21"
.\..\gradlew.bat :topolib-neoforge-1.20.6:build
```

服务端自测：

```powershell
$env:TOPOLIB_SELFTEST="true"
.\..\gradlew.bat :topolib-neoforge-1.20.6:runServer
```

产物：

```text
build/libs/BandyBus_Topolib_1.20.6-NeoForge-0.2.0-beta.3.jar
```

## 范围

- NeoForge 生命周期、存档、重载、自测
- `mc-1.20.6` 从 1.20.4 移植：
  - `SavedData.save(CompoundTag, HolderLookup.Provider)`
  - `SavedData.Factory` 的 `(CompoundTag, Provider)` 反序列化
  - `ServerTickEvent.Post`
- 配置固定值；`/topolib stats`、`/topolib validate` 只读命令已接入；发现（合成放置事件）自测通过；真实玩家/GUI/网络未迁移

## 注意

1.20.6 的元数据必须是 `META-INF/neoforge.mods.toml`；只放 `mods.toml` 会报 `is not a valid mod file`。
