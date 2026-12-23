# 流体系统 v1 · S10 客户端实机渲染验证记录（2026-12-23）

状态：**已完成一次真实客户端启动、默认 finite 世界激活、v1 payload 收包与俯视/侧视截图验证，并验证真实服务器 tick 的垂直流动**。本轮未发现水格叠画/全黑/缺失，但截图仅覆盖受控样品场景，仍需用户在实际玩法中确认动画、移动和更多交互；其余原版适配器、旧链退场、客户端性能仍待后续。

基线 `HEAD d3f9bd3`。

## 1. 本轮新增

- `presentation.client.FluidV1SceneProbe`：仅 `ELESORA_FLUID_V1_SCENE` 环境变量启用的客户端实机探针：
  - 在单人存档的 integrated server 上通过 `FluidServerRuntime.commit` 放置 4 个 v1 样品：
    - 静态 full 1.0 水格；
    - 静态 partial 0.5 水格；
    - 静态 `WATERLOGGED` 楼梯（空腔容量 0.25）；
    - 顶部 `full` 自由下落水柱（透明屏障围栏、底部石面）用于验证真实服务器 tick 流动；
  - 用不可见 `Blocks.BARRIER` 围住前三个静态样品，避免截图时流动；这**只影响探针样品场景，不代表游戏关闭流动**；
  - 固定客户端探针的白天/晴朗天气并隐藏 GUI/聊天以稳定截图；不修改世界 `doDaylightCycle` gamerule；
  - 等待 `LiquidViewPayload` 到达客户端 `LiquidFieldState` 后，分别从俯视和侧面抓取 `run/screenshots/fluid_v1_top.png`、`fluid_v1_side.png`，并退出客户端；
  - 通过服务器线程日志检查下落水柱位置/投影体积/状态。

## 2. 实机运行证据

运行命令（使用从主目录存档复制后删除所有旧流体数据的 `fluidv1` 世界，避免旧世界守卫）：

```text
$env:ELESORA_QUICKPLAY='fluidv1'
$env:ELESORA_FLUID_V1_SCENE='1'
$env:ELESORA_SCENE_EXIT='1'
.\gradlew.bat runClient --offline --console=plain
```

结果：`exit=0`，`BUILD SUCCESSFUL in 35s`。

关键日志（`run/logs/fluid-v1-s10-client.log`）：

```text
fluid v1 enabled: dimension=minecraft:overworld cells=0 transaction=0 ruleHash=-2039914840885289964
fluid v1 default finite: mode=FINITE_NEW dimension=minecraft:overworld cells=0 transaction=0
fluid v1 scene: setup status=Status[active=true, cells=4, transactionId=673, managedCells=4, ...] full=1.0 partial=0.5 stairs=0.25 voidCap=0.25 fullState=Block{minecraft:water}[level=0] partialState=Block{minecraft:water}[level=4] ...
fluid v1 scene: client top cells=4 stateCells= ...v=1.0 water=true ...v=0.5 water=true ...v=0.25 water=true ...
fluid v1 scene: flow topEmpty=true topVol=0.0 bottomVol=1.0 bottomState=Block{minecraft:water}[level=0] topState=Block{minecraft:air} ...
fluid v1 scene: screenshot fluid_v1_top.png requested ...
fluid v1 scene: fluid_v1_top.png written: ...
fluid v1 scene: screenshot fluid_v1_side.png requested ...
fluid v1 scene: fluid_v1_side.png written: ...
fluid v1 scene: cleanup status=Status[active=true, cells=0, transactionId=678, managedCells=0, ...]
```

### 2.1 渲染截图观察

截图同时复制到 `run/screenshots/fluid_v1_top.png` 和 `run/screenshots/fluid_v1_side.png`：

- **俯视图**：石平台上的 4 个 v1 液体格均可见，无全黑/无 HUD/无叠画白块；waterlogged 楼梯上可见水填充，3 个静水样品与石面边界清晰。
- **侧视图**：
  - partial 0.5 样品为约半格高的蓝色水体；
  - full 1.0 样品为满格高水体；
  - 下落水柱最终在底部表现为满格高水体（对应 `topEmpty=true bottomVol=1.0`）；
  - `WATERLOGGED` 楼梯的水体限制在楼梯空腔内，没有溢出到相邻空气或石面。
  - 水面颜色显示为生物群系水色（渲染器对 `water=true` 继续采用既有 `waterTint` 逻辑），不是日志里的派生 `#A25E91`；这是保暖兼容既有水体观感的结果，不是全黑或缺失。

### 2.2 关于“停止时间/不流动”

- 探针为了稳定截图，对**三个静态样品**加了不可见 `BARRIER` 围壁，因此它们不会横向/向下流动；这是探针夹具行为。
- 同一场景中另放了一根无阻挡水柱；实际服务器 tick 运行后日志证明它从顶部下落到底部：

```text
flow topEmpty=true topVol=0.0 bottomVol=1.0 bottomState=Block{minecraft:water}[level=0] topState=Block{minecraft:air}
```

  即 finite 模式真实 `ServerTickEvent` → `FluidServerRuntime.tick` → `LiquidWorldTicker` 流动链是工作的。
- 探针仅在 setup 时调用 `level.setDayTime(6000L)` 和 `setWeatherParameters(20000000, 0, false, false)` 让截图处于白天/无雨；没有修改 `doDaylightCycle`，也没有停止时间或拦截正常的 `ServerTickEvent`。退出后清理了样品 cell。

## 3. 已知边界/未验证

1. 本轮截图是受控探针场景，不是自然海洋/河流长距离流动、玩家实际挖放、移动中连续视角或 GUI/窄屏 tooltip 验收；仍建议用户亲自开新世界体验。
2. 客户端探针使用从旧存档复制并去掉旧流体文件的本地测试世界（`run/saves/fluidv1`，不入库）；实际新世界默认 finite 路径此前已由 GameTest 启动日志验证。
3. 未做逐像素自动对比或截图基准；没有客户端性能/内存/网络带宽测量；近玩家全量快照目前仍在每 2 tick 推送，后续需按区块增量优化。
4. 其余适配器（炼药锅/瓶子/农田/实体/船/海绵/灭火/熔岩/滴水石/气泡柱/钓鱼/压力破裂）、有限模式气体/热账持久化、旧链清理和 smoke-server 仍未完成。

## 4. 客户端探针代码说明

- 仅当环境变量 `ELESORA_FLUID_V1_SCENE` 存在时生效，不影响普通客户端启动；
- 不写回服务器账本以外的持久状态；测试世界/截图/日志均在忽略的 `run/` 目录；
- 生产代码只新增该探针，未改 S9 payload/渲染器核心逻辑；用户实际体验如发现水面高度、颜色或透明度问题，应优先检查该场景之外的真实世界/群落/区块边界。
