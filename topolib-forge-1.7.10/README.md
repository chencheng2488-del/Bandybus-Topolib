# Topolib Forge 1.7.10

独立工程，不加入根 `settings.gradle`。

构建使用 **RetroFuturaGradle 2.0.6**：

```text
JDK 25 运行 Gradle
JDK 8 供 RFG 的 1.7.10 工具链任务使用
Gradle 9.8.2 wrapper
```

本机需要在 `gradle.properties` 指向 JDK 8：

```properties
org.gradle.java.installations.paths=D:/Java/jdk8u504-b01
```

构建：

```powershell
$env:JAVA_HOME="D:\Java\jdk 25"
.\gradlew.bat build
```

产物：

```text
build/libs/BandyBus_Topolib_1.7.10-Forge-<version>.jar
```

服务端自测：

```powershell
$env:TOPOLIB_SELFTEST="true"
.\gradlew.bat runServer
```

## 当前范围

- 服务端生命周期、存档、命令、无头自测
- 虚拟节点注册/连接自测
- 发现、GUI、网络、链接器**尚未迁移**

这不是完整表现层适配器，版本矩阵中标记为 🟡。
