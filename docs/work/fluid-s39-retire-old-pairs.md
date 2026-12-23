# 流体系统 v1 · S39 退场 3 个旧链多物种载体用例（2026-12-23）

退场均有 v1 等价覆盖的旧链用例并清理未用 import：

| 旧链用例 | 文件 | v1 等价覆盖 |
|---|---|---|
| `aTwoSpeciesCellSurvivesTheBreakUnchanged` | `LiquidPlaceBreakGameTests.java` | `FluidV1LayeringGameTests`（两物种 cell 存/读与多层投影）+ `brokenWaterloggedStairsReleasesProjectedWater` |
| `breakingWetCellKeepsEverySpeciesAndVariant` | `R06IdentityCarrierGameTests.java` | `FluidV1LayeringGameTests`（多物种组成经 NBT save/load 保留、重建双层视图） |
| `immiscibleSpeciesStackInsideTheVoid` | `WaterloggedLayersGameTests.java` | `FluidV1LayeringGameTests`（默认规则自然分相 layers）+ `FluidV1WaterloggedGameTests` |

GameTest：`333 GAME TESTS COMPLETE IN 32.95 s`，`63 required tests failed`（66 → 63，失败集合精确减少上述 3 个，无新增；`serial_fluidV1*` 全部通过）。日志 `run/logs/fluid-v1-s39-gametest.log`。
