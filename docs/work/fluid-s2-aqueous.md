# 流体系统 v1 · S2 含水派生能力与核心适配记录（2026-12-22）

状态：S2 纯能力视图与容器/原版交互判定模型实现；实际原版事件/物品/方块/客户端接入尚未完成。基线 `HEAD 9b05a16`，计划见 `docs/work/fluid-system-v1-plan.md`；S1 记录见 `docs/work/fluid-s1-world-core.md`。

## 1. 本片新增

- `FluidRules.V1.Aqueous`：`min_water_like_fraction=0.2`、`max_temperature=800.0`，加入现有 `rules/fluid.json` 的 `v1.aqueous`；`FluidRules.V1` codec 增加 `aqueous` 可选字段并保持旧 JSON/构造兼容。
- `equilibrium.AqueousView`：
  - 输入 `ElementTable`、真实 `FluidContent`、water-like 物种集合、主水物种 `CompositionData`、`FluidRules.Aqueous`。
  - 派生 `waterLikeFraction`（water-like 物种总摩尔分数）、`primaryWaterFraction`、`temperature`、`aqueous`（比例 ≥ 阈值且温度 ≤ 上限）、`FluidProperties`。
  - 所有 water-like 相按派生能力统一提供 `canIrrigate/canDrown/supportsBoating/extinguishesFire/hardensConcrete/spongeAbsorbable/waterloggedProjection`；空内容/纯水/盐水/额外 water-like/高温均按组成派生，不按颜色/名称/单项 boolean。
- `world.AqueousCompatibility`：把 `AqueousView` 映射为原版行为查询：`projectedWaterlogged`（仅 waterloggable 方块且 aqueous）、`irrigates`、`supportsEntity`、`supportsBoat`、`hardensConcrete`、`extinguishesFire`、`spongeAbsorbable`。
- `world.FluidContainer`：纯容器模型 `capacity + FluidContent`；`fill` 按派生体积拆分 incoming，容量不足时 `accepted + remaining` 守恒并拒绝超填；`pour` 按派生体积拆分，保留未取出内容；错误容量/非有限参数拒绝。

## 2. 测试与证据

新增/更新测试：

```text
src/test/java/com/agsl/elesora/materialize/liquid/equilibrium/AqueousViewTest.java
src/test/java/com/agsl/elesora/materialize/liquid/world/FluidContainerTest.java
src/test/java/com/agsl/elesora/materialize/liquid/FluidRulesV1Test.java
```

定向测试命令：

```text
.\gradlew.bat test --tests "com.agsl.elesora.materialize.liquid.equilibrium.*" \
  --tests "com.agsl.elesora.materialize.liquid.world.*" \
  --tests "com.agsl.elesora.materialize.liquid.core.*" \
  --tests "com.agsl.elesora.materialize.liquid.FluidRulesV1Test" --offline --console=plain
```

结果：`BUILD SUCCESSFUL in 17s`，全部定向测试通过。

覆盖：盐水比例/过高浓度/高温/额外 water-like/空内容 AqueousView；原版能力映射；waterlogged 需同时满足方块可含水与 aqueous；容器 fill/pour 的派生体积守恒、满容器拒绝、剩余量与温度/物性保持。

## 3. 已知边界与下一步

- 尚未创建/接线真实原版水桶、炼药锅、瓶子、农田、waterlogged 方块、实体/船适配器；当前代码只提供可调用的纯能力/容器模型，不声称原版水行为循环已运行。
- 下一步在 S3/S4 接入压力/实体/环境纯模型与相平衡/溶解，并在集成切片中把 `FluidContainer`/`AqueousCompatibility` 接到实际 `LiquidWorld`、方块/物品与客户端视图。
