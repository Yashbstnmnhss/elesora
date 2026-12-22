# 流体系统 v1 · S0 实现记录（2026-12-22）

状态：S0 纯模型/契约/规则字段/旧世界守卫骨架实现；尚未接入世界模拟（S1 才接）。基线 `HEAD 386d8a8`，计划见 `docs/work/fluid-system-v1-plan.md`。按已锁定决策，不修改旧 `ContentField`/`Reservoir`/`SubstanceLiquidBlockEntity`/`NativeLiquidBridge`/`InfiniteWaterSupply` 行为；新世界默认有限水模式与旧世界拒绝逻辑将在 S1 接线。

## 1. 本片新增

### 1.1 规则字段（仅现有 `rules/fluid.json`，不新增顶层目录）

`FluidRules` 新增 `V1` 子记录并保持旧 17 参数构造器/JSON 形状兼容：

- `v1.world`：`finite_water_default=true`、`reject_legacy_worlds=true`、`source_cell_volume=1.0`、`infinite_source_events=false`
- `v1.trace`：`freeze_moles=1e-6`、`freeze_fraction=1e-4`、`thaw_moles=1e-5`、`thaw_fraction=1e-3`
- `v1.water_role`：极性/亲和/内聚/能量权重、`polarity_scale=2.0`、`additional_threshold=0.6`、`max_additional=3`
- `v1.interaction`：`gas_constant=8.314`、`molar_volume=100.0`、`overrides=[]`

原 `FluidRules` 的 16 个组字段保持不变；为避开 `RecordCodecBuilder` 16 字段上限，`mixing`/`immersion`/`v1` 作为平铺的内部 `Extra` map codec 合并，不改变旧 JSON 字段路径。

### 1.2 `materialize.liquid.core`

- `FluidContent`：权威内容 `Map<CompositionData, Double> amounts` + `temperature`；按 `displayOrderKey` 规范排序、过滤 0 量、拒绝空物种/负值/非有限值；提供 `combine`、`withTemperature`、`withAmount`、`atomMoles`、`fraction` 与 codec。**不保存 volume**。
- `VolumeModel`：`molarVolume` = `CompoundMetrics.mass / LiquidProperties.density`（沿用当前液相密度派生标定），`volume(content) = Σ n_i·molarVolume_i`；纯派生、可加和。
- `ThermalModel`：按元素/CompoundMetrics 与 `HeatRules` 派生液相热容；`sensibleHeat = C·T`；`mix` 按热容混合温度并合并物种量，校验 `C·T` 守恒。
- `TracePolicy`：绝对量 + 摩尔分数双阈值，冻结双低/解冻双高滞回；`update(previousFrozen, content)` 返回派生冻结集合，不改写/删除 `FluidContent` 中任何物种；阈值非法（负值、thaw < freeze）由构造器拒绝。
- `FluidProperties`：由元素轴/温度派生密度、粘度、光、运动/浮力、hot 与加权组成 tint；只读视图，不使用整数化 `mixture()`。

### 1.3 `materialize.liquid.equilibrium`

- `WaterRoleResolver`：从候选 `key + CompositionData` 按元素亲和/内聚/能量/极性（带 `polarityScale`）确定性评分；主水取最高分，并列按 key/canonicalKey 排序；额外 water-like 仅收 score ≥ `additional_threshold` 且最多 `max_additional`；空候选抛异常，重复 key 歧义抛异常。
- `WaterRoleSnapshot`：primary/additional 候选 codec，供 S1 写入世界/绑定快照；重载保持确定性。
- `InteractionModel`：元素原语 Hildebrand δ/χ 默认模型（`χ = molar_volume·(δ_a−δ_b)² / (R·T)`，温度越界夹到 ≥1）；数据 calibration override 按 first-match 优先、对称匹配（formula 或 canonicalKey），无匹配回退默认。

### 1.4 `materialize.liquid.world`

- `FluidWorldMode`：当前 `FINITE`，`StringRepresentable`。
- `FluidWorldMetadata`：`schema=1` + `mode` + `rule_hash` codec，`initial(ruleHash)` 默认有限模式，`current()` 校验 schema/mode。
- `LegacyFluidGuard`：只读扫描 `world/data`、`DIM-1/data`、`DIM1/data` 的旧流体/热/环境数据文件（`elesora_fluids.dat`、`elesora_liquid.dat`、`elesora_reservoir_heat.dat`、`elesora_heat_ledger.dat`、`elesora_content_ledger.dat`）；发现旧数据返回 `LEGACY_DETECTED` 与相对路径列表，`inspectOrThrow` 抛出拒绝警告，不删除/不修改旧文件。S0 仅提供纯函数与单测，S1 在服务器加载路径接线。

### 1.5 文档同步

- `docs/systems/07-materialize.md`、`docs/systems/10-vanilla-integration.md`、`docs/UNIFIED-MATTER-PLAN.md`、`docs/DESIGN.md` 在主树存在并行未提交改动；为避免覆盖其他工作，本片未修改这些文档，待整合时再按 S0 契约同步。本记录与 `docs/work/fluid-system-v1-plan.md` 已是当前可查证据。

## 2. 测试与证据

新增测试文件：

```text
src/test/java/com/agsl/elesora/materialize/liquid/core/FluidContentTest.java
src/test/java/com/agsl/elesora/materialize/liquid/core/VolumeModelTest.java
src/test/java/com/agsl/elesora/materialize/liquid/core/ThermalModelTest.java
src/test/java/com/agsl/elesora/materialize/liquid/core/TracePolicyTest.java
src/test/java/com/agsl/elesora/materialize/liquid/equilibrium/WaterRoleResolverTest.java
src/test/java/com/agsl/elesora/materialize/liquid/equilibrium/InteractionModelTest.java
src/test/java/com/agsl/elesora/materialize/liquid/world/LegacyFluidGuardTest.java
src/test/java/com/agsl/elesora/materialize/liquid/FluidRulesV1Test.java
```

定向测试命令：

```text
.\gradlew.bat test --tests "com.agsl.elesora.materialize.liquid.core.*" \
  --tests "com.agsl.elesora.materialize.liquid.equilibrium.*" \
  --tests "com.agsl.elesora.materialize.liquid.world.*" \
  --tests "com.agsl.elesora.materialize.liquid.FluidRulesV1Test" \
  --tests "com.agsl.elesora.materialize.liquid.LiquidPropertiesTest" \
  --tests "com.agsl.elesora.materialize.liquid.HeatCapacityTest" \
  --tests "com.agsl.elesora.materialize.liquid.LiquidRulesTest" \
  --tests "com.agsl.elesora.materialize.liquid.LiquidCalibrationTest" \
  --tests "com.agsl.elesora.materialize.liquid.ExtractionReactionTest" \
  --tests "com.agsl.elesora.refactor.RefactorStageDeltaTest" \
  --tests "com.agsl.elesora.content.DataContractTest" \
  --offline --console=plain
```

结果：`BUILD SUCCESSFUL in 3s`（编译/定向测试全部通过）。

覆盖内容：`FluidContent`/`VolumeModel`/`ThermalModel` 的体积可加性、焓混合守恒、规范排序与 codec；`TracePolicy` 双低冻结/双高滞回/不删量/非法阈值；`WaterRoleResolver` 排序确定性、额外上限、空/歧义候选失败、snapshot codec；`InteractionModel` 对称性、温度依赖与 override 优先；`FluidWorldMetadata`/`LegacyFluidGuard` 新世界/旧文件检测与保留；`FluidRules.V1` 默认合并与旧 `FluidRules` 测试兼容。

完整单元测试套件（同 worktree）：

```text
.\gradlew.bat test --offline --console=plain
1362 tests completed, 28 failed, 2 skipped
BUILD FAILED in 9m 41s
```

失败套件（均不引用 S0 新增类或 `FluidRules`/`fluid.json` 字段，属当前提交基线上已有的漂移/未合并并行修复）：

```text
H1WbVariantMassChainTest (4)
VariantMassTest (1)
DropBiologyBindingTest (1)
H1WbConservationDiagnosticsTest (4)
H1WbMaterialIdentityTest (1)
FieldRulesTest (1)
GasExperimentTest (1)
ElesoraLiquidHandlersTest (2)
LiquidBatchTest (1)
RefactorPortionMathTest (1)
ReservoirHeatTest (1)
H1DropVariantMassTest (1)
H1WbAccountancyOwnershipTest (5)
PackageDependencyBaselineTest (1)
RefactorBiologyWaterTest (1)
RefactorIdentityConservationTest (1)
RefactorVisualTextTest (1)
```

S0 新增/修改相关测试全部通过；上述失败项未修改（不与 S0 文件重叠，不据其声称本片已验证旧链）。

## 3. 已知边界与下一步

- S0 未接入世界生成、区块保存、投影、渲染、命令或旧世界守卫启动钩子；当前生产世界仍走旧链。S1 才实现 `ChunkLiquidStore`/`LiquidWorld`/`LiquidGeometry`/`LiquidJournal`/投影与旧世界拒绝接线。
- `VolumeModel` 复用当前 `LiquidProperties` 密度推导作为世界标定接口，尚未引入独立摩尔体积/过量体积数据；`InteractionModel` calibration override 当前以 formula/canonicalKey 匹配，后续 S4 再扩展为种子稳定的 species key 规则。
- `LegacyFluidGuard` 只能识别已登记文件路径，外部模组/非标准目录的旧数据需在 S1 接入真实存档读取后再审计。
- 未运行 GameTest/客户端/服务端（S0 没有游戏内接线）；按用户授权已运行单元测试，S1 起补 GameTest 和客户端视觉证据。
