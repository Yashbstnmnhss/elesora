# 流体系统 v1 · S58 合成/产物滞留反应锚点（2026-12-23）

- `LiquidAnchorReaction` 新增 retain 合成路径：
  - `resolveSynthesis` 收集 `retain=true` 且非 `reservoir_only` 的锚点，按 `a/b` 解析反应物物种，产物组成由两反应物元素计数合并并规范化为 `GasSubstance.of(table, counts)` 对应物种；
  - 对同一 v1 cell 中同时存在两反应物的位置，按 `fraction(anchor, T)` 与 `ExtractionRules.equilibriumRatio()` 计算产物抑制因子 `max(0, 1 - load / equilibrium)`（`load = product / (first + second)`，同物种按 `first/2` 限速）；
  - 每 tick 同步扣减反应物并增加产物（同物种扣 `2*extent`），保持 cell 温度，提交 v1 账本并标记变化位置；产物滞留达到平衡后反应自然停住，排空产物后当 tick 恢复。
- 强化 `FluidV1ReactionGameTests.adjacentHotLiquidReactionVaporizesVolatileSide`：
  - 逐 tick 记录反应物/产物气体，断言 20 tick 内反应物严格递减、气体严格递增、不存在“停滞两 tick 后跳变”；
  - 吸收上方产物气体后继续 5 tick，断言反应物继续减少、气体重新增加。
- 新增 `FluidV1SynthesisGameTests.retainedProductStallsAndResumesAfterDrain`（batch `serial_fluidV1Synthesis`）：使用 retain 锚点与 `ExtractionRules(0.2, 1.0, 2.0)`，12 tick 后产物增长停滞（最后 3 步增量 < 0.01），排空产物后下一 tick 反应物继续下降且产物重新生成；通过。
- 退场旧链用例：
  - `ExtractionGameTests.retainedProductStallsAndResumesAfterDrain`
  - `LiquidReactionProgressGameTests.reactionConsumesReactantProducesGasAndResumesAfterProductRemoval`（删除只剩该用例的文件）
  - `LiquidGameTests.openLiquidsReactAfterMixing`（其公开用例与私有 attempt 辅助一并删除）
  - 均由上述 v1 产物滞留/恢复与相邻开放液体反应测试覆盖；清理未用 import。
- GameTest：`324 GAME TESTS COMPLETE IN 1.149 min`，`39 required tests failed`（S57 稳定基线 42 → 39，无新增失败；`serial_fluidV1Reaction` / `serial_fluidV1Synthesis` 均通过）。日志 `run/logs/fluid-v1-s58-gametest.log`。
