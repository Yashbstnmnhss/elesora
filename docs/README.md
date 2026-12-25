<div align="center">

<img src="./LOGO.png" width="500rem" />

# 设计文稿索引

> 此处内容均为AI Agents生成

</div>

> 这些文档主要是设计草案与实现记录，由 AI 辅助生成；**不是代码权威**。
> 权威顺序见根目录 `AGENTS.md`，已确认缺陷见 `docs/BUGS.md`。

## 当前实施主线（先看）

- **流体系统 v1**：[实施计划](work/fluid-system-v1-plan.md)（S0–S5，当前新世界有限水/液体内核主线）· [前置重构分析](work/fluid-system-rethink.md)。旧液体链（`ContentField`/`Reservoir`/`SubstanceLiquidBlockEntity`/`NativeLiquidBridge` 等）按计划在 S5 退场，相关旧审计文档只作证据。
- **Binding 系统修复**：[修复计划](work/binding-remediation-plan-2026-12-22.md)（阶段 0 审计口径 → trait/variant 维度 → 未表现组分池 → 数据修复 → 全量验证）· [世界审计记录](work/bindings-world-audit-2026-12-22.md) · [逐物品清单（新世界）](work/binding-item-review-seed-418292.tsv)。
- **工作记录总索引**：[docs/work/README.md](work/README.md)（按当前计划 / Binding 审计 / 流体气体证据 / 工程历史分组）。

## 背景与讨论入口

- [程序式烹饪，含可手算样例](systems/02-food.md) · [合金与武器](systems/05-equipment-alloy.md)
- [MC 接入、原版行为变化与视觉验收](MC_INTEGRATION.md)
- [十个子系统的原版玩法实验](MC_INTEGRATION.md#play-guide)
- [玩法选择、视觉质感、公理反例和代码实现路线](PLAYABILITY.md)
- [统一物质与全相态物化目标](UNIFIED-MATTER-PLAN.md) · [气体可探索性实施计划](GAS-EMERGENCE-HANDOFF.md)
- [重构实施手册 · R01–R49 普通模型任务与 H1–H3 强模型专单](REFACTOR.md)
- [H1 身份与守恒实施记录、普通模型返工单](H1-IMPLEMENTATION.md)
- [普通模型接续任务](ORDINARY-MODEL-NEXT-HANDOFF.md) · [长期工作手册](ORDINARY-MODEL-WORKBOOK.md)
- [跨格恢复：目标版本源码证据与隔离实验](CROSS-CHUNK-RECOVERY-EVIDENCE.md)
- [全系统评审、优先级与模型分工](SYSTEM_REVIEW.md)
- [已确认方向与待讨论选择](systems/DECISIONS.md#review-questions)
- [颜色与染料](BINDINGS.md#color-review) · [计量与物化](systems/07-materialize.md#inventory-review)

## 如何读

1. `AGENTS.md`：工程约束、分层、不变量、数据层铁律（最高优先级）。
2. `ONTOLOGY.md`：**概念等级规范**（原语 / 状态原语 / 派生封装 / codec 视图 / domain 投影、三问判定、派生量不落盘）；新增任何概念先查这里。
3. `MAPPING.md`：**原版 → Elesora 映射契约**（按游戏部分逐条 `mapping/<id>`，区分跨版本不变量与版本变量）；升级版本时对照这里改映射代码。
4. `DESIGN.md`：总纲、玩法与数据规格的历史讨论；部分段落已过时，按下面文档校准。
5. `ARCHITECTURE.md`：系统分层、包结构与边界；区分“目标结构”与“当前代码”。
6. `BINDINGS.md` / `bindings/README.md`：Binding 系统纲领、机制和官能团草案；最新修复口径以 `work/binding-remediation-plan-2026-12-22.md` 为准。
7. `DATAPACK.md`：datapack 目录与 codec 规格；以 `AGENTS.md` §10 为准。
8. `PRINCIPLES.md`：涌现性、退化性、约束密度的讨论稿。
9. `ANCHORS.md`：**原版事实锚点库**（1.21.1 exact 常数、wiki/源码出处、Elesora 用法）；谈“为什么这样绑定”先查这里。
10. `REFERENCES.md`：**灵感与参照库**（科技 mod、相邻游戏、真实物理化学、发现系统、架空世界观）；谈“别人怎么做/能不能借”查这里。
11. `systems/`：各系统文档；`systems/README.md` 是索引，`DECISIONS.md` 记录讨论结论（含 2026-12-22 流体 v1 与 Binding 修复锁定决策），`07-materialize.md` 的液体部分按 `work/fluid-system-v1-plan.md` 重写中，`08-text-ponder.md` 为当前实现较完整的文本展示系统。
12. `BUGS.md`：已确认缺陷清单，带 `file:line` 或日志证据；执行前复核当前代码。

## 文档状态约定

- **路径记法**：各文档常用 registry 短名（`contribution/`、`properties/blocks/`、`variants/`、`anchors/`、`projections/`、`atmospheres/`、`values/`、`counts/`、`roles/`、`media/`、`sources/`、`domains/`、`container/view/`、`generated/`）。实际位置统一为 `data/elesora/binding/<registry>/<id>.json`，短名到目录的对应：`properties/blocks→block_property`、`variants→variant`、`anchors→anchor`、`projections→projection`、`atmospheres→atmosphere`、`values→value`、`counts→count`、`roles→role`、`media→medium`、`sources→source`、`domains→domain`、`container/view→container_view`，其余同名；全局单例规则在 `data/elesora/rules/`。
- 文首若写“状态：设计草案/未实现”，表示内容尚未落地；
- 若写“已实现”，必须能在 `src/` 找到对应代码；
- 讨论结论只在 `systems/DECISIONS.md` 追加，并标 `已定 / 提案 / 待定`；
- 实施计划放 `docs/work/` 并在 `docs/work/README.md` 登记；旧计划与旧审计只作背景，不覆盖新计划；
- 改设计先改文档：`DESIGN.md` → `BINDINGS.md` / `DATAPACK.md` → 代码；涉及当前主线时同时更新对应 work 计划状态。

## 现状与注意事项（接手人先看）

- 目录约定：`binding/<type>/<id>.json`（`AGENTS.md` §10、`DATAPACK.md`、`ANCHORS.md`、代码 loader 一致）。
- `preds/` 已实现（`PredicateSpecs` + `Predicates`，支持 `all_of/any_of/inverted/reference`；条件类型与扩展叶子见 `AGENTS.md` §10 与 `BindingPrimitives`/`PredicateConditions`，`BUGS.md` X24 可能已过时，执行前复核代码）。
- 注册入口统一在 `content/`（`registration/` 已移除）。
- `docs/BUGS.md` 的统计数字（测试数）与部分条目可能滞后于并行改动；执行前复核当前代码并重新运行测试。
