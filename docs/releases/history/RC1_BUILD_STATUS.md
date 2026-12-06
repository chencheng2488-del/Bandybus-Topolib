# 1.0.0-rc.1 构建清单

> 历史：这是 rc.1 的构建清单（2026-12-05）。rc.2 的状态与证据见 STATUS.md、VERSION_MATRIX.md、RC2_*.md。

日期：2026-12-05  
状态：23 个适配器全部构建成功。

完整 jar 与 SHA256 见 [`rc1_jars.json`](../../../rc1_jars.json)。1.7.10 同时产出 `-dev.jar`，发布时只用非 `-dev` 包。

## Forge

| 版本 | 结果 | jar |
|---|---|---|
| 1.6.4 | ✅ | `topolib-adapter-forge-1.6.4/build/libs/BandyBus_Topolib_1.6.4-Forge-1.0.0-rc.1.jar` |
| 1.7.10 | ✅ | `topolib-adapter-forge-1.7.10/build/libs/BandyBus_Topolib_1.7.10-Forge-1.0.0-rc.1.jar` |
| 1.12.2 | ✅ | `topolib-adapter-forge-1.12.2/build/libs/BandyBus_Topolib_1.12.2-Forge-1.0.0-rc.1.jar` |
| 1.16.5 | ✅ | `topolib-adapter-forge-1.16.5/build/libs/BandyBus_Topolib_1.16.5-Forge-1.0.0-rc.1.jar` |
| 1.18.2 | ✅ | `topolib-adapter-forge-1.18.2/build/libs/BandyBus_Topolib_1.18.2-Forge-1.0.0-rc.1.jar` |
| 1.19.2 | ✅ | `topolib-adapter-forge-1.19.2/build/libs/BandyBus_Topolib_1.19.2-Forge-1.0.0-rc.1.jar` |
| 1.20.1 | ✅ | `topolib-forge-1.20.1/build/libs/BandyBus_Topolib_1.20.1-Forge-1.0.0-rc.1.jar` |
| 1.21.1 | ✅ | `topolib-forge-1.21.1/build/libs/BandyBus_Topolib_1.21.1-Forge-1.0.0-rc.1.jar` |

## Fabric

| 版本 | 结果 | jar |
|---|---|---|
| 1.16.5 | ✅ | `topolib-fabric-1.16.5/build/libs/BandyBus_Topolib_1.16.5-Fabric-1.0.0-rc.1.jar` |
| 1.18.2 | ✅ | `topolib-fabric-1.18.2/build/libs/BandyBus_Topolib_1.18.2-Fabric-1.0.0-rc.1.jar` |
| 1.19.2 | ✅ | `topolib-fabric-1.19.2/build/libs/BandyBus_Topolib_1.19.2-Fabric-1.0.0-rc.1.jar` |
| 1.20.1 | ✅ | `topolib-fabric-1.20.1/build/libs/BandyBus_Topolib_1.20.1-Fabric-1.0.0-rc.1.jar` |
| 1.21.1 | ✅ | `topolib-fabric-1.21.1/build/libs/BandyBus_Topolib_1.21.1-Fabric-1.0.0-rc.1.jar` |

## NeoForge

| 版本 | 结果 | jar |
|---|---|---|
| 1.20.1 | ✅ | `topolib-neoforge-1.20.1/build/libs/BandyBus_Topolib_1.20.1-NeoForge-1.0.0-rc.1.jar` |
| 1.20.4 | ✅ | `topolib-neoforge-1.20.4/build/libs/BandyBus_Topolib_1.20.4-NeoForge-1.0.0-rc.1.jar` |
| 1.20.6 | ✅ | `topolib-neoforge-1.20.6/build/libs/BandyBus_Topolib_1.20.6-NeoForge-1.0.0-rc.1.jar` |
| 1.21.1 | ✅ | `topolib-neoforge-1.21.1/build/libs/BandyBus_Topolib_1.21.1-NeoForge-1.0.0-rc.1.jar` |
| 1.21.4 | ✅ | `topolib-neoforge-1.21.4/build/libs/BandyBus_Topolib_1.21.4-NeoForge-1.0.0-rc.1.jar` |
| 1.21.8 | ✅ | `topolib-neoforge-1.21.8/build/libs/BandyBus_Topolib_1.21.8-NeoForge-1.0.0-rc.1.jar` |
| 1.21.11 | ✅ | `topolib-neoforge-1.21.11/build/libs/BandyBus_Topolib_1.21.11-NeoForge-1.0.0-rc.1.jar` |
| 26.1.2 | ✅ | `topolib-neoforge-26.1.2/build/libs/BandyBus_Topolib_26.1.2-NeoForge-1.0.0-rc.1.jar` |
| 26.2 | ✅ | `topolib-neoforge-26.2/build/libs/BandyBus_Topolib_26.2-NeoForge-1.0.0-rc.1.jar` |
| 26.3 | ✅ | `topolib-neoforge-26.3/build/libs/BandyBus_Topolib_26.3-NeoForge-1.0.0-rc.1.jar` |

## 构建备注

- 1.12.2：清理模块 `.gradle`/`build`，`--max-workers=1`，JDK 8。
- 1.6.4：无 wrapper，使用 Gradle 2.14 + JDK 8。
- 1.7.10：wrapper 需要 JDK 25（RetroFuturaGradle 插件 class 69）。
- 1.20.4 / 1.20.6：NeoForged 仓库不可达；在模块仓库中把 Maven Central 放到前面，并把 `log4j-slf4j2-impl` 固定到已缓存的 `2.19.0`，`log4j-api/core` 固定到 `2.11.2`。
