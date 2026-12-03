# Topolib NeoForge 1.20.1

复用 `topolib-forge-1.20.1` 的加载器层，通过 NeoForge 1.20.1 的 Forge 兼容 API 运行。

```text
Minecraft 1.20.1
NeoForge 47.1.106
Java 17
```

构建：

```powershell
$env:JAVA_HOME="D:\Java\jdk-21"
.\..\gradlew.bat :topolib-neoforge-1.20.1:build
```

服务端自测：

```powershell
$env:TOPOLIB_SELFTEST="true"
.\..\gradlew.bat :topolib-neoforge-1.20.1:runServer
```

产物：

```text
build/libs/BandyBus_Topolib_1.20.1-NeoForge-0.2.0-beta.3.jar
```

## 范围

- 服务端生命周期、存档、重载、命令、发现
- NeoForge 47.1.106 服务端自测 `failures=0`
- 客户端 GUI 尚未自动验收
- 消费者接入尚未验证

## 注意

runServer 的 mod sourceSet 必须包含 mc/core/api/graph 源码；只依赖 project 会在 FML module layer 里 `NoClassDefFoundError: StorageResolver`。发布 jar 已经把这些 class 并进单 jar。
