# 当前状态

> 更新时间：2026-12-06

## 1.0.0（已发布）

- `1.0.0-rc.1` 已发布：22 个 jar，tag `v1.0.0-rc.1`。
- `1.0.0` 已发布：23 个 jar（含 Forge 1.6.4），SHA256 见 Release。  
  https://github.com/chencheng2488-del/Bandybus-Topolib/releases/tag/v1.0.0
- 1.0.0 已完成：
  - GUI/Stack 方向 **16/16**：每个版本真实客户端点击 `Stack: src` ->
    `/topolib stackmode` -> 服务端回包 -> 截图。证据 `../evidence/RC2_EVIDENCE.md`。
  - 持久化 **22/22**：真实停服重启，启动日志
    `Topolib loaded N nodes from save`。证据 `../evidence/RC2_PERSISTENCE.md`。
- 1.21.1 Forge：完整线（GUI/网络/Stack/过滤/链接器），见 `./SELFTEST.md`。
- 1.6.4 Forge：工具链/服务端/命令/存档/发现/GUI/网络/链接器/过滤器界面
  均已完成（真实客户端）。

## 仓库

`D:\JavaYY\InfWh Transplant\libraries\Topolib`

## 版本矩阵

逐版本证据与缺口以 [VERSION_MATRIX.md](./VERSION_MATRIX.md) 为准；不再在本文件
维护重复矩阵。

## 文档入口

- 交接：`../../AGENTS.md`
- 版本与证据：`./VERSION_MATRIX.md`、`./SELFTEST.md`
- rc.2：`../releases/history/RC2_HANDOFF.md`、`../evidence/RC2_EVIDENCE.md`、`../evidence/RC2_PERSISTENCE.md`
- 1.6.4 / 1.21.1 启动方式：各自目录的 `../../README.md`

## 历史材料

- `docs/archive/`：旧审查、旧基准、草稿。
- `../releases/history/RC1_BUILD_STATUS.md`、`../releases/history/RELEASE_NOTES_1.0.0-rc.1.md`、`../releases/history/KNOWN_ISSUES.md`
  是 rc.1 的阶段性记录；rc.2 的状态以本文件和 `RC2_*` 为准。
