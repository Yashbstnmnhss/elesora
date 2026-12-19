# C13 排查：datapack 引用/codec 字段错误审计

状态：已完成审计，**未找到可无争议修复的缺陷**；两个未解析引用需要设计决策。基线 `370f644`（排查期间工作区另有并行会话改动，未触碰）。未改任何数据或代码。

## 方法

1. 运行 `tools/audit-datapack.py`：371 个 binding 文件，unknown keys none，duplicate definitions 0（白名单已按真实 codec 修正）。
2. 扫描 `src/main/resources/data/elesora` 下所有 JSON 的 `"#namespace:path"` tag 引用（73 个唯一引用），对照：
   - 本仓库 `data/elesora/tags/**`（tag id 去掉 registry 子目录），
   - NeoForge `neoforge-21.1.211-merged.jar` 的 `data/*/tags/*`，
   - 原版 `minecraft_1.21.1_server.jar`（bundler，递归读取内层 server jar）的全部 `data/*/tags/*`。
3. 检查最近一次真实服务端运行的加载告警：`run/logs/latest.log`（326 GameTest 运行，2026-12-19）。

## 结果

73 个 tag 引用中 71 个可解析；2 个不可解析：

| 引用 | 位置 | 判断 |
|---|---|---|
| `#c:plates` | `binding/volume/plates.json`；`rules/forms.json`（plate form 的 `when`） | NeoForge 21.1.211 与原版 1.21.1 都没有该 tag。它是跨模组公共约定：装了提供 plate 物品的模组时才有成员。空 tag 是合法状态，vanilla+Elesora 下这两条规则只是不命中。**不能证明是错误**，是否补成员或改约定需设计决策 |
| `#elesora:compostable` | `binding/conversion/decompose_bone_meal.json` | 全仓未定义。DECISIONS C5 要求从原版 `ComposterBlock.COMPOSTABLES` 生成、JSON 只覆盖；直接写一份完整 tag 会成为第二真相。已记入 `docs/work/bone-meal-compost-audit.md`，属 H/设计决策 |

另外：

- `run/logs/latest.log` 中没有真实数据的 codec 解析 WARN；只有测试故意构造的坏谓词告警（`missing_probe`、`missing_condition_for_test`、`has_tag/ratio/is_container`）。
- 两处 `PlayerFluidExchange` mismatch WARN 来自故意构造的恢复测试场景，不是数据错误。
- honey_bottle 等物品不含独立 `container_view` JSON，但 CONTENT 视图由 `GeneratedSources.foods` 读取 `usingConvertsTo` 派生（`docs/work/food-matrix-audit.md`），不是缺失。

## 反向检查（2026-12-19 追加）

对 `data/elesora/tags/**` 定义的 22 个自定义 tag 做反向扫描（JSON `#tag` 引用 + Java 中的 `TagKey.create`/`ResourceLocation.parse` 字符串）：

- 结果：**没有定义后完全无引用的 tag**。
- 脚本初次报出的 `elesora:container_carrier`、`elesora:firework/rocket`、`elesora:firework/star` 均为正则漏报：它们分别在 `ContainerCarrierTransfer.java:25` 与 `FireworkServer.java:37-38` 以代码字符串引用。
- 结论：现有 tag 文件均有仓库内引用；外部 datapack 是否引用仍无法证明，所以“有引用”不等于“不可删除”，只是当前没有删除依据。

## 结论与升级

- 未发现字段名/类型与 codec 不一致、或指向不存在对象的明确笔误，因此**没有可提交的修复**；不为了“有产出”而改数据。
- 需要决策的两项：`#c:plates` 的跨模组成员策略；`#elesora:compostable` 的生成位置（C5）。
- 若后续拿到 H 的决定，普通模型可据此补 tag/生成器与定向回归。

## 未覆盖

- 只审计了 tag 引用；未逐一核对 442 个 `minecraft:*` 字面值在物品/方块注册表中的存在性（其中大量是音效、附魔、药水效果、维度等非物品 id）。
- 未运行 GameTest；本报告是静态数据审计 + 既有运行日志证据。
