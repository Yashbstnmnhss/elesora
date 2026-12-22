# 流体系统 v1 · S4 通用相平衡与溶解纯模型记录（2026-12-22）

状态：S4 纯相平衡/溶解/部分固体模型实现；尚未接到 `LiquidWorld` 实时求解器或真实 ItemStack/Block 事件。基线 `HEAD 19b2295`，计划见 `docs/work/fluid-system-v1-plan.md`。

## 1. 本片新增

- `FluidRules.Interaction` 增加 `critical_chi=2.0`（保留旧 3 参构造器）；`rules/fluid.json` 同步。
- `equilibrium.PhaseAllocation`：规范排序的相组成、总摩尔、派生体积、密度与 signature。
- `equilibrium.LiquidEquilibrium`：
  - 输入 `ElementTable`、`FluidContent`、`FluidRules.Interaction`；按物种 `displayOrderKey` 排序，以 `InteractionModel.chi(..., T, rules)` 判断与已有相成员的成对相容性（`chi <= criticalChi` 才同相）；
  - 输出 `Result(evaluated, phases)`，每相体积由 `VolumeModel` 派生、密度由 `CompoundMetrics` 质量/体积派生，按密度降序、摩尔数、signature 确定性排序；总量与体积守恒；
  - 物种数 >64 或空输入/异常状态返回空或 `evaluated=false`，不伪造相拆分；不再使用旧 `polarity_gap` 阈值。
- `equilibrium.SolutionModel`：
  - `saturationMoleFraction = clamp(exp(-max(0, chi)))`（同物种为 1）；
  - `dissolve(table, liquid, solid, capacity, interaction)`：以液相主物种为溶剂，按饱和摩尔分数上限 + 可用几何派生体积上限计算可溶量，返回 `liquid/solidRemaining/transferred`，逐物种守恒，不超容量；
  - `precipitate(table, liquid, solvent, interaction)`：超过饱和上限的溶质转入固相 `solidRemaining`，返回液相/固相/转移量，不删除物种；本片为单一主溶剂的二元近似，不冒称完整多组分相图。
- `world.PartialSolid` + `world.SolidResidualStore`：
  - `PartialSolid(FluidContent residual)` 保留精确余量，提供 `FluidContent.CODEC` 映射 codec；
  - `SolidResidualStore` 以 `BlockPos -> PartialSolid` 保存原版方块残余映射候选；NBT save/load 与空条目清理；尚未挂到方块破坏/活塞/爆炸事件或 ItemStack 组件。

## 2. 测试与证据

新增测试：

```text
src/test/java/com/agsl/elesora/materialize/liquid/equilibrium/LiquidEquilibriumTest.java
src/test/java/com/agsl/elesora/materialize/liquid/equilibrium/SolutionModelTest.java
src/test/java/com/agsl/elesora/materialize/liquid/world/PartialSolidTest.java
```

定向测试命令：

```text
.\gradlew.bat test --tests "com.agsl.elesora.materialize.liquid.equilibrium.*" \
  --tests "com.agsl.elesora.materialize.liquid.world.*" \
  --tests "com.agsl.elesora.materialize.liquid.core.*" \
  --tests "com.agsl.elesora.materialize.liquid.FluidRulesV1Test" --offline --console=plain
```

结果：`BUILD SUCCESSFUL in 2s`，50 个测试通过。

覆盖：互溶单相/不互溶两相、总量与派生体积守恒、相密度排序；饱和溶解上限、容量上限、析出固相与总量守恒；PartialSolid codec 与 SolidResidualStore NBT 往返/空条目清理。

## 3. 已知边界与下一步

- 通用相模型当前是成对 `chi` 有界分组 + 二元饱和近似；未实现完整多组分 Gibbs 凸包/分配/反应耦合；超支持边界返回未评估/不拆分。
- 真实方块/物品残余事件、分层渲染/tooltip 与分层取液尚未接入；S5 需要做旧链清理/性能/完整集成验收。
- S5 不能只做纯模型后宣称全部完成；需要继续完成实际服务器/客户端接线与旧链退场，或明确记录未完成阻塞项。
