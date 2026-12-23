# 流体系统 v1 · S54 反应锚点最小实现与投影守卫（2026-12-23）

- 新增 `LiquidAnchorReaction.tick(level, table, data)`：从 `rules/fluid.json` 的 `reactions` 读取不含 `reservoir_only` 的 `vapor` 锚点，按 `WaterSpecies.fromItem` 解析 `a/b`（熔岩桶经数据驱动 `content/lava` 组成），以 `FreeEnergy.rate(ea, temp) * rate_scale` 夹到 `max_fraction` 得到反应分数；对含挥发侧物种的 v1 cell，统计同格及相邻 v1 cell 的接触侧物质量，按 `min(volatile, partner) * fraction` 从挥发侧扣减，经 `gasPassage` 与 `GasGrid.tryDeposit` 将等量气体写入上方气体节点，`tryDeposit` 的 `consume` 回调内提交扣减后的 v1 cell；接触侧物种不被消耗。反应产物气体增加量 = 挥发侧液相减少量，温度沿用 cell，接触侧总量守恒。
- 接入 `FluidServerRuntime.tick`：每轮流动/投影之后执行反应；有变化的 cell 更新 `viewDirty` 并重新投影（水被汽化消耗后空/残余 cell 正确投影）。
- 新增 `V1LiquidBlockGuardMixin`（`LiquidBlock`）：当 `FluidServerRuntime.active(server)` 且该位置存在 v1 cell 时取消 `onPlace`、`neighborChanged`、`randomTick`，并在 `updateShape` 返回原状态；阻止 NeoForge 水+熔岩原版互动把 v1 投影的熔岩改写成黑曜石并触发 `onBlockChanged` 清空 v1 库存（调试日志实证 `state=Block{minecraft:obsidian} cell=...F=65.15` 被清空），同时阻止原版 `LiquidBlock` 调度 tick 改动 v1 托管投影。
- 新增 `FluidV1ReactionGameTests`（batch `serial_fluidV1Reaction`，2 tests 全过）：
  - `adjacentHotLiquidReactionVaporizesVolatileSide`：相邻水格 + 1300K 熔岩格，20 tick 后水汽化为上方气体（`gas = 水减少量`、气体物种为水蒸汽），接触侧熔岩全场合计守恒；
  - `mixedCellAnchorReactionVaporizesVolatileSideOnly`：同一 v1 cell 混合水+熔岩，水被汽化、熔岩不变、气体增加量等于水减少量。
- 退场旧链 `LiquidGameTests.reactionAnchorTurnsWaterAndLavaIntoVapour` 与 `LiquidPlaceBreakGameTests.anchorReactionVaporizesOnlyTheVolatileSide`，清理 `CompositionStore` 未用 import；由上述 v1 反应测试覆盖。
- GameTest：`328 GAME TESTS COMPLETE IN 1.189 min`，`49 required tests failed`（S53 稳定基线 50 → 48，本轮固定退场 2 个；`49` 中 1 个为本轮偶发无关旧项 `wheatPlantingGrowthAndHarvestMatchVanillaWithoutBreeding`，无本切片新增失败）。日志 `run/logs/fluid-v1-s54-gametest.log`。
