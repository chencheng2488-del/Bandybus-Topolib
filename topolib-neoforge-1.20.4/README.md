# Topolib NeoForge 1.20.4

NeoForge 1.20.4 服务端骨架。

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

- NeoForge 生命周期、存档、重载、自测
- `mc-1.20.4` 从 1.20.1 移植：
  - `PlainTextContents.LiteralContents`
  - `NbtIo.readCompressed(InputStream, NbtAccounter)`
  - `SavedData.Factory`
- 配置暂为固定值；尚未接 NeoForge config
- `/topolib stats`、`/topolib validate` 只读命令已接入；发现代码已接入（区块/放置/拆除监听）；真实放置验收、GUI、网络未迁移

## 注意

1.20.4 的元数据文件名是 `META-INF/mods.toml`；`neoforge.mods.toml` 是后续版本的命名。
