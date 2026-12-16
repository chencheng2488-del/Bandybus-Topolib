# JitPack

Topolib 已发布到 JitPack，tag：`v1.0.4-fix`（内容对应 1.0.0 Release 的 23 个适配器 jar，补写 manifest 版本）。

## 仓库配置

```groovy
repositories {
    maven { url 'https://jitpack.io' }
}
```

## 适配器依赖

```groovy
dependencies {
    // 以 Forge 1.20.1 为例
    modImplementation 'com.github.chencheng2488-del.Bandybus-Topolib:topolib-forge-1.20.1:v1.0.4-fix'
}
```

全部模块：

```text
topolib-api
topolib-core
topolib-graph
topolib-forge-1.6.4 / 1.7.10 / 1.12.2 / 1.16.5 / 1.18.2 / 1.19.2 / 1.20.1 / 1.21.1
topolib-fabric-1.16.5 / 1.18.2 / 1.19.2 / 1.20.1 / 1.21.1
topolib-neoforge-1.20.1 / 1.20.4 / 1.20.6 / 1.21.1 / 1.21.4 / 1.21.8 / 1.21.11 / 26.1.2 / 26.2 / 26.3
```

## 纯 Java 模块

```groovy
dependencies {
    implementation 'com.github.chencheng2488-del.Bandybus-Topolib:topolib-api:v1.0.4-fix'
    implementation 'com.github.chencheng2488-del.Bandybus-Topolib:topolib-core:v1.0.4-fix'
    implementation 'com.github.chencheng2488-del.Bandybus-Topolib:topolib-graph:v1.0.4-fix'
}
```

## 构建方式

- `topolib-graph/api/core`：JitPack 上从源码构建并发布。
- 23 个适配器：从 GitHub Release `v1.0.0` 下载正式 jar，通过 `jitpack-modules/` 的
  `maven-publish` 模块发布；不依赖旧 ForgeGradle 工具链，因此 1.6.4~1.19.2 也能提供。
- 适配器 artifact 是正式 reobf jar；ForgeGradle/ModDevGradle 的依赖重映射会处理，
  已用 Ars Nouveau 附属验证编译通过。

## 限制

- JitPack tag 是 `v1.0.4-fix`（不是 `v1.0.0`），因为 `v1.0.0` 的 JitPack 构建缓存无法刷新。
  内容与 1.0.0 Release 一致。
- 1.6.4 的 JitPack 产物是正式 reobf jar，不提供 deobf 开发包；源码构建仍需本地
  `libs/` + Gradle 2.14。
- JitPack 首次构建较慢，之后有缓存。
