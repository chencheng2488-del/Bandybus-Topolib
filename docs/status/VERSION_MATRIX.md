# Topolib 版本 / 加载器清单

> 更新：2026-12-06 · 正式版 `1.0.0`（已发布，23 个适配器 jar）
>
> rc.2（2026-12-06）：GUI/Stack 方向 16/16、持久化 22/22（真实停服重启）已完成，
> 见 `../evidence/RC2_EVIDENCE.md` / `../evidence/RC2_PERSISTENCE.md`。Forge 1.21.1 已补齐完整 GUI/网络/
> Stack/过滤/链接器；Forge 1.6.4 已接通客户端 GUI/网络/链接器，仅剩过滤器 UI。
>
> 这份表回答两件事：**当前承诺支持什么**，以及**还计划补什么**。
> 不把“规划”画成“已支持”。

## 图例

| 符号 | 含义 |
|---|---|
| ✅ | 代码、构建、服务端自测 + 真实客户端/网络已验证（或该版本无客户端需求） |
| 🟡 | 服务端线可用；GUI/网络/链接器或客户端未完成 |
| ☐ | 计划支持，尚未开始 |
| ⛔ | 明确放弃：平台没有可用的标准 API，不再投入 |
| — | 当前不计划该组合 |

## Forge

| MC | 加载器 | 状态 | 当前证据 / 缺口 |
|---|---|---|---|
| 1.6.4 | Forge | ✅ | Java8/Gradle2.14 + MCP 8.11 重混淆链路；FML 加载、core 自测、真实 `/topolib here/scan/stats`、区块/右键/拆除发现、WorldSavedData 存档、链接器物品注册、`/topolib link` 真实建链 OK（nodes=4 networks=1）通过；2026-12-06 真实客户端 GUI/网络通过（`screen_open` -> `[CHAT] gui requested` -> `client_screen=GuiTopolib164` -> `ping 0 64 0` + 截图 `docs/gui-1.6.4-forge.png`）；链接器客户端右键路径通过（`linker ... result=OK`，截图 `docs/gui-linker-1.6.4-forge.png`）；过滤器界面/Stack 方向通过（`filter_set ... allowTypes=[sink]`，`stackmode=SOURCE`，截图 `docs/gui-filter-1.6.4-forge.png`、`docs/gui-direction-1.6.4-forge.png`）；完整 NBT DataStore 重启后方向/过滤仍保留 |
| 1.7.10 | Forge | ✅ | 服务端、发现、链接器物品、GUI、SimpleNetworkWrapper、真实客户端过滤回包；链接器真实鼠标通过（`result=OK`，截图 `docs/gui-linker-1.7.10-forge.png`） |
| 1.12.2 | Forge | ✅ | Botania 真实容器消费者；GUI/网络/命令/存档可用；rc.2 补 Stack 方向按钮/`stackmode`/`State.stackDirection` 回包与截图（真实客户端 + 服务端） |
| 1.16.5 | Forge | ✅ | 服务端自测 + 独立服务器真实客户端 `/topolib test` + SetFilter 回包；rc.2 补 Stack 方向按钮/`stackmode`/`State.stackDirection` 回包与截图 |
| 1.18.2 | Forge | ✅ | 服务端/存档/命令/自测 + 真实客户端 GUI/SetFilter 回包；rc.2 补 Stack 方向与链接器真实鼠标（`result=OK`，截图 `docs/gui-linker-1.18.2-forge.png`） |
| 1.19.2 | Forge | ✅ | 服务端/存档/命令/自测 + 真实客户端 GUI/SetFilter 回包；rc.2 补 Stack 方向与链接器真实鼠标（`result=OK`，截图 `docs/gui-linker-1.19.2-forge.png`） |
| 1.20.1 | Forge | ✅ | 参考实现；Ars 消费者；GUI/网络/链接器完整；2026-12-06 Ars 附属 1.0.0 编译 + 生产服务器回归通过（`settlements=837`、`nodes=32`） |
| 1.21.1 | Forge | ✅ | Forge 52.1.21：独立服务端 + 本地真实客户端；GUI/网络/Stack 方向/8 字段过滤/链接器已通过（`stackmode=SOURCE` 快照 `stackDirection=SOURCE`，`filter_set allowTypes=[sink]`，客户端 `useItemOn` 两次右键 -> 服务端 `linker ... -> OK`，`网络 1 / 节点 2`）；截图 `docs/gui-stack-1.21.1-forge.png`、`docs/gui-linker-1.21.1-forge.png`。多资源物品容器真实通过；标准流体 ⛔ 明确放弃（平台无 IFluidHandler/FluidStack/FluidTank） |

## Fabric

| MC | 加载器 | 状态 | 当前证据 / 缺口 |
|---|---|---|---|
| 1.14.4 | Fabric | — | 不计划 |
| 1.16.5 | Fabric | ✅ | 存档/命令/自测 + 发现/链接器；真实客户端 GUI/SetFilter 与链接器真实鼠标（`result=OK`，截图 `docs/gui-linker-1.16.5-fabric.png`）。多资源物品容器真实通过；标准流体 ⛔ 明确放弃（Fabric API 0.42.0+1.16 无 Transfer API） |
| 1.18.2 | Fabric | ✅ | 服务端/存档/发现/命令/自测 + 真实客户端 /topolib test + SetFilter 回包/截图；链接器真实鼠标通过（`result=OK`，截图 `docs/gui-linker-1.18.2-fabric.png`）；消费者未验收 |
| 1.19.2 | Fabric | ✅ | 服务端/存档/发现/命令/自测 + 真实客户端 /topolib test + SetFilter 回包/截图；链接器真实鼠标通过（`result=OK`，截图 `docs/gui-linker-1.19.2-fabric.png`）；消费者未验收 |
| 1.20.1 | Fabric | ✅ | 真实客户端 `/topolib test` + SetFilter 回包 |
| 1.21.1 | Fabric | ✅ | 真实客户端 `/topolib test` + SetFilter 回包 |

## NeoForge

| MC | 加载器 | 状态 | 当前证据 / 缺口 |
|---|---|---|---|
| 1.20.1 | NeoForge | ✅ | 复用 Forge 1.20.1 层；服务端/存档/重载自测 + 真实客户端 GUI/命令打开；过滤消费者通过（`filter_consumer=true denied=0 allowed=3`） |
| 1.20.4 | NeoForge | ✅ | NeoForge 20.4.253：服务端、存档、发现、链接器、GUI、payload 过滤回包；真实客户端验证通过；rc.2 补 Stack 方向按钮/`stackmode`/`State.stackDirection` 回包与截图 |
| 1.20.6 | NeoForge | ✅ | NeoForge 20.6.144：服务端、发现、链接器、GUI、payload 过滤回包；真实客户端 + 无障碍引导自动跳过；rc.2 补 Stack 方向按钮/`stackmode`/`State.stackDirection` 回包与截图 |
| 1.21.1 | NeoForge | ✅ | 服务端/存档/发现/命令/自测/payload/GUI/链接器；真实回包已验证，消费者待接 |
| 1.21.4 | NeoForge | ✅ | NeoForge 21.4.161：服务端、发现、链接器、GUI、payload 过滤回包；真实客户端验证通过；rc.2 补 Stack 方向按钮/`stackmode`/`State.stackDirection` 回包与截图 |
| 1.21.8 | NeoForge | ✅ | NeoForge 21.8.57：服务端、发现、链接器、GUI、payload 过滤回包；真实客户端验证通过；rc.2 补 Stack 方向按钮/`stackmode`/`State.stackDirection` 回包与截图 |
| 1.21.11 | NeoForge | ✅ | NeoForge 21.11.48：服务端、Identifier payload、发现、链接器、GUI、过滤回包；真实客户端验证通过（测试前关闭 onboardAccessibility）；rc.2 补 Stack 方向按钮/`stackmode`/`State.stackDirection` 回包与截图 |
| 26.1.2 | NeoForge | ✅ | NeoForge 26.1.2.115：服务端、Identifier payload、发现、链接器、GUI、过滤回包；真实客户端验证通过（测试前关闭 onboardAccessibility）；rc.2 补 Stack 方向按钮/`stackmode`/`State.stackDirection` 回包与截图 |
| 26.2 | NeoForge | ✅ | NeoForge 26.2.0.95：服务端、发现、链接器、GUI、过滤回包；真实客户端验证通过；rc.2 补 Stack 方向按钮/`stackmode`/`State.stackDirection` 回包与截图，并恢复自动截图（`gameRenderer.mainRenderTarget()`） |
| 26.3 | NeoForge | ✅ | NeoForge 26.3.0.119：服务端、发现、链接器、GUI、过滤回包；真实客户端验证通过；rc.2 补 Stack 方向按钮/`stackmode`/`State.stackDirection` 回包与截图（鼠标左键常量 26.3 改为 1） |
| 26.1.2 / 26.2 / 26.3 | NeoForge | ✅ | 三条 26.x 线均已完成真实客户端 GUI/网络验证 |

## 当前开发顺序

1. ✅ rc.2 GUI/Stack 方向 16/16、持久化 22/22
2. ✅ Forge 1.21.1 完整线（GUI/网络/Stack/过滤/链接器）
3. ✅ Forge 1.6.4 GUI/网络/链接器（真实客户端）
4. ▶ Forge 1.6.4 过滤器界面 UI（唯一剩余功能项）
5. 1.0.0 正式版打包与发布

## 多资源 StackStorage 验收（独立于单资源）

| 加载器 / MC | 物品容器 | 流体容器 | 证据 |
|---|---|---|---|
| Forge 1.12.2 | ✅ 真实箱子 | ✅ 真实 FluidTank + 方块发现 | `container_discovery`, `fluid_transport`, `fluid_discovery` |
| Forge 1.16.5 | ✅ 真实箱子 | ✅ 真实 FluidTank | `container_discovery`, `fluid_transport` |
| Forge 1.18.2 | ✅ 真实箱子 | ✅ 真实 FluidTank | `container_discovery`, `fluid_transport` |
| Forge 1.19.2 | ✅ 真实箱子 | ✅ 真实 FluidTank | `container_discovery`, `fluid_transport` |
| Forge 1.20.1 | ✅ 真实箱子 | ✅ 真实 FluidTank | `item_ok`, `fluid_ok`, `fluid_discovery_ok` |
| Forge 1.21.1 | ✅ 真实箱子 | ⛔ 明确放弃：平台无 IFluidHandler | `STACKTEST1211 moved=3` |
| Fabric 1.16.5 | ✅ 真实箱子 | ⛔ 明确放弃：平台无 Transfer API | `container_discovery=true` |
| Fabric 1.18.2 | ✅ 真实箱子 | ✅ 真实 tank | `tank_transport=true` |
| Fabric 1.19.2 | ✅ 真实箱子 | ✅ 方块发现 + 双 tank | `tank_transport=true` |
| Fabric 1.20.1 | ✅ 真实箱子 | ✅ 方块发现 + 双 tank | `tank_transport=true` |
| Fabric 1.21.1 | ✅ 真实箱子 | ✅ 方块发现 + 双 tank | `tank_transport=true` |
| NeoForge 1.20.1 | ✅ 真实箱子 | 🟡 直接 tank 搬运；方块发现未验收 | `container_discovery`, `fluid_transport` |
| NeoForge 1.20.4 | ✅ 真实箱子 | ✅ 直接 tank | `container_discovery`, `fluid_transport` |
| NeoForge 1.20.6 | ✅ 真实箱子 | ✅ 真实 FluidTank | `fluid_transport=3` |
| NeoForge 1.21.1 ~ 26.3 | ✅ 真实箱子 | ✅ 直接 tank（26.3 用 transfer API） | `fluid_transport=3` |

过滤：源/目标 `denyResources` 有真实断言（`source_filter_moved=0`）。

## 明确放弃的平台能力

| 版本 | 放弃的能力 | 原因 |
|---|---|---|
| Forge 1.21.1+ | 标准流体容器 | 1.21.1 服务端 jar 中没有 `IFluidHandler`、`FluidStack`、`FluidTank`，没有可对接的标准流体 capability；只保留物品容器支持 |
| Fabric 1.16.5 | 标准流体容器 | 实际依赖 `fabric-api 0.42.0+1.16` 不包含 Transfer API（无 `FluidVariant` / `Storage`）；只保留物品容器支持 |

说明：

- 这里的“放弃”是放弃**标准流体 API 兼容**，不是删除已完成的物品能力。
- 若以后指定某个具体流体模组的自定义接口，可以另做适配，但不再承诺平台标准兼容。
- Fabric 1.18.2 不属于“无 API”：Transfer API 存在，事务视图已修复，真实双 tank 搬运通过，状态 ✅。

## 说明

- “✅”只代表清单里写明的验收范围，不代表所有消费者场景都跑过。
- “🟡”不能用“完整适配器”对外描述。
- 新增版本时必须先有：构建、服务端自测、真实客户端/网络验证（如果该版本有 GUI/网络）；否则最多标 🟡。
- 公开 API 冻结在 0.2.0 系列；新增适配器不改变核心 API。
> rc.1 采用分阶段验收：22 个版本构建/selftest，4 个代表 GUI，核心/1.20.1 持久化；
> rc.2 已补 GUI 16/16 与持久化 22/22（真实停服重启），见 `../evidence/RC2_EVIDENCE.md`、
> `../evidence/RC2_PERSISTENCE.md`。

