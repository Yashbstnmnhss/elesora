# 全量单测基线（HEAD 244e890，2026-12-21）

状态：隔离 worktree 内运行 `gradlew test`；修复 8 个夹具变体越界失败，未改生产代码。基线 `HEAD 244e890`（主目录未提交液体改动不在内）。

## 第一次全量运行

命令：`.\gradlew.bat test --console=plain`（输出 `C:\Users\yang\AppData\Local\Temp\opencode\unit-baseline.log`）

```
EXIT=1
1318 tests completed, 26 failed, 1 skipped
BUILD FAILED in 10m 53s
suites=279 tests=1318 failures=26 skipped=1
```

`git diff --stat 374fe43..HEAD -- src/main` 为空：26 个失败在本次会话开始时的基线 `374fe43`（`add: plasma`）即全部存在，非本会话改动引入。

## 第一次运行的 26 个失败分类

| 簇 | 数量 | 测试 | 判定 |
|---|---|---|---|
| A. `Unknown element variant` / 夹具变体越界 | 8 | `LiquidBatchTest`×7、`H1DropFormMolTest`×1 | 测试自建 `ElementTable`（seed 1234）使用 `variantId` 3..7，但未设置 `IsotopeParameters`，默认 `max_variants=3` 只生成 0..2；`HeatCapacity` → `CompoundMetrics` → `ElementMass.mass` 校验变体后抛错。**已修**：两类 `@BeforeAll` 设 `IsotopeParameters(8,8,0.6,0.95,0.01,0.25,1.0,0.2)`、`@AfterAll` 恢复。窄跑 `tests=13 failures=0` |
| B. 质量模型期望常量漂移 | 16 | `H1WbConservationDiagnosticsTest`×4、`H1WbVariantMassChainTest`×4、`H1WbAccountancyOwnershipTest`×5、`VariantMassTest`×1、`H1DropVariantMassTest`×1、`RefactorIdentityConservationTest`×1 | 期望值按旧质量公式（如 10.0、28.0、56.0、6451200.0），当前 `ElementMassModel.DEFAULT = (base=10, cohesionFactor=2, coreFactor=0.01)` 且变体质量取 `IsotopeGenerator` 生成的 `variant.coreCount()`，实际值如 10.4、28.28、63.28；`withVariant(core)` 不再改变 `molarMass`。属 plasma 提交改变的模型与旧测试契约冲突，**需要强模型/合同裁决**（质量标定），普通模型不改常量 |
| C. 单测源码断言漂移 | 1 | `H1R7GasFormulaDisplayTest.java:111` 要求 `FormThermal` 含 `FieldManager.absorbGas(level, pos,` | plasma 改造后该调用已不存在（`FormThermal.java` 现用 `GasFormula.parse` / 身份路径）；断言陈旧，记录不改 |
| D. 依赖方向基线 | 1 | `PackageDependencyBaselineTest.java:58` 8 条新反向边 `materialize/* -> content` | 8 个新文件（`CraftingAllocation`、`CraftingInventoryOutput`、`FoodReturnInventory`、`FormIngredientSource`、`FormUnitCalibration`、`IngredientInventoryBalance`、`InstanceMass`、`PlayerIngestion`）import `content.ElesoraComponents`；baseline 未登记亦未迁移组件，记录为架构发现 |
| 合计 | 8 + 16 + 1 + 1 | 26 | |

## 夹具修复后

对剩余 8 个失败类窄跑（`--tests` 8 个类，输出 `unit-remaining.log`）：

```
31 tests completed, 18 failed
suites=8 tests=31 failures=18
```

即总失败 **26 → 18**，全部为 B/C/D 类。

## 结论与边界

- 全量单测基线为 **1318 tests / 26 failed / 1 skipped**（HEAD 244e890，干净 worktree）；8 个夹具类修复后预计 1318 / 18 failed，未再做第二次全量运行确认（时间成本高）；单类窄跑证据见上。
- 未修改任何 `src/main`、数据或生产规则；仅改 `LiquidBatchTest`、`H1DropFormMolTest` 两个测试的夹具设置。
- 18 条剩余失败不在本轮修复范围：B 类涉及质量模型契约（强模型/用户裁决），C 类为陈旧的源码文本断言，D 类为架构反向边基线。
- 主目录未提交液体改动未纳入；`gradlew build` / `runGameTestServer` / smoke 本轮未运行。
- 后续：`1e45567` 修 A 类（8 条），`02d01a5` 修 C 类 D12（1 条）；`02d01a5` 全量复核为 `1318 tests / 17 failed / 1 skipped`（B 类 16 + D 类 1），见 `docs/work/unit-verify-02d01a5.md`。
