# 流体系统 v1 · S57 自然原版流体边界反应与含水叶隙透气（2026-12-23）

- `LiquidGeometry` 抽出 `faceOpen(state, level, pos, direction)` 的 4×4 形状面采样；`openFraction` 仍只在 `WATERLOGGED=true` 时使用它。新增 `LiquidGasAccess.canVent(level, pos)`：优先 `FieldManager.gasPassage`，否则要求上方无碰撞且 `faceOpen(UP) > 0`；`LiquidEvaporation` 与 `LiquidAnchorReaction` 统一使用，使含水楼梯等叶隙空腔能向空气侧排汽。
- `FluidServerRuntime` 流动几何：`world.cell(pos)` 为空的任意原版 `LiquidBlock`（非 `SubstanceLiquidBlock`）位置容量视为 `0`，防止 v1 流动覆盖/写入天然水/熔岩原版边界（天然边界仅作反应接触侧）。
- `LiquidAnchorReaction` 扩展到自然原版边界与 `reservoir_only`：
  - 由 `FluidRules.anchors` 建立 `item -> fluid` 映射，解析反应锚点的接触侧流体 id；
  - 非 `reservoir_only` 锚点可用同格/相邻 v1 cell 或相邻天然原版流体边界作为接触侧（边界存在时接触量取 `volatileAvailable`）；`reservoir_only` 锚点仅允许天然原版流体边界；
  - 挥发侧仍只从当前 v1 cell 扣除并等量注入上方气体节点。
- `V1LiquidBlockGuardMixin` 的守卫扩大为 `v1Related`（自身或 6 邻存在 v1 cell），取消原版 `LiquidBlock` 的 `onPlace`/`neighborChanged`/`randomTick`/`updateShape`，避免天然熔岩/水紧邻 v1 含水几何或投影液块时触发原版黑曜石/圆石反应或 vanilla tick。
- 新增 `FluidV1BoundaryReactionGameTests`（batch `serial_fluidV1BoundaryReaction`，3 tests 全过）：
  - `naturalLavaBoundaryVaporizesWaterCell`：含水楼梯 v1 水 cell 紧邻天然熔岩块 → 水 cell 减少、上方气体等量增加、天然熔岩仍是熔岩；
  - `naturalWaterBoundaryVaporizesLavaCell`：v1 熔岩 cell 紧邻天然水块 → 熔岩 cell 减少、气体等量增加、天然水仍是水（`reservoir_only` 锚点路径）；
  - `waterloggedVoidReactionVentsThroughOpenShape`：含水楼梯空腔内水+熔岩混合 → 水汽化进入上方气体、熔岩守恒、邻格无泄漏。
- 退场旧链：`VanillaInteropGameTests.naturalLavaReactsThroughTheDataDrivenAnchor`、`naturalWaterReactsThroughTheHotAnchor`、`WaterloggedLayersGameTests.waterloggedVoidRunsReactionAnchors`；均由上述 v1 边界/含水反应测试覆盖，无未用 import。
- GameTest：`326 GAME TESTS COMPLETE IN 1.075 min`，`42 required tests failed`（S56 稳定基线 45 → 42；首轮偶发既有无关项 `batchHeatAccountingScanCount`/`ambientRelaxConservesLedger`/`x15_16EmptySideRealUnloadReload`，重跑稳定 42 无新增）。日志 `run/logs/fluid-v1-s57-gametest.log`。
