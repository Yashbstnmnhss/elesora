# 子系统专项（brainstorm）

> 2026-12-22 最新主线：液体/流体按 [流体系统 v1 实施计划](../work/fluid-system-v1-plan.md)（S0–S5，新世界有限水，旧液体链 S5 退场，旧世界不迁移）；Binding/审计按 [Binding 修复计划](../work/binding-remediation-plan-2026-12-22.md)（trait/variant 维度、未表现组分池、颜色/物种维度、审计口径重做）。本目录 07/10 等文档中涉及旧液体链与旧绑定口径的内容仅作历史证据；新实现按上述计划和已锁定决策执行。全部工作记录索引见 [docs/work/README.md](../work/README.md)。

> 跨地质、bindings、容器、固液气与原版流体的一体化目标、阶段依赖及待决定事项见 [统一物质与全相态物化计划](../UNIFIED-MATTER-PLAN.md)。

> 作物自然/人工育种与物质、烹饪和程序化视觉的新增提案见 [18 · 作物育种](18-crop-breeding.md)；不是已实现功能。

> 状态：`07-materialize.md` 的 Form 与气体部分已有实现，液体/流体内核按 `fluid-system-v1-plan.md` 重写（旧液体链待 S5 退场）；`08-text-ponder.md` 文本层与 Ponder 四个演示场景已实现；`10-vanilla-integration.md` 为原版集成登记（液体桥接条目按 v1 计划重做，其他原版集成规则状态见文档）；`01`–`06` 为设计草案/讨论稿，其中 2026-12-22 Binding 修复已定的领域决策见 `binding-remediation-plan-2026-12-22.md`。
> 目的：把 `Mechanics` 导航里剩下的五个大系统拆成可落地的数据/代码边界，避免继续用零散特例补 JSON。
> 总纲仍是 `docs/BINDINGS.md` 与 `docs/bindings/README.md`：**能生成的不手写、关系与组成分层、守恒可审计、代码不出现具体物品名**。

---

> 下面的“五个系统”指早期讨论范围。当前 01–10 各专题的任务、强模型与普通模型分工见[全系统评审](../SYSTEM_REVIEW.md)，未定选项见[讨论队列](DECISIONS.md#review-questions)。

## 0. 五个系统

| 文档 | 系统 | 核心问题 |
|---|---|---|
| `01-biology.md` | 生物系统 | 实体如何作为“来源/痕迹”，而不是被编造组成 |
| `02-food.md` | 食物系统 | 营养/饱和度/效果如何从组件生成，容器食物如何表达 |
| `03-brewing.md` | 酿造系统（含药水箭） | `PotionBrewing` 不在 `RecipeGraph`，转化链与浓度怎么建模 |
| `04-fireworks.md` | 烟花系统 | 飞行时长/星/颜色的 NBT 变体，组成与 observable 的边界 |
| `05-equipment-alloy.md` | 装备装甲 & 合金 | 档位/材料/耐久/修复/纹饰/合金的生成与守恒 |
| `06-plants-crops.md` | 植物与作物 | 根茎叶果种花、生长关系、催熟与堆肥 |
| `07-materialize.md` | 物质体现 · 气液/Form | 气体节点/气团、液体 ContentCell/分层、孔隙与海绵、温度与 Reservoir、Form 系统（v1） |
| `08-text-ponder.md` | 文本展示与 Ponder | 元素表同步、组成条、tooltip 富文本、Ponder 软依赖与四个演示场景（v1） |
| `09-notation.md` | 符记记法 | A 输入语言（token→谓词）、B 渲染语言（Component/二维预览）、编辑器 hint（草案 v1） |
| `10-vanilla-integration.md` | 原版集成 | 所有改原版逻辑的落点（mixin / 子类替换 / 事件拦截 / 渲染挂钩 / 数据覆盖）如何登记与验收 |
| `DECISIONS.md` | 决策记录 | 已定/提案/待定，讨论结论只记这里 |

---

## 1. 统一约束（五系统都必须满足）

1. **层级**：
   - 关系层：`conversions/`、`brewing/`、`mob_conversions/`、`alloys/` 只记录“从什么变成什么 + 方法”；
   - 组成层：`reactions/` 只写增量（base→product + add medium/role）；
   - 等价层：`variants/` 显式声明物理等价，**不从关系自动推导**（关系不是传递闭包，会成环）。
2. **生成优先**：`Block`/`Item`/`DataComponents`/`Tier`/`ArmorMaterial`/`PotionBrewing` 能读到的，一律走 `binding/generated/<source>.json` 声明 + 代码生成器；JSON 只做 replace / 特例。
3. **守恒三律**：输出支撑 ⊆ 输入支撑（化学变化可 ∪ 大气/介质）；计数不超；质量可减不可增。
4. **审计即验收**：每个系统必须有可查询的加载行与审计行（如 `brewing: N entries`、`binding food: N edible`），不能“只加载”。
5. **role 而不是现实化学名**：介质/角色用 `solvent` / `oxidizer` / `coating` / `nutrition` / `propellant` / `alloying` 这类抽象职务，元素由 `roles/` 数据选择。
6. **不建模**：AI、战斗数值、附魔树、红石逻辑本身；只建模它们留下的**组成/来源/关系**。

---

## 2. 系统间依赖

```
biology ──drops──▶ food / brewing / equipment（材料来源）
food ──glass bottle / bowl──▶ brewing（容器）
brewing ──potion──▶ tipped arrow（组合物）
fireworks ──gunpowder/paper──▶ 独立（只与配方图共享材料）
equipment ──alloy──▶ netherite / 自定义合金
```

- 依赖只走**物品**，不走实体本身：实体不给元素组成，只给 drops / trace。
- 共享 `sources/`、`roles/`、`values/`、`counts/`，不各自造一套。

---

## 3. 待决策（先记录，不阻塞）

| # | 问题 | 倾向 |
|---|---|---|
| D1 | 实体是否要有元素组成 | **否**，只用 drops + `entity_trace` |
| D2 | 药水浓度是组成还是 observable | observable（`PotionView` 已有 concentration） |
| D3 | 烟花颜色是否进组成 | 否，走 tint/observable |
| D4 | 合金是否需要新原语 | 先 `STATE` + `alloys/` 固定配比；不够再加 |
| D5 | 耐久/修复是否影响 mass | 修复不改组成（VARIANT），只校验计数/质量不增 |
| D6 | 附魔/纹饰是否进组成 | 纹饰 = coating 关系；附魔不进 |

---

## 4. 验收形态（目标）

```
brewing: N entries
mob conversions: N entries
alloys: N entries
binding food: N edible, N content
binding equipment: N tiered, N armored, N trims
binding fireworks: N rockets, N stars
binding audit: unsourced=0 mismatch=0 ledgerError=0
```
