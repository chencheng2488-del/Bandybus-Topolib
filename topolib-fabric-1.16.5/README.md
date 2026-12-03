# Topolib Fabric 1.16.5

独立 Loom 工程，不加入根 `settings.gradle`。

```text
Minecraft 1.16.5
Yarn 1.16.5+build.10
Fabric Loader 0.14.24
Fabric API 0.42.0+1.16
Java 8 字节码
```

构建：

```powershell
$env:JAVA_HOME="D:\Java\jdk-21"
.\..\gradlew.bat build
```

服务端自测：

```powershell
$env:TOPOLIB_SELFTEST="true"
.\..\gradlew.bat runServer
```

产物：

```text
build/libs/BandyBus_Topolib_1.16.5-Fabric-0.2.0-beta.3.jar
```

## 当前范围

- 服务端生命周期、存档、命令、无头自测
- 复用 core/api/graph，并把 Forge 1.16 的 mc 层移植到 Yarn 映射
- 发现、GUI、网络、链接器**尚未迁移**

这是服务端线，不是完整表现层适配器。
