# 橡木楼梯凹槽 GameTest 回归与接缝侧视探针（2026-12-24）

- **自动化回归**：`FluidV1CompatFeaturesGameTests.oakStairTroughDrainsOnlyThroughFrontGap`（`serial_fluidV1Compat`）复刻三面单层橡木楼梯 U 形槽 + 前方缺口，真实 `FluidBucketCompat.use` 倒 1 桶水后 tick 60：
  - 7 个楼梯壁格均保持 `WATERLOGGED=false` 且 cell 体积 < 1e-6；
  - 楼梯壁外侧 7 个邻格体积 < 1e-6；
  - 槽心、缺口、前出口三格体积均 > 0.05；
  - 区域总水量保持 `1.0 ± 0.02`。
- **动态接缝侧视探针**：`FluidPlaytestSceneProbe` 接缝夹具新增侧向机位 `fluid_playtest_seam_side.png`（stage 467，x+6.0/y+3.0/z+1.0，yaw=90），与正视 `fluid_playtest_seam_front.png`、俯视 `fluid_playtest_seam_top.png` 形成多角度证据；stage 463/467 日志两排高程仍为 0.700/0.350，客户端 payload 与服务端一致。
- **验证**：
  - 客户端探针 `runClient`：`exit=0`，`BUILD SUCCESSFUL in 1m 3s`，`exit waiting for chunks stage=651 unready=225` → `exit requested stage=674 chunksReady=true`，59 张 `fluid_playtest_*.png` 全部写入（含 `seam_side.png`）。
  - 完整 GameTest（`run/screenshots` 归档对应 `run/logs/fluid-v1-s102-gametest.log`）：`292 GAME TESTS COMPLETE IN 46.34 s`，`serial_fluidV1Compat:0 (30 tests)` 全部通过，唯一失败仍是主树并行 binding 未提交改动对应的旧测试 `inorganicDropUsesTraceWithoutFabricatingAnOrgan`。
  - 中间一次 GameTest 运行出现已知不稳定项 `chunkUnloadReloadPreservesEntityFields`，重跑通过，日志另存 `run/logs/fluid-v1-s102-gametest-flake.log`。
  - 归档：`run/logs/fluid-v1-s102-playtest-scene.log`、`run/screenshots/fluid_playtest_*.png`。
- **仍待用户实机确认**：动态视角下接缝观感、熔岩慢流手感、图 11 整体熔岩表现仍建议实机复测。
