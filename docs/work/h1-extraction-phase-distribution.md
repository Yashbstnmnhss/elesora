# H1 普通模型任务：ExtractionReactionTest 真实 PhaseDistribution 集成案例（2026-12-22）

状态：只补纯计算单测，未改生产代码。基线 `HEAD 3e15583` 隔离 worktree（主目录未提交改动不在内）。

## 任务来源

`docs/H1-IMPLEMENTATION.md:227`："在现有 ExtractionReactionTest 外加真实 PhaseDistribution 集成案例。记录每层 amounts、整格 atomMoles、气相增加量，覆盖两侧汽化、同物种二聚、规则顺序互换。禁止用整数 mixture 替代 mol。若相同输入顺序改变结果，移交 H3。"

## 新增测试

`src/test/java/com/agsl/elesora/materialize/liquid/ExtractionReactionTest.java` 原有 4 个测试，新增 2 个（共 6 个）：

1. `phaseDistributionDrivesTwoSidedVaporizationAcrossRuleOrders`
   - 真实调用链 `LiquidReaction.react` → `LiquidLayers.of` → `PhaseDistribution.of`，两相介质 A2（非极性）与 BC（极性）各 4 mol，体积 1.0。
   - 断言 `PhaseDistribution` 与 `LiquidLayers` 均得到 2 层、逐层 amounts 相等且两介质分相；记录每层 amounts。
   - 两条非保留锚点分别 `vapor="a"` 与 `vapor="b"`，正序与反序设置规则；断言两次 `react` 结果完全相等（无顺序依赖）。
   - 实际记录：两层 `A2=4.0`、`BC=4.0`；两侧各 4 mol 全部汽化，剩余液格 `empty` 且体积 0；整格 `beforeAtoms={A=8, B=4, C=4}`、`afterAtoms={}`、`gasIncrease={A2=4, BC=4}`；用 mol 原子账断言 `before = after + gas`（不使用整数 `mixture()`）。
2. `phaseDistributionDrivesSameSpeciesDimerAcrossPartitionedLayers`
   - 两相介质 A2=4、BC=4，溶质 AB=1 按 `PhaseDistribution` 分布到两层；断言两层都含溶质且和为 1，逐层 amounts 与 `LiquidLayers` 一致。
   - 记录分布：层 0 `AB=0.5481297115933337, BC=4.0`；层 1 `A2=4.0, AB=0.4518702884066664`。
   - 同物种二聚锚点 `C,C`（`retain=true`）经 `LiquidReaction.react` 消耗全部 1 mol AB，生成 0.5 mol `A2B2`，两相介质不变、体积不变。
   - 整格 `beforeAtoms=afterAtoms={A=9, B=5, C=4}`，无气相增量；原子账逐元素用 mol 容差核对。

## 运行证据

```
.\gradlew.bat test --tests "com.agsl.elesora.materialize.liquid.ExtractionReactionTest" --console=plain
EXIT=0  BUILD SUCCESSFUL in 2s
TEST-com.agsl.elesora.materialize.liquid.ExtractionReactionTest.xml: tests=6 failures=0 errors=0
```

首次运行因汽化期望按“各剩 2 mol”写错失败（实际两条 `vapor` 锚点各 4 mol 全部汽化）；按实际量修正断言后通过，未改生产代码。

## 边界

- 纯计算测试，`level=null` 时 `LiquidReaction.release` 不执行 `LiquidPhaseChange.deposit`；文中"气相增加量"是由反应前后液相差推导的记录量，不等于真实 `GasGrid` 入账、气场预算或世界落盘。
- 未运行完整 `gradlew test` / `runGameTestServer`（主目录仍有未提交改动，且只改纯单测）。
- 未发现相同输入下规则顺序改变结果，因此未向 H3 提交反例；未使用整数 `mixture()` 代替 mol。
- D11/A7 待裁决项及合并基线快照失败/NPE 证据见 `docs/H1-HANDOFF.md` 与 `docs/work/merged-baseline-verify-2.md`。
