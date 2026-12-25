# 地面倒水分步扩散（2026-12-25）

- `LiquidFlowSystem` 对角扩散要求至少一个正交中间格已有液体且共享面开放；粗水洼回退 outlets 仅允许通过“两个中间格都已湿”的对角格，避免首 tick 同时铺满 3x3 并向平面外扩散。
- 地面倒水实测：`tick=0 center=1.0 cells=1` → `tick=2 center=0.5 cardinal=0.5 diagonal=0.0 cells=5`（十字）→ `tick=6 center=0.1406 cardinal=0.4297 diagonal=0.4297 cells=9`（3x3）→ 收敛每格 1/9。
- 新增单测 `singleSourceWetsCardinalsBeforeDiagonals`，原 `singleSourceStopsAtCoarsePuddleInsteadOfThinFilm` 等全部通过。
- 逐帧截图：`run/screenshots/fluid_playtest_ground_pour_01/03/05/09/13/19/29/48.png`（67 张探针图正常写入）。
- 验证：`runClient exit=0`，`BUILD SUCCESSFUL in 1m 3s`；完整 GameTest `292 GAME TESTS COMPLETE`，`serial_fluidV1Compat:0 (30 tests)` 通过，仅并行 binding 旧测试失败；日志 `run/logs/fluid-v1-s112-playtest-scene.log`、`run/logs/fluid-v1-s112-gametest.log`。
