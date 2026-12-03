# Topolib NeoForge 1.21.8

NeoForge 1.21.8 服务端骨架。

```text
Minecraft 1.21.8
NeoForge 21.8.57
Java 21
```

构建：

```powershell
$env:JAVA_HOME="D:\Java\jdk-21"
.\..\gradlew.bat :topolib-neoforge-1.21.8:build
```

服务端自测：

```powershell
$env:TOPOLIB_SELFTEST="true"
.\..\gradlew.bat :topolib-neoforge-1.21.8:runServer
```

产物：

```text
build/libs/BandyBus_Topolib_1.21.8-NeoForge-0.2.0-beta.3.jar
```

## 范围

- NeoForge 生命周期、Codec SavedData、存档重载、只读命令、自测
- `mc-1.21.8` 从 1.20.6 移植：
  - `SavedData` 改为 `Codec` + `SavedDataType`
  - `CompoundTag` getter 改为 Optional，新增 `getCompoundOrEmpty` / `getListOrEmpty`
  - NBT 数值类型改为 record 的 `value()`
- 配置固定值
- 发现（合成放置事件）自测通过；真实玩家/GUI/网络未迁移

## 注意

1.21.8 的 `SavedData` 已没有 `save/load` 方法；不能再沿用 1.20.6 的存档类。
