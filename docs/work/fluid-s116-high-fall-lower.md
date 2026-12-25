# 高空落水经中间平台跌落到下层（2026-12-25）

- `LiquidFlowSystem` 重力流 residual 改为 `min(sourceVolume * 0.5, FULL / (LEVELS * 2))`。旧逻辑在上方已有液体时按 `min(sourceVolume, 0.0625)` 保留 residual，sourceVolume <= 0.0625 的薄水膜会把全部体积留在原格，request 为 0，导致水停在中间平台无法继续下落。
- 新增单测 `thinCellUnderUpperLiquidStillDrainsDownward`：上方 0.01、本格 0.05、下方为空时，下方收到 0.025，总量守恒 0.06。
- `highFall` 客户端夹具调整为窄高台（x -1..1, z -2..1, y=-1）、单格中间石柱（x0,z2,y=-5）、下层石地面（x -2..2, z -2..8, y=-8，带橡木楼梯障碍）及外围 barrier，继续逐 tick 记录 top/column/ledge/lower/total/cells 并截图。
- 客户端探针实测 `run/logs/fluid-v1-s116-playtest-scene.log`：
  - `tick=0 top=1.0 cells=1`
  - 末段 `tick=148 top=0.00616 column=[0.000,0.000,0.000,0.000,0.001] ledge=0.00164 lower=0.98442 total=1.0 cells=38`，水已穿过中间平台到达下层且总量守恒。
  - `runClient exit=0`，`BUILD SUCCESSFUL in 1m 11s`，`exit requested stage=844 chunksReady=true`，80 张 `fluid_playtest_*.png` 全部正常写入（无小于 1KB 的空图）。
- 逐帧截图：`run/screenshots/fluid_playtest_high_fall_01/03/05/09/13/19/29/43/58/68/88/118/148.png`。
- 完整 GameTest：`292 GAME TESTS COMPLETE IN 26.68 s`，全部通过，`gametest_exit=0`；日志 `run/logs/fluid-v1-s116-gametest.log`。
- 说明：探针证明多级落差衔接与守恒，实机整体观感（高台水幕/中间平台/下层落点、地面倒水、熔岩慢流与图 11）仍建议用户实机复测确认。
