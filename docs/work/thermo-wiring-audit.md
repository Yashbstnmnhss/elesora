# B12 审计：PhaseResolver / FreeEnergy / ThermoRules 调用链

状态：已完成（只读）。基线 `c72f7af`。未启用或修改任何相变行为。
分类：**接线** = 调用链最终影响运行期行为；**生成期** = 只在世界/绑定编译或生成时；**展示** = 命令或客户端只读；**未接线** = 有定义、无调用者。

## 规则来源

- `rules/thermodynamics.json` 是 `ThermoRules` 的唯一数据来源（`RulesReloadListener:985` 写入 `ThermoHolder`）。
- `phase_weights` 经 `ThermoRules.weight(key)` 被 `PhaseResolver`（melt/boil/plasma）、`CompoundGenerator`（stability_*）和 `FreeEnergy`（entropy_scale）实际消费。
- `phase_entropy` 经 `TermRegistry` 的 `phase` 熵项消费，`entropy_terms` 中确有 `phase` 权重 1.0。

## 逐入口分类

| 入口 | 使用的函数 | 分类 | 证据 |
|---|---|---|---|
| `Compound.phase/meltingPoint/boilingPoint/enthalpy/entropy` | 经 `CompoundThermoAdapter` → `PhaseResolver` / `FreeEnergy` | 接线（L1 核心） | `Compound.java:33-58`；`CompoundThermoAdapter.java:28-46` |
| `ReactionEngine` 评估 | `FreeEnergy.gibbs/reactionQuotient/rate/equilibriumConstant` | 接线（反应动力学） | `ReactionEngine.java:166-224` |
| `LiquidFieldTicker.evaporate` | `PhaseResolver.resolve` 判 GAS/PLASMA 才蒸发份额 | 接线（液场蒸发） | `LiquidFieldTicker.java:121-122` |
| `SubstanceLiquidBlockEntity.probe/evaporationRate` | `PhaseResolver.resolve` | 接线（方块液体蒸发） | `SubstanceLiquidBlockEntity.java:513,524` |
| `SubstanceLiquidBlockEntity.condense` | `LiquidVapour.saturationPressure/condensationMoles` | 接线（冷凝上限） | `SubstanceLiquidBlockEntity.java:430-466` |
| `FormThermal.state/tryTransition/overheatItem` | `PhaseResolver.resolve/meltingPoint/boilingPoint` + `saturationLimited` | 接线（Form 相变） | `FormThermal.java:56-134,185-201` |
| `FormProperties` 投影 | `PhaseResolver.resolve` | 接线（Form 属性） | `FormProperties.java:89-95` |
| `SolventModel` 选材 | `PhaseResolver.meltingPoint/resolve/boilingPoint` | 接线（溶剂选择） | `SolventModel.java:26-57` |
| `CompositionSolver` 相投影 | `PhaseResolver.*` | 生成期（绑定编译） | `CompositionSolver.java:378-398` |
| `ElementTableGenerator` / `WorldTableFactory` | `PhaseResolver.resolve` | 生成期（世界生成健康检查） | `ElementTableGenerator.java:76-80`；`WorldTableFactory.java:73` |
| `CompoundGenerator` | `ThermoRules.weight(stability_*)` | 生成期 | `CompoundGenerator.java:183-192` |
| `Elesora` science 命令 | `PhaseResolver.resolve`、`FreeEnergy.gibbs/enthalpy/entropy/mixingEntropy/mixingGibbs` | 展示（调试命令） | `Elesora.java:2709-2730` |
| `ElebookScreen` | `PhaseResolver.resolve` | 展示（客户端只读） | `ElebookScreen.java:121,315` |
| `ThermoSystem` / `GasGrid` / `GasCompartmentGraph` | 仅 `gasConstant` | 接线（状态方程） | `ThermoSystem.java:23-28`；`GasGrid.java:138`；`GasCompartmentGraph.java:170` |
| `FreeEnergy.gibbsFrom` | 无调用者 | **未接线** | 全仓 `.gibbsFrom(` 计数 0 |

## 饱和约束的边界

`LiquidVapour.saturationPressure` 只有两个生产调用点：`FormThermal.saturationLimited`（仅当目标相为 GAS/PLASMA 且封闭空间内分压已到饱和时阻止继续相变）与 `SubstanceLiquidBlockEntity.condense`（冷凝量上限）。这是局部路径的保护与上限，**不是** AGENTS R4 所述的全局密封容器饱和平衡。本审计不宣布饱和约束已生效。

## 文档漂移

`AGENTS.md §9` 仍写“当前未启用相变”，但 `FormThermal` 的 Form 相变与液格冷凝已在代码中接线。准确说法应是：相态分类与局部相变已接线；全局饱和平衡/密封容器约束仍未实现。

## 未覆盖

- 本轮只读，未运行热力学或相变 GameTest。
- 未逐条确认每个调用点在运行期的触发条件（例如 Elebook 仅在客户端打开时执行）。
