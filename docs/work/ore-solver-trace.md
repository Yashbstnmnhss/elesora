# C01 证据：矿→金属配方约束通过求解器的追踪

状态：已完成（定向测试 + 源码追踪）。基线 `21318cd`。测试：`OreSolverTraceTest` 1/1 通过（`--tests ...OreSolverTraceTest`，`--no-build-cache`）。

## 追踪路径（无硬编码原版物品名）

| 环节 | 入口 | 数据/规则来源 |
|---|---|---|
| seed | `ElementTableGenerator.generate(4242L, PeriodicLaw.DEFAULT, MarkovNames.DEFAULT)` | 固定种子，测试内构造 |
| 规则 | `CompositionSolver.solve(table, familyKey, targets)` 的 `targets` | 程序化扫描 `data/elesora/binding/projection/*.json` 的 `profile{cohesion,reactivity}`；测试不写任何 iron/gold 文件名或物品 id |
| 组成 | `solve(...)` → `List<ElementCount>` → `CompositionSolver.formula/molarMass` | 元素表 + profile 目标 + `FormulaBias` 评分选择（缓存 key 含 seed、rules stamp、targets、bias、revision） |
| 脉石 | `OreView.mineralFraction(table, oreId, metalId)` | `CompositionStore` 中由 solve 写入的组成；相似度按元素轴质心计算 |
| 残余 | `oreMass − grade × metalMass`，并以 `Bundle.normalize` 验证 `gangue + mineral = 1` | 组成质量来自 `CompositionSolver.molarMass`，属模型尺度 |

## 本次实测数值（stdout，seed=4242）

```
ore=E  metal=AL  oreCohesion=3.16  metalCohesion=4.14
grade=0.4336062727751079  oreMass=18.28  metalMass=22.85
residual=8.372096667088785
```

解读：两组来自 datapack 的不同 profile 驱动求解器选出了不同组成（cohesion 3.16 vs 4.14），证明规则真实进入求解；求解产物进入 `CompositionStore` 后能被脉石视图与 Bundle 消费；残余由矿石质量与矿物分数算出，来源可逐步追溯。

## 不变量断言

1. 同 seed + 同规则 + 同 familyKey → 同组成（重放一致）。
2. 不同规则 → 不同组成（规则约束生效）。
3. 求解产物非空，且写入 `CompositionStore` 后 `mineralFraction` 为有限 [0,1]。
4. `gangue + mineral` 分数归一为 1，残余有限。

## 边界与未决（交强模型/H）

- `OreView.collect`/`expectedDrop` 需要真实 `MinecraftServer` 与 loot 表，且其采样无种子，故本测试只覆盖**元素/组成层**的 seed 确定性，不声称矿石掉落量跨运行确定。
- `residual` 与质量都是模型尺度（由 cohesion 代理值算出），不是现实 kg；`MassAudit.unallocated` 的完整证明需 `Binding`/`RecipeGraph` 全局状态，本测试未搭建。
- 测试 IDs 用 `test:ore`/`test:metal`/`test:gangue`，profile 由目录扫描取得；未把任何原版物品名写进生产代码或断言。
- 静态可变全局（`CompositionSolver` 缓存、`CompositionStore`）在 `@AfterEach` 清理，避免跨测试泄漏。

## 未覆盖

- 未运行 GameTest；本证据是纯单元级确定性追踪。
- 未验证自定义 datapack 覆盖 projection profile 时的世界级行为。
