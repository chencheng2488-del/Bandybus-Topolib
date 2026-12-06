# Contributing

## 先看结构

仓库布局、根模块与独立构建的拆分见 [docs/guides/LAYOUT.md](docs/guides/LAYOUT.md)。

## 构建

根项目（Java 21）：

```text
./gradlew build
```

独立构建的旧世代 Forge 适配器（各自目录里执行）：

```text
topolib-forge-1.6.4    Gradle 2.14 + Java 8 + SpecialSource reobf
topolib-forge-1.7.10   ./gradlew build（RFG，Java 25 驱动）
topolib-forge-1.12.2   ./gradlew build（Java 8）
topolib-forge-1.16.5   ./gradlew build（Java 8）
topolib-forge-1.18.2   ./gradlew build（Java 17）
topolib-forge-1.19.2   ./gradlew build（Java 17）
```

1.6.4 的 build 产物是 MCP 名称，必须 reobf 后才能进游戏：

```text
java -jar SpecialSource-1.11.0-shaded.jar -i BandyBus_Topolib_1.6.4-Forge-<ver>.jar \
  -o ...-reobf.jar -m mcp-combined.srg -r
```

## 验收

- 没有日志/截图不算通过；GUI/网络版本必须有真实客户端证据。
- 服务端自测：`TOPOLIB_SELFTEST=true ./gradlew runServer`（按版本）。
- 1.6.4/1.7.10/1.21.1 的特殊启动方式见 `docs/guides/LAYOUT.md` 与对应 README。
- 验收记录写进 `docs/status/SELFTEST.md`，版本矩阵同步
  `docs/status/VERSION_MATRIX.md`。

## 发布

1. 统一版本号（build.gradle / mods.toml / fabric.mod.json / mcmod.info）。
2. 全矩阵构建，1.6.4 单独 reobf。
3. 运行 `tools/rc2-release/collect.ps1` 收集 23 个 jar，生成 SHA256SUMS 与
   `1.0.0_jars.json`（脚本里版本号/输出目录按当前版本改）。
4. 打 tag、GitHub Release、更新 `docs/releases/` 与 `CHANGELOG.md`。

## 不要提交

- `client/`、`server/`、`run/`（本地测试安装）
- `*.log`、`crash-reports/`
- `release/`（发布产物，上传 GitHub Release）
- 用户本地的 `docs/MOD_INTRO_*.md`、`src/clienttest/`、`world_*`
