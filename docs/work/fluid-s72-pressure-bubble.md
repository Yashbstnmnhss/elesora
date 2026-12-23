# 流体系统 v1 · S72 密闭容器超压释放与气泡柱投影（2026-12-23）

- 新增 `PressureCompat.tick(level, table, data)` 接入 `FluidServerRuntime.tick`（流动结算后、蒸发前）：
  - 对 `LiquidGeometry.sealed(state)` 且存在 `ContainerRules` 规格的 v1 容器 cell（如炼药锅），按 cell 各物种在 `LiquidVapour.saturationPressure(compound, T)` 取最大饱和蒸气压；
  - 用 `PressureModel.assess(table, content, strength, gasMoles, temperature, freeVolume, gasConstant, volume)` 评估，`strength` 来自 `PressureModel.effectiveStrength(ContainerRulesHolder.specOf(blockId), List.of())`；
  - 超压时按 `BurstPlan` 释放内容：通过 `FluidServerRuntime.spill` 清空容器 cell 并把内容排入相邻格或 `ContentLedger` 环境账（无爆炸伤害、无方块破坏，符合 v1 边界）；未超压则保持原样。
- 新增气泡柱投影支持：
  - `LiquidLevelProjection` 对满格含水 cell 向下查找连续满格 v1 水柱，若底部支撑为 `SOUL_SAND` 则投影 `BUBBLE_COLUMN[DRAG_DOWN=false]`，为 `MAGMA_BLOCK` 则 `DRAG_DOWN=true`，整列连续水格均投影为气泡柱；
  - 清除/退水时 `BubbleColumnBlock` 一并清理；`LiquidGeometry` 将气泡柱视为全容量可替换，避免水流与投影冲突；
  - 新增 `BubbleColumnBlockMixin`：v1 运行时 `BubbleColumnBlock.pickupBlock` 委托 `BucketDispenseCompat.pickup`，防止发射器空桶从气泡柱取水绕过账本。
- `FluidV1CompatFeaturesGameTests` 新增：
  - `sealedCauldronOverpressureReleasesContent`：1400K 密封炼药锅水 cell 超压释放（cell 清空、`ContentLedger` 环境摩尔/体积增量等于原 cell 的 `1/3` 格），300K 冷炼药锅保持不释放；通过；
  - `v1WaterOverSoulSandAndMagmaProjectsBubbleColumns`：灵魂沙上方两层连续 v1 水投影为上升气泡柱，岩浆块上方投影为下降气泡柱；运行记录见 `run/logs/fluid-v1-s72-gametest.log`。
