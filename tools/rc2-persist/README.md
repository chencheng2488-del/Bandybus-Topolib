# rc.2 验收辅助脚本

这些是 rc.2 持久化/重启验收时用的脚本，保留了可复跑的最小实现；**验收结论以
`RC2_PERSISTENCE.md` / `SELFTEST.md` 的记录为准**，脚本只用于重跑。

| 文件 | 用途 |
|---|---|
| `rc2_persist_one.ps1` | 按版本跑两阶段：Phase A 开 selftest 写节点并停服，Phase B 重启读档，抓 `Topolib loaded N nodes from save` |
| `rc2_persist_lib.ps1` | PowerShell RCON 早期实现（现主要用 Python 版） |
| `rc2_rcon.py` | 最小 RCON 客户端：`python rc2_rcon.py 127.0.0.1 25576 topolib "topolib stats"` |
| `rc2_nbt_parse.py` | 解析拓扑 `.dat`（gzip NBT），列出节点/连接数 |
| `rc2_inspect_nbt.py` | 快速检查 `.dat` 里是否含测试类型字符串 |

前提：

- Windows；Python 3；各模块 run/ 目录已初始化。
- `rc2_persist_one.ps1` 里的仓库根 `D:\JavaYY\InfWh Transplant\libraries\Topolib`
  是写死的，换机器要改 `$root`。
- 脚本会启动/停止对应版本的 Gradle `runServer`，跑之前确认端口未被占用。

用法：

```powershell
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass -Force
$env:RC2_KEYS='neo1204'
.\rc2_persist_one.ps1
```
