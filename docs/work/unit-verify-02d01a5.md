# 单测复核 02d01a5（2026-12-21）

状态：隔离 worktree 全量运行 `gradlew test`，只读复核 + 文档记录。基线 `HEAD 02d01a5`（不含主目录未提交液体改动）。

## 运行与输出

命令：`.\gradlew.bat test --console=plain`（完整日志 `C:\Users\yang\AppData\Local\Temp\opencode\unit-02d01a5.log`）

```
EXIT=1
1318 tests completed, 17 failed, 1 skipped
BUILD FAILED in 9m 10s
suites=279 tests=1318 failures=17 skipped=1
```

对比：`244e890` 上为 1318/26failed；`1e45567` 修 8 条夹具、`02d01a5` 修 D12 后剩 17。

## 17 条失败逐项

| 类别 | 数量 | 测试 |
|---|---|---|
| D11 质量期望常量漂移 | 16 | `H1WbConservationDiagnosticsTest`×4、`H1WbVariantMassChainTest`×4、`H1WbAccountancyOwnershipTest`×5、`VariantMassTest.heavierVariantWeighsMore`、`H1DropVariantMassTest.variantCoreCountDoesNotChangeMassOrMoles`、`RefactorIdentityConservationTest.oreInclusionsTransferBySpeciesAndMixturePreservesVariants` |
| A7 依赖方向基线 | 1 | `PackageDependencyBaselineTest.productionReverseEdgesAreARecordedSubset`：8 条新 `materialize/* -> content`（`CraftingAllocation`、`CraftingInventoryOutput`、`FoodReturnInventory`、`FormIngredientSource`、`FormUnitCalibration`、`IngredientInventoryBalance`、`InstanceMass`、`PlayerIngestion` 均 import `content.ElesoraComponents`） |

更正：上一轮记录 D11 为 14 条，实际为 16 条；本轮更正 `docs/BUGS.md` 与 `docs/work/unit-test-baseline-244e890.md` 的计数，结论不变。

## A7 证据与交接

`src/test/resources/refactor/package-dependency-baseline.txt` 已登记 21 条既有 `materialize/* -> content` 边（如 `FormThermal`、`LiquidCarrier`），测试规则为"既有例外只能减少，新增反向边不允许"。A7 的 8 条是 `add: plasma`（374fe43）新增文件引用 `ElesoraComponents` 的 `DeferredRegister` 持有者；按 `AGENTS.md` "`DeferredRegister` 只出现在 `content`" 不能把注册移入 `materialize`，普通模型不能自行改写基线或设计共享组件访问层。已追加到 `docs/H1-HANDOFF.md`，给出最小事实与两个候选方向（迁移共享组件访问/明确基线策略），待强模型/用户裁决。

## 覆盖

scope `verify-02d01a5`：工作记录、BUGS 行、H1-HANDOFF 追加段、`PackageDependencyBaselineTest`、被点名 8 个源文件，由 `audit-coverage.ps1 -Record/-DeclareComplete` 登记。
