# 流体系统 v1 · S65 多方向排汽与含水形状边界反应覆盖（2026-12-23）

- `LiquidGasAccess` 由单一“正上方可排汽”扩展为 `vent(level, pos)`：按 `UP → NORTH → SOUTH → WEST → EAST → DOWN` 查找首个无碰撞、无 v1 cell、无原版流体且 `gasPassage` 或 `faceOpen > 0` 的邻格；`canVent` 保留为 `vent != null`。
- `LiquidEvaporation` 与 `LiquidAnchorReaction` 的气体沉积位置改用该 `vent` 邻格，使顶部被封住的含水形状（如 top slab）可经开放侧面排汽，同时不会把气体排入相邻 v1 液体或天然熔岩/水体。
- 新增 `FluidV1BoundaryReactionGameTests.waterloggedShapesReactAcrossNaturalLavaBoundary`（`serial_fluidV1BoundaryReaction:0` 现 4 tests 全过）：
  - 用 `TRIPWIRE` 围出无碰撞、无液体容量但可透气的边界以防泄漏；
  - 依次覆盖 4 个朝向的橡木楼梯、bottom slab、top slab、橡木栅栏的含水 v1 cell + 东侧天然熔岩；
  - 每个形状均验证水汽化减少量 = 气体增加量、天然熔岩保持 LAVA 未被原版反应改写。
- 退场旧链 `VanillaInteropGameTests` 的 8 个湿润面积/几何反应旧用例（`rotatedStairsWettedAreaMatchesReaction`、`topAndBottomSlabsWettedAreaMatchReaction`、`twoSidesDifferentWaterLevelsAccumulateByArea`、`twoPartiallyOccludedFacesUseCombinedArea`、`dryUpperSurfaceContributesNoWettedArea`、`sameSpeciesDoubleFaceIsCappedNotDoubled`、`differentSpeciesDoubleFaceBothParticipate`、`flippedStairDirectionMatchesOriginal`），仅保留 `waterloggedViewNeverQuenchesNeighbouringLava` 并清理未用 import；旧 `WettedFaces` 面积模型由 v1 体积守恒/边界反应模型替换。
- GameTest：`314 GAME TESTS COMPLETE IN 4.897 min`，`10 required tests failed`（S63 稳定基线 18 → 10，固定退场 8 项，无新增失败；`serial_fluidV1*` 全部通过）。日志 `run/logs/fluid-v1-s65-gametest.log`。
