# Java / Gradle / Maven / GitHub 生态入门（Topolib 语境）

> 写给“几乎没接触过 Java 构建生态”的人。
> 目标不是让你成为构建专家，而是让你看懂：**一个 Java 项目是怎么从源码变成玩家能装的 jar 的。**
>
> 配套阅读：
> - [GLOSSARY.md](GLOSSARY-draft-2026-11-30.md)：术语速查（回归面、CI/CD、技术债等）
> - [CODE_REVIEW_2026-11-30.md](./CODE_REVIEW_2026-11-30.md)：Topolib 当前的具体问题
>
> 约定：本文用 Topolib 做例子；你不需要先懂 Topolib 才能读。

> 阅读建议：先看第 0 节的流程图和第 1 节 Java 基础，再按需要阅读 Gradle、Maven、GitHub 章节；最后看第 6 节把概念串起来。全文也可作为查阅手册，不需要一次读完。

---

## 0. 一张图：从源码到玩家安装

```text
你写的 .java 源码
      │  javac（编译器）
      ▼
.class 字节码
      │  jar（打包）
      ▼
.jar 文件
      ├── publish（开发依赖）→ Maven / JitPack / GitHub Packages
      └── release（玩家安装）→ Modrinth / CurseForge / GitHub Release
                                  │  玩家/启动器下载
                                  ▼
mods/ 目录
      │  模组加载器（Forge / NeoForge / Fabric）
      ▼
游戏启动，类加载器加载 .class，代码开始运行
```

每一步都对应一个生态概念：

| 步骤 | 概念 | 一句话解释 |
|---|---|---|
| 写源码 | `.java` / package | Java 源文件和包名 |
| 编译 | `javac` / JDK | 把源码编译成 JVM 能执行的字节码 |
| 字节码 | `.class` / bytecode | JVM 的“中间语言”，不是机器码 |
| 打包 | `jar` | 把很多 `.class` + 资源打成一个 zip |
| 依赖 | dependency / classpath | 你的代码用到的别人的 jar |
| 构建 | Gradle / Maven | 自动下载依赖、编译、测试、打包 |
| 发布 | publish / repository | 把 jar 放到别人能下载的地方 |
| 安装 | `mods/` | 玩家把 jar 放进游戏目录 |
| 加载 | classloader / mod loader | 游戏启动时找到并加载类 |
| 运行 | JVM / server thread | 代码在游戏里执行 |

Topolib 的特殊点是：它是一个**库模组**，本身不添加方块物品，而是让别的模组依赖它。因此要分清两条交付链：开发者从 Maven/JitPack 等仓库解析依赖并编译；玩家则需要在运行时获得 Topolib 的模组 jar，通常由模组分发平台、GitHub Release 或整合包提供。消费者项目若用 `compileOnly`，它不会自动把 Topolib 带进自己的 jar，运行时依赖还要通过模组加载器元数据或安装说明交代清楚。

---

## 1. Java 最小知识

### 1.1 JDK、JRE、JVM 是什么

| 名词 | 类比 | 实际是什么 |
|---|---|---|
| **JVM** | 游戏机 | 执行 Java 字节码的虚拟机 |
| **JRE** | 游戏机 + 手柄 | JVM + 标准库，能运行 Java 程序 |
| **JDK** | 游戏机 + 开发工具 | JRE + `javac` 等开发工具，能编译 Java |

你开发时需要 **JDK**；玩家运行 Minecraft 时通常由启动器带 JRE/JDK。

### 1.2 源码、字节码、jar

```text
Hello.java  --javac-->  Hello.class  --jar-->  app.jar
```

- `.java`：人写的源码。
- `.class`：编译后的字节码，JVM 能读。
- `.jar`：zip 包，里面是一堆 `.class` + 资源（图片、配置、`META-INF`）。

常用命令：

```bash
javac Hello.java          # 编译
java Hello                # 运行（需要 main 方法）
jar tf app.jar            # 查看 jar 里有什么
java -jar app.jar         # 运行可执行 jar
```

### 1.3 Classpath 是什么

JVM 运行时需要知道“去哪里找类”。这个“找类的地方列表”就是 **classpath**。

```bash
java -cp app.jar:libs/guava.jar com.example.Main
```

Windows 用分号：

```powershell
java -cp "app.jar;libs\guava.jar" com.example.Main
```

Minecraft 模组环境更复杂：加载器会管理模组及其依赖的类加载关系，具体隔离方式取决于加载器和依赖配置；不要假定每个 mod 都有完全独立的类加载器。依赖缺失或版本冲突时，常见错误包括 `NoClassDefFoundError`。

### 1.4 Java 版本：8、17、21 有什么区别

- Java 8：老模组生态的基础，字节码版本 52。
- Java 17：1.18+ 常见，字节码版本 61。
- Java 21：1.21+/NeoForge 常见，字节码版本 65。

**关键点**：高版本 JVM 能运行低版本字节码（Java 21 能跑 Java 8 的 class），反过来不行。

Topolib 的 `graph/api/core` 编译成 Java 8 字节码，便于在较旧 JVM 上复用核心代码。但字节码版本只解决一部分 JVM 兼容问题；每个 Minecraft/加载器组合仍需要自己的适配和构建验证。1.7.10–26.x 属于远期兼容方向，是否已支持应以 [ADAPTERS.md](../guides/ADAPTERS.md) 中的实现和验证状态为准。

### 1.5 Java 语言里最常打交道的概念

| 概念 | 一句话解释 | Topolib 例子 |
|---|---|---|
| package | 类的命名空间/目录 | `com.bandybus.topolib.core` |
| class | 类的定义 | `Topology` |
| interface | 只声明行为的契约 | `ResourceStorage` |
| enum | 固定常量集合 | `NodeRole` |
| record | 不可变数据载体（Java 16+） | MC 网络包 |
| 泛型 | 类型参数 | `List<NodePos>` |
| 集合 | `List/Map/Set` | `LinkedHashMap` 保证顺序 |
| 异常 | 错误处理 | `IllegalStateException` |
| 不可变对象 | 创建后不能改 | `NodeSettings` |
| `equals/hashCode` | 判断相等/哈希 | `NodePos` 作为 Map 键 |
| 线程 | 并发执行单元 | 服务端主线程 |

### 1.6 Java 常见错误

| 错误 | 常见原因 |
|---|---|
| `UnsupportedClassVersionError` | class 是用更高 Java 编译的，运行环境 Java 太旧 |
| `ClassNotFoundException` | 运行时 classpath 里找不到这个类 |
| `NoClassDefFoundError` | 类加载时依赖缺失/初始化失败 |
| `NoSuchMethodError` | 编译时用的库版本比运行时新 |
| `NullPointerException` | 对 null 调用方法/字段 |

---

## 2. Gradle 入门

### 2.1 Gradle 是什么

Gradle 是一个**构建工具**：它负责

- 下载依赖；
- 编译源码；
- 跑测试；
- 打 jar；
- 发布到仓库；
- 按顺序执行这些任务。

类比：Gradle 是“自动化装配线”，`build.gradle` 是装配说明书。

### 2.2 一个 Gradle 项目长什么样

```text
project/
├─ settings.gradle        # 项目名、包含哪些子模块
├─ build.gradle           # 根构建脚本
├─ gradle.properties      # 构建参数（JVM 内存、缓存等）
├─ gradlew / gradlew.bat  # 启动器（wrapper）
├─ gradle/wrapper/        # 固定 Gradle 版本的 jar
├─ core/
│  └─ build.gradle        # 子模块构建脚本
└─ app/
   └─ build.gradle
```

Topolib 就是这种多模块项目：

```text
Topolib/
├─ settings.gradle
├─ build.gradle
├─ topolib-graph/
├─ topolib-api/
├─ topolib-core/
├─ topolib-mc-1.20.1/
├─ topolib-forge-1.20.1/
└─ ...
```

### 2.3 settings.gradle：有哪些模块

```groovy
rootProject.name = 'BandyBus-Topolib'

include 'topolib-graph'
include 'topolib-api'
include 'topolib-core'
include 'topolib-forge-1.20.1'
```

- `rootProject.name`：项目名。
- `include`：把子目录注册成子模块。
- 子模块用 `:topolib-core` 这种坐标引用。

### 2.4 build.gradle：怎么构建

最小例子：

```groovy
plugins {
    id 'java-library'   // 提供 Java 编译、jar、api/implementation 等
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(17)
    }
}

repositories {
    mavenCentral()      // 去 Maven Central 下载依赖
}

dependencies {
    api project(':core')                         // 暴露给消费者
    implementation 'com.google.guava:guava:33.0.0-jre' // 内部使用
    compileOnly 'org.jetbrains:annotations:24.0.0'     // 只编译期需要
    testImplementation 'org.junit.jupiter:junit-jupiter:5.10.0'
}

tasks.test {
    useJUnitPlatform()
}
```

### 2.5 依赖配置：最容易搞混的地方

| 配置 | 编译期 | 运行期 | 传递给消费者 | 典型用途 |
|---|---|---|---|---|
| `api` | 是 | 是 | 是 | 公开 API 里出现的依赖 |
| `implementation` | 是 | 是 | 否 | 内部实现依赖 |
| `compileOnly` | 是 | 否 | 否 | 运行期由别人提供（如 Topolib 本身） |
| `runtimeOnly` | 否 | 是 | 否 | 运行期才需要的实现 |
| `testImplementation` | 测试 | 测试 | 否 | JUnit |
| `annotationProcessor` | 编译期 | 否 | 否 | 注解处理器 |

Topolib 消费者常用：

```groovy
compileOnly "com.github.chencheng2488-del:Bandybus-Topolib:v0.2.0-beta.0"
```

意思是：编译时能看到 Topolib 的类，但**不把 Topolib 打进自己的 jar**；运行期由玩家安装 Topolib。

### 2.6 Gradle 任务（Task）

任务是最小构建单元：

```bash
./gradlew tasks                 # 看有哪些任务
./gradlew build                 # 编译 + 测试 + 打包
./gradlew :topolib-core:test    # 只跑 core 测试
./gradlew clean                 # 删除 build 目录
./gradlew publishToMavenLocal   # 发布到本机 Maven 仓库
./gradlew --offline build       # 不联网，用缓存构建
```

`build` 通常依赖：

```text
build
├─ assemble
│  └─ jar
└─ check
   └─ test
```

### 2.7 Wrapper：为什么用 `./gradlew` 而不是 `gradle`

`gradlew` 会读取 `gradle/wrapper/gradle-wrapper.properties` 里的版本，自动下载并使用**指定版本**的 Gradle。

好处：

- 团队/CI 用同一个 Gradle 版本；
- 不需要每个人手动装 Gradle；
- 旧 MC 适配器可以固定旧 Gradle。

Topolib 的旧适配器各自带 wrapper，因为 ForgeGradle 3/5 与根项目的 ModDevGradle 不兼容。

### 2.8 SourceSet：源码分区

`sourceSet` 是“一组源码 + 资源 + 输出”的集合：

- `main`：正式代码；
- `test`：测试代码。

Topolib 的 1.18.2 适配器把 1.20.1 的 MC 层源码加进自己的 `main` sourceSet，再排除两个不兼容文件。这是 Gradle 在构建配置阶段选择源码文件的复用方式，不是 Java 语言层面的条件编译；能复用，但必须靠 CI 编译保护。

### 2.9 多模块：根项目与子项目

- 根 `build.gradle` 常用 `subprojects { ... }` 统一配置；
- 子项目用 `project(':topolib-core')` 依赖；
- `api project(':topolib-mc-1.20.1')` 表示把 mc 层暴露给消费者编译。

Topolib 根构建还给 `graph/api/core` 设置 `options.release = 8`，保证 Java 8 字节码。

### 2.10 Gradle 常见错误

| 错误 | 常见原因 |
|---|---|
| `Could not resolve: ...` | 仓库地址/网络/坐标写错 |
| `Could not find method implementation()` | 没应用 `java`/`java-library` 插件 |
| `Duplicate class` | 两个依赖带了同一个类，或 jar 合并没排除 |
| `Unsupported class file major version` | Gradle/JDK 版本不匹配 |
| `Task not found` | 任务名/模块路径写错 |
| `Permission denied: ./gradlew` | Linux/macOS 没执行权限，`chmod +x gradlew` |

---

## 3. Maven 入门（你只需要懂这些）

### 3.1 Maven 是什么

Maven 是另一个 Java 构建工具，和 Gradle 同类。它更“约定优于配置”，用 `pom.xml` 描述项目。

你可以不天天用 Maven，但必须懂它的**坐标**和**仓库**，因为整个 Java 生态都用它分发 jar。

### 3.2 Maven 坐标（GAV）：整个生态的“依赖地址”

> 坐标不是 Java 包名，也不是 jar 文件名，而是“仓库里某个产物的唯一地址”。
> Maven 用它找依赖，Gradle 也用它找依赖；JitPack、GitHub Packages 只是不同的仓库。

#### 3.2.1 最小形式：GAV

```text
groupId:artifactId:version
com.google.guava:guava:33.0.0-jre
```

拆开：

| 部分 | 例子 | 含义 |
|---|---|---|
| `groupId` | `com.google.guava` | 组织/项目命名空间，通常是反向域名 |
| `artifactId` | `guava` | 具体模块/产物名 |
| `version` | `33.0.0-jre` | 版本号 |

Topolib 的例子：

```text
com.bandybus.topolib:topolib-forge-1.20.1:0.2.0-beta.0
```

- `groupId` = `com.bandybus.topolib`
- `artifactId` = `topolib-forge-1.20.1`
- `version` = `0.2.0-beta.0`

#### 3.2.2 完整形式不止三段

Maven 依赖的完整概念包括：

```text
groupId : artifactId : version : packaging : classifier
```

但不是所有段都必须写。常见默认：

- `packaging` 默认 `jar`；
- `classifier` 默认空；
- `scope` 不属于地址，但决定“编译/运行/测试可见”；
- `type` 通常由 packaging 推断。

Gradle 的字符串写法是：

```text
group:name:version:classifier@extension
```

例子：

```groovy
implementation 'org.lwjgl:lwjgl:3.3.1:natives-windows'
```

这里 `natives-windows` 是 classifier，`@jar` 省略了（默认 jar）。

#### 3.2.3 每一段的规则和常见坑

| 部分 | 规则/惯例 | 常见坑 |
|---|---|---|
| `groupId` | 反向域名、全小写、点分隔，如 `com.bandybus.topolib` | 写成 Java 包名不违法，但不要包含大写/空格；发布后不要改 |
| `artifactId` | 模块名，通常小写+连字符，如 `topolib-core` | 大小写敏感（Linux 仓库路径区分大小写）；不要用显示名 |
| `version` | 发布版本，如 `1.2.3`、`0.2.0-beta.0` | `1.0` 与 `1.0.0` 不是同一个字符串；不要依赖字符串排序 |
| `classifier` | 可选，如 `sources`、`javadoc`、`natives-windows` | 漏写 classifier 会拿到主 jar，不是源码/native |
| `packaging` | `jar`、`pom`、`war` 等；BOM 用 `pom` | 以为 BOM 会下载 jar；其实它只是版本清单 |
| `scope` | `compile`/`provided`/`runtime`/`test` | 把运行期依赖写成 `provided`，运行时报 `NoClassDefFoundError` |

#### 3.2.4 坐标怎么变成仓库路径

Maven 仓库的目录布局是：

```text
groupId 的点换成斜杠 / artifactId / version / artifactId-version[-classifier].ext
```

例子：

```text
com.google.guava:guava:33.0.0-jre
→ com/google/guava/guava/33.0.0-jre/guava-33.0.0-jre.jar
```

Topolib：

```text
com.bandybus.topolib:topolib-forge-1.20.1:0.2.0-beta.0
→ com/bandybus/topolib/topolib-forge-1.20.1/0.2.0-beta.0/
   topolib-forge-1.20.1-0.2.0-beta.0.jar
```

所以你看到 `Could not find com.foo:bar:1.0` 时，可以直接去仓库里看这个路径是否存在。

#### 3.2.5 版本号：release、beta、SNAPSHOT、范围

**发布版**

```text
1.2.3
0.2.0-beta.0
2.0.0-rc.1
```

- `alpha`/`beta`/`rc` 是预发布；
- 预发布通常排在正式版之前；
- 不要用 `final`、`latest` 这种词当版本号。

**SNAPSHOT**

```text
1.0.0-SNAPSHOT
```

表示“开发中的可变版本”。仓库里可能存成带时间戳的文件：

```text
1.0.0-20261130.123456-1.jar
```

SNAPSHOT 不适合正式发布；消费者今天构建和明天构建可能拿到不同内容。

**版本范围**

Maven：

```text
[1.0,2.0)      >=1.0 且 <2.0
[1.0,)         >=1.0
(,1.0]         <=1.0
[1.0,1.1],[1.2,)   两个区间
```

Gradle：

```groovy
implementation 'com.foo:bar:1.+'          // 1.x 最新
implementation 'com.foo:bar:[1.0,2.0)'    // 范围
implementation 'com.foo:bar:latest.release'
```

**范围不是越大越好**。一个真实坑：

```text
游戏里是 4.12.7，前置写成 [4.12.7.264,)
→ 4.12.7 < 4.12.7.264，判定不满足
```

范围要按实际版本线写；库的依赖范围也要和消费者兼容，否则会出现“明明装了却说不满足”。

#### 3.2.6 classifier 与 packaging

**classifier** 是“同一个坐标的不同产物”：

```text
com.foo:bar:1.0           主 jar
com.foo:bar:1.0:sources   源码 jar
com.foo:bar:1.0:javadoc   文档 jar
org.lwjgl:lwjgl:3.3.1:natives-windows   Windows native
```

Maven XML：

```xml
<dependency>
  <groupId>org.lwjgl</groupId>
  <artifactId>lwjgl</artifactId>
  <version>3.3.1</version>
  <classifier>natives-windows</classifier>
</dependency>
```

**packaging** 是产物的“类型”：

- `jar`：普通 Java 库；
- `pom`：通常用于 BOM/父 POM，没有代码 jar；
- `war`：Web 应用（这里用不到）。

BOM 的坐标长这样：

```xml
<dependency>
  <groupId>com.fasterxml.jackson</groupId>
  <artifactId>jackson-bom</artifactId>
  <version>2.17.0</version>
  <type>pom</type>
  <scope>import</scope>
</dependency>
```

它只是“版本清单”，不会给你一个 `jackson-bom.jar`。

#### 3.2.7 坐标不是 Java 包名

这三者经常被混为一谈：

| 概念 | 例子 | 说明 |
|---|---|---|
| Maven `groupId` | `com.bandybus.topolib` | 仓库命名空间 |
| Java package | `com.bandybus.topolib.core` | 源码里的包 |
| Maven `artifactId` | `topolib-core` | 模块/产物名 |

惯例是让它们接近，但**不是同一个东西**。改 Java 包名不会自动改 Maven 坐标；发布后改 `groupId`/`artifactId` 等于换了一个依赖，消费者会找不到。

#### 3.2.8 传递依赖里的坐标

你的 POM 里写：

```xml
<dependency>
  <groupId>com.google.guava</groupId>
  <artifactId>guava</artifactId>
  <version>33.0.0-jre</version>
</dependency>
```

Guava 的 POM 里还会声明它自己的依赖，这些就是**传递依赖**。它们各自有自己的 GAV。

几个关键点：

- `provided` / `test` 通常不传递；
- `optional` 依赖不自动带给消费者；
- `exclusions` 可以按 `groupId`/`artifactId` 排除传递依赖；
- Gradle 的 `api` 会出现在发布的 POM 的 `compile` scope，`implementation` 通常出现在 `runtime` scope；
- Gradle 还可能发布 `.module`（Gradle Module Metadata），它比 POM 多出 variant/capability 信息。

#### 3.2.9 BOM / platform

BOM（Bill of Materials）是一个只有 `dependencyManagement` 的 POM，用来统一版本：

```xml
<dependencyManagement>
  <dependencies>
    <dependency>
      <groupId>com.fasterxml.jackson</groupId>
      <artifactId>jackson-bom</artifactId>
      <version>2.17.0</version>
      <type>pom</type>
      <scope>import</scope>
    </dependency>
  </dependencies>
</dependencyManagement>
```

Gradle：

```groovy
implementation platform('com.fasterxml.jackson:jackson-bom:2.17.0')
// 或者强制：
implementation enforcedPlatform('com.fasterxml.jackson:jackson-bom:2.17.0')
```

BOM 的作用是“别在每个依赖上重复写版本”，不是“引入一个功能库”。

#### 3.2.10 发布坐标：Gradle 的 `maven-publish`

发布时你要明确三件事：

```groovy
publishing {
    publications {
        mavenJava(MavenPublication) {
            groupId = 'com.bandybus.topolib'
            artifactId = 'topolib-forge-1.20.1'
            version = project.version
            artifact tasks.named('jar')
            pom {
                name = 'Topolib Forge'
                description = 'Node topology engine for Minecraft Forge mods.'
                url = 'https://github.com/chencheng2488-del/Bandybus-Topolib'
                licenses { /* ... */ }
                developers { /* ... */ }
                scm { /* ... */ }
            }
        }
    }
}
```

- `publishToMavenLocal`：发到本机 `~/.m2/repository`，只给自己调试；
- `publish`：发到配置的远程仓库；
- Maven Central 还要求签名、sources/javadoc、POM 元数据、groupId 所有权；
- 坐标一旦发布，不要改 `groupId`/`artifactId`；改版本号即可。

#### 3.2.11 不同仓库的坐标长相

| 仓库 | 坐标例子 | 注意 |
|---|---|---|
| Maven Central | `com.google.guava:guava:33.0.0-jre` | 公开、不可变、通常要签名 |
| mavenLocal | `com.bandybus.topolib:topolib-forge-1.20.1:0.2.0-beta.0` | 只在本机，别人拉不到 |
| JitPack | `com.github.User:Repo:Tag` | 从 GitHub 源码构建；tag 必须存在 |
| JitPack 多模块 | `com.github.User.Repo:module:Tag` | 常见坑：根坐标和子模块坐标不一样 |
| GitHub Packages | `com.github.user:artifact:version` | 需要认证和仓库 URL |
| Forge Maven | `net.minecraftforge:forge:1.20.1-47.4.10` | ForgeGradle 专用坐标 |
| CurseForge/Modrinth | 不是 Maven 坐标 | 直接下载 mod jar |

#### 3.2.12 Topolib 的坐标实战

**本地发布**

```bash
./gradlew :topolib-forge-1.20.1:publishToMavenLocal
```

得到：

```text
com.bandybus.topolib:topolib-forge-1.20.1:0.2.0-beta.0
```

消费者：

```groovy
compileOnly "com.bandybus.topolib:topolib-forge-1.20.1:0.2.0-beta.0"
```

**JitPack**

README 写的是：

```groovy
compileOnly "com.github.chencheng2488-del:Bandybus-Topolib:v0.2.0-beta.0"
```

这是“根项目”坐标。Topolib 是多模块仓库，JitPack 对多模块的发布坐标可能是：

```text
com.github.chencheng2488-del.Bandybus-Topolib:topolib-forge-1.20.1:v0.2.0-beta.0
```

**这一点值得核对**：看 JitPack 构建日志和实际发布物，确认消费者应该用根坐标还是子模块坐标。多模块仓库里“根坐标能编译、子模块坐标才包含 jar”是常见坑。

最终以一个独立消费者工程的解析结果为准：用 README 给出的仓库地址和坐标执行依赖解析/编译，并检查解析到的 jar 是否包含需要的 Topolib 类。JitPack 页面显示构建成功，只能证明仓库可以构建，不能单独证明消费者坐标和运行时分发链都正确。

**项目内依赖**

```groovy
api project(':topolib-mc-1.20.1')
```

这是 Gradle 的**项目坐标**，不是外部 Maven 坐标；它不会变成 `com.bandybus.topolib:topolib-mc-1.20.1` 让消费者去下载。Topolib 的做法是把这些 class 并进最终 jar。

#### 3.2.13 排查坐标问题

| 现象 | 可能原因 | 怎么查 |
|---|---|---|
| `Could not find com.foo:bar:1.0` | 仓库没有这个坐标/路径 | 去仓库看 `com/foo/bar/1.0/` |
| `Could not resolve` | 网络/仓库地址/认证 | 检查 `repositories`、代理、凭据 |
| `No matching variant` | Java 版本/attributes 不匹配 | 看 Gradle variant、toolchain |
| `Duplicate class` | 两个坐标带同一个类 | `dependencies`、`exclude`、relocation |
| `NoSuchMethodError` | 运行时版本比编译时旧 | `dependencyInsight`、依赖树 |
| `ClassNotFoundException` | `compileOnly` 运行期没人提供 | 加运行期依赖或让玩家装 jar |
| JitPack 构建失败 | tag 不存在/构建脚本失败 | 看 JitPack 构建日志 |
| SNAPSHOT 不更新 | 缓存 | `--refresh-dependencies` |

常用命令：

```bash
# Maven
mvn dependency:tree
mvn help:effective-pom

# Gradle
./gradlew dependencies --configuration runtimeClasspath
./gradlew dependencyInsight --dependency guava --configuration runtimeClasspath
```

本地缓存位置：

```text
Maven:  ~/.m2/repository/
Gradle: ~/.gradle/caches/modules-2/files-2.1/
```

看到坐标问题时，先去这两个目录确认“文件到底在不在”，比盲改构建脚本快。

### 3.3 POM 最小例子

```xml
<project xmlns="http://maven.apache.org/POM/4.0.0">
  <modelVersion>4.0.0</modelVersion>
  <groupId>com.example</groupId>
  <artifactId>demo</artifactId>
  <version>1.0.0</version>

  <properties>
    <maven.compiler.release>17</maven.compiler.release>
  </properties>

  <dependencies>
    <dependency>
      <groupId>com.google.guava</groupId>
      <artifactId>guava</artifactId>
      <version>33.0.0-jre</version>
      <scope>compile</scope>
    </dependency>
  </dependencies>
</project>
```

### 3.4 Maven 生命周期

常用阶段：

```text
validate → compile → test → package → verify → install → deploy
```

| 阶段 | 做什么 |
|---|---|
| `compile` | 编译主代码 |
| `test` | 跑测试 |
| `package` | 打成 jar |
| `install` | 安装到本机 `~/.m2/repository` |
| `deploy` | 发布到远程仓库 |

命令：

```bash
mvn compile
mvn test
mvn package
mvn install
mvn deploy
mvn dependency:tree
```

### 3.5 Maven 依赖范围

| Maven scope | 类比 Gradle | 说明 |
|---|---|---|
| `compile` | `implementation`/`api` | 默认，编译+运行+传递 |
| `provided` | `compileOnly` | 编译需要，运行由容器/别人提供 |
| `runtime` | `runtimeOnly` | 编译不需要，运行需要 |
| `test` | `testImplementation` | 仅测试 |
| `system` | 不推荐 | 本地路径依赖 |
| `import` | `platform` | 只用于 BOM 导入 |

### 3.6 传递依赖与冲突

- 你依赖 A，A 依赖 B，B 就是**传递依赖**。
- 两个依赖带了不同版本的同一个库，就是**依赖冲突**。
- Maven 默认“最近者胜”；Gradle 默认“版本高者胜”。
- 解决方式：`exclude`、`resolutionStrategy`、BOM/`platform`。

### 3.7 本地仓库与远程仓库

- 本地仓库：`~/.m2/repository`（Windows：`C:\Users\<你>\.m2\repository`）。
- 远程仓库：Maven Central、公司 Nexus、JitPack、GitHub Packages。
- `mvn install` 把 jar 放进本地仓库；`mvn deploy` 发到远程。
- Gradle 的 `mavenLocal()` 读的就是 `~/.m2/repository`。

### 3.8 SNAPSHOT

`1.0.0-SNAPSHOT` 表示“开发中的可变版本”，每次构建可能不同。正式发布不要用 SNAPSHOT。

Topolib 用 `0.2.0-beta.0`，是预发布，不是 SNAPSHOT。

### 3.9 Maven vs Gradle

| 维度 | Maven | Gradle |
|---|---|---|
| 配置 | XML `pom.xml` | Groovy/Kotlin DSL |
| 风格 | 约定优先 | 可编程、灵活 |
| 速度 | 一般 | 增量/缓存通常更快 |
| 生态 | 老牌，广 | Android/新项目常用 |
| 学习曲线 | 简单但死板 | 灵活但概念多 |
| Topolib | 消费者用 Maven 坐标 | 自己用 Gradle 构建 |

---

## 4. GitHub 入门

### 4.1 Git 与 GitHub 的区别

- **Git**：版本控制工具，管理提交历史。
- **GitHub**：托管 Git 仓库的网站 + 协作功能（PR、Issue、Actions、Release）。

类比：Git 是“存档系统”，GitHub 是“云存档 + 多人协作平台”。

### 4.2 最常用的 Git 命令

```bash
git clone https://github.com/user/repo.git
git status
git switch -c feature/foo
git add path/to/file
git commit -m "feat: add foo"
git push -u origin feature/foo
```

拉取/推送：

```bash
git fetch origin
git pull --rebase origin main
git push -u origin feature/foo
```

看历史：

```bash
git log --oneline --decorate
git diff
git show <commit>
```

### 4.3 分支、远程、HEAD

- `main`：主分支。
- `origin`：默认远程名，通常指向 GitHub。
- `origin/main`：远程主分支的本地引用。
- `HEAD`：当前提交/分支。
- `detached HEAD`：不在任何分支上（切 tag 时常见）。

### 4.4 PR（Pull Request）

流程：

```text
fork/clone → 建分支 → 提交 → push → 开 PR → CI + review → merge
```

PR 是“请把我的分支合并进主分支”的请求。合并前通常要求：

- CI 通过；
- 至少一个 review；
- 没有冲突。

### 4.5 GitHub Actions

Actions 是 GitHub 的 CI/CD。一个 workflow 例子：

```yaml
name: ci
on: [push, pull_request]

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '21'
      - uses: gradle/actions/setup-gradle@v4
      - run: ./gradlew build
```

对应概念：

| YAML | 含义 |
|---|---|
| `on` | 什么时候触发 |
| `jobs` | 有哪些任务 |
| `runs-on` | 用哪台机器 |
| `steps` | 步骤 |
| `uses` | 用现成 action |
| `run` | 执行命令 |
| `env` | 环境变量 |
| `strategy.matrix` | 多组合批量跑 |

Topolib 的 `ci.yml` 有 9 个 job，覆盖 core + 多个 MC/加载器；`build.yml` 和它重复，是当前要收的点。

### 4.6 Tag、Release、Release Notes

- **tag**：固定指向某个提交，如 `v0.2.0-beta.0`。
- **Release**：GitHub 上的一次发布，可附 jar 和说明。
- **Release Notes**：面向用户的变更说明。
- **Changelog**：仓库里的结构化变更记录。

### 4.7 分支保护与 Required Checks

GitHub 可以设置：

- 不能直接 push `main`；
- 合并 PR 前必须通过指定 CI（required status checks）；
- 必须 review。

如果 CI 红了还能合并，CI 就只是装饰。改 workflow 名字/删 workflow 前，先确认 branch protection 引用的是哪个 check。

### 4.8 常见 GitHub 概念

| 概念 | 解释 |
|---|---|
| Issue | 任务/bug 记录 |
| Fork | 复制别人的仓库到自己账号 |
| Upstream | 你 fork 的原始仓库 |
| Code Review | 合并前人工审查 |
| Dependabot | 自动提依赖升级 PR |
| CODEOWNERS | 指定某些目录的 reviewer |
| LFS | 大文件存储 |
| GitHub Packages | GitHub 的包仓库（Maven/npm 等） |
| GitHub Pages | 静态网站托管 |

---

## 5. Java 生态地图

### 5.1 仓库/分发平台

| 平台 | 用途 |
|---|---|
| **Maven Central** | 最主流的 Java 依赖仓库 |
| **Gradle Plugin Portal** | Gradle 插件仓库 |
| **JitPack** | 从 GitHub tag 按需构建 jar |
| **GitHub Packages** | GitHub 自带包仓库 |
| **CurseForge / Modrinth** | Minecraft 模组分发平台 |

Topolib 的 README 用 JitPack：

```groovy
compileOnly "com.github.chencheng2488-del:Bandybus-Topolib:v0.2.0-beta.0"
```

### 5.2 Minecraft 模组加载器

| 加载器 | 常见版本 | 特点 |
|---|---|---|
| Forge | 1.7.10–1.20.1 | 老牌，生态大 |
| NeoForge | 1.20.2+ | Forge 分支，1.21+ 主流 |
| Fabric | 1.14+ | 轻量，启动快 |

表中的版本范围用于介绍加载器生态，不等于 Topolib 已实现或承诺支持这些版本。当前仓库的具体实现和验证状态请以 ADAPTERS.md 为准。

加载器负责：

- 读 `mods.toml` / `fabric.mod.json`；
- 创建类加载器；
- 加载 mod；
- 触发生命周期事件；
- 提供注册表、网络、能力等 API。

### 5.3 Mappings、混淆、reobf

Minecraft 生产 jar 的类名是混淆的（如 `a`、`b`）。开发时用可读名（`BlockPos`、`Level`）。**Mappings** 就是翻译字典：

- Mojang Official：官方映射；
- Parchment：额外参数名；
- Yarn：Fabric 常用；
- MCP：旧 Forge 常用。

发布 Forge 1.12–1.16 时，通常要 **reobf**：把开发名改回生产名。`reobfJar` 就是做这个。

### 5.4 Mixin、jarJar、Capability

| 概念 | 解释 |
|---|---|
| **Mixin** | 在字节码层面打补丁，不改原源码 |
| **jarJar** | 把依赖 jar 嵌套进自己的 jar，Forge 机制 |
| **Capability** | 方块/物品对外提供的能力接口（能量、流体、物品等） |
| **Access Transformer** | 放宽访问权限（private → public） |
| **Data Pack / Resource Pack** | 数据/资源包，JSON 驱动 |

Topolib 不直接用 Mixin；它通过 `ResourceStorage` 适配器把其他模组的容器接进来。

### 5.5 客户端/服务端

- **Dedicated Server**：独立服务器，没有客户端界面。
- **Integrated Server**：单人游戏内置服务器。
- **Client/Server 分离**：客户端代码不能在服务端类里直接引用，否则 dedicated server 会崩。

Topolib 把 `TopolibServer`、`client/*` 分开，就是为了这个。

### 5.6 NBT、SavedData、Registry

| 概念 | 解释 |
|---|---|
| **NBT** | Minecraft 的键值数据格式（`CompoundTag`） |
| **SavedData** | 存档里的自定义数据表 |
| **Registry** | 游戏注册表（方块、物品、实体等） |
| **BlockEntity** | 方块实体，存方块状态以外的数据 |
| **Menu/Screen** | 服务端菜单 + 客户端界面 |

Topolib 的 `TopolibSavedData` 就是把拓扑数据塞进 `SavedData`。

---

## 6. Topolib 实际构建流程

### 6.1 `./gradlew build` 做了什么

以 `topolib-forge-1.20.1` 为例：

```text
1. 读 settings.gradle，确定有哪些模块
2. 读 build.gradle，应用插件（java-library、legacyforge、maven-publish）
3. 解析依赖：graph/api/core/mc
4. 编译 Java（core 用 Java 8，适配器用 17）
5. 跑测试（core/api/graph）
6. 打 jar
7. 把 graph/api/core/mc 的 class 并进 forge jar
8. reobfJar（Forge 生产名）
9. 产出 BandyBus_Topolib_1.20.1-Forge-<ver>.jar
```

### 6.2 为什么 forge jar 要并 class

Forge 的模块层只认带 `mods.toml` 的 jar；普通依赖 jar 在运行时可能不可见，表现为：

```text
NoClassDefFoundError: com/bandybus/topolib/mc/world/StorageResolver
```

所以 Topolib 在 `jar` 任务里把底层模块的 `sourceSets.main.output` 直接并进来，玩家只装一个 jar。

### 6.3 发布与消费

```bash
./gradlew :topolib-forge-1.20.1:publishToMavenLocal
```

消费者：

```groovy
compileOnly "com.bandybus.topolib:topolib-forge-1.20.1:0.2.0-beta.0"
```

运行期：玩家安装 `BandyBus_Topolib_1.20.1-Forge-<ver>.jar`。

### 6.4 CI 在做什么

`.github/workflows/ci.yml` 的 job 本质上是：

```text
checkout → setup JDK → setup Gradle → ./gradlew <task>
```

多版本就是多组 JDK + 多组 Gradle 命令。旧适配器在自己的目录里跑自己的 wrapper。

---

## 7. 常见错误对照表

| 错误 | 常见原因 | 排查方向 |
|---|---|---|
| `NoClassDefFoundError` | 运行时缺类/依赖没打进 jar | 依赖范围、jar 合并、classloader |
| `ClassNotFoundException` | classpath 里没有这个类 | 依赖坐标、mods 目录、模块层 |
| `NoSuchMethodError` | 编译时库版本比运行时新 | 依赖冲突、版本范围 |
| `UnsupportedClassVersionError` | Java 版本太低 | 编译目标/运行 JDK |
| `Could not resolve` | 仓库/网络/坐标错 | `repositories`、GAV、代理 |
| `Duplicate class` | 两个 jar 带同一个类 | `exclude`、relocation、jarJar |
| `Mixin apply failed` | 目标类/方法变了 | mappings、refmap、MC 版本 |
| `reobfJar failed` | 映射/ForgeGradle 不匹配 | mappings、插件版本 |
| `runServer` 退出 | 没接受 EULA | `run/eula.txt` 写 `eula=true` |
| `Permission denied: ./gradlew` | 没有执行权限 | `chmod +x gradlew` |
| `Could not find or load main class` | main 类/classpath 错 | `java -cp`、jar manifest |
| 依赖冲突 | 同一库多个版本 | `dependency:tree`、`resolutionStrategy` |

---

## 8. 推荐学习路径

### 第 1 阶段：Git + Java 基础

- `git clone/status/add/commit/branch/push`
- `javac`/`java`/`jar tf`
- package、classpath、jar、异常、集合

练习：克隆 Topolib，跑 `git log --oneline`，用 `jar tf` 看构建产物。

### 第 2 阶段：Gradle

- `settings.gradle` / `build.gradle`
- 插件、仓库、依赖配置
- 任务、`build`/`test`/`clean`
- wrapper、多模块

练习：跑 `./gradlew :topolib-core:test`，改一个测试看它失败/通过。

### 第 3 阶段：Maven 概念

- GAV、POM、scope
- 本地/远程仓库
- 传递依赖、冲突、BOM

练习：看 Topolib README 的 JitPack 坐标，理解 `compileOnly` 的作用。

### 第 4 阶段：GitHub / CI

- PR、review、branch protection
- Actions：`on`/`jobs`/`steps`/`uses`/`run`
- matrix、artifact、cache

练习：读 `.github/workflows/ci.yml`，说出每个 job 在验证哪个版本。

### 第 5 阶段：Minecraft 生态

- Forge/NeoForge/Fabric
- mappings、reobf、Mixin、jarJar
- client/server、NBT、SavedData、Registry

练习：读 `topolib-forge-1.20.1/build.gradle`，找出 `jar` 任务和 `reobfJar`。

### 第 6 阶段：Topolib 架构

- graph/api/core/mc/loader 分层
- 为什么 core 是 Java 8
- 为什么 sourceSet 拼接要 CI 保护
- 为什么 `Topology` 要拆

练习：读 [CODE_REVIEW_2026-11-30.md](./CODE_REVIEW_2026-11-30.md) 的 P0/P1。

---

## 9. 术语速查

完整版见 [GLOSSARY.md](GLOSSARY-draft-2026-11-30.md)。先记住这 12 个：

| 术语 | 一句话 |
|---|---|
| GAV | Maven 坐标：`groupId:artifactId:version` |
| POM | Maven 的项目描述文件 |
| wrapper | 固定 Gradle 版本的启动器 |
| sourceSet | Gradle 的源码分区 |
| classpath | JVM 去哪里找类 |
| 传递依赖 | 依赖的依赖 |
| scope / configuration | 依赖在哪个阶段可见 |
| CI/CD | 自动构建/测试/发布 |
| PR | 请求合并分支 |
| tag / release | 发布标记 / 发布页 |
| mappings | 混淆名 ↔ 可读名的字典 |
| reobf | 发布前把开发名改回生产名 |

---

## 10. 一句话总结

- **Java**：源码 → 字节码 → jar → JVM 运行。
- **Gradle/Maven**：自动下载依赖、编译、测试、打包、发布。
- **Maven 坐标**：整个生态的“依赖地址”。
- **GitHub**：Git 仓库托管 + PR + Actions + Release。
- **Minecraft 生态**：加载器 + mappings + reobf + Mixin/jarJar + 客户端/服务端分离。
- **Topolib**：用 Gradle 构建，发布一个自包含 Forge jar；消费者 `compileOnly`，玩家运行期安装。
