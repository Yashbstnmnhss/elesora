# 流体系统 v1 · S3 压力/环境/反应纯模型记录（2026-12-22）

状态：S3 纯模型实现；实际 `Enclosure`/实体/原版方块事件接入尚未完成。基线 `HEAD 88d9044`，计划见 `docs/work/fluid-system-v1-plan.md`。

## 1. 本片新增

- `ContainerSpec` 增加可选 `strength` 字段（默认 `1.0`），保留 2/3 参构造器与现有 codec 兼容。
- `world.PressureModel`：
  - `pressure(gasMoles, temperature, freeVolume, gasConstant)` 严格按理想气体 `nRT/V` 计算，非有限/负值为 0，自由体积 0 且气体>0 返回无穷；
  - `weakestStrength` 取围壁最弱有限强度；`effectiveStrength(ContainerSpec, wallStrengths)` 取容器规格与围壁最弱值的较小者；
  - `assess` 低于强度不破裂；超压时按 `ventCapacity` 拆分内容为 `released` + `pending`（余量仍是有身份持有者，不删除），气体摩尔作为 `releasedGasMoles` 释放，不做爆炸伤害。
- `world.SpongeAbsorption`：仅对 `aqueous=true`（来自 `AqueousView` 派生能力）吸收，按海绵 `FluidContainer` 容量接收，返回剩余源、海绵内容与吸收量，保持逐物种守恒。
- `equilibrium.ReactionTemplate`：声明反应物/产物及整数计量，构造时逐元素变体核对配平（不平衡直接拒绝）；`ReactionEngine.extentLimit/apply` 按限制反应物计算 extent，产物/消耗在同一 `FluidContent` 中计算并保留温度，任何反应物不足返回空。
- 最小水/熔岩等具体反应模板留给世界编译期反应目录/数据；本片提供可验证的配平执行核心。

## 2. 测试与证据

新增/修改测试：

```text
src/test/java/com/agsl/elesora/materialize/liquid/world/PressureModelTest.java
src/test/java/com/agsl/elesora/materialize/liquid/world/SpongeAbsorptionTest.java
src/test/java/com/agsl/elesora/materialize/liquid/equilibrium/ReactionTemplateTest.java
```

定向测试命令：

```text
.\gradlew.bat test --tests "com.agsl.elesora.materialize.liquid.world.*" \
  --tests "com.agsl.elesora.materialize.liquid.equilibrium.*" \
  --tests "com.agsl.elesora.materialize.liquid.core.*" \
  --tests "com.agsl.elesora.materialize.liquid.FluidRulesV1Test" \
  --tests "com.agsl.elesora.container.ContainerRulesTest" --offline --console=plain
```

结果：`BUILD SUCCESSFUL in 3s`，50 个测试通过。

覆盖：理想气体压力/自由体积无穷/最弱围壁/容器强度合并；超压释放与 pending 余量守恒；海绵水相吸收与容量上限/非水相拒绝；配平拒绝、限制反应物、反应前后元素变体与温度守恒。

## 3. 已知边界与下一步

- 尚未把 `PressureModel` 接到真实 `Enclosure`/容器方块事件，也未创建/接原版实体、船、混凝土、水滴石、气泡柱、钓鱼事件适配器；`ContainerSpec.strength` 仅数据字段。
- 未实现完整反应目录/反应动力学/反应热；当前只提供模板配平与 extent 执行核心。
- 下一步 S4 实现通用相平衡/互溶/分层/溶解与部分固体余量，再做 S5 集成/旧链清理。
