# predicates（X24）工作报告

- Worktree：`C:\Users\yang\.local\share\opencode\worktree\681765\predicates`
- 日期：2026-12-15
- 范围：`content/PredicateConditions.java`、`binding/BindingPrimitives.java`、`data/elesora/preds/**`、相关数据与测试

## 变更

### 1. 注册 `elesora:match_block`

- `PredicateConditions.MATCH_BLOCK` + `MatchBlockCondition(HolderSet<Block> blocks)`。
- `blocks` 直接复用 1.21.1 原版 `RegistryCodecs.homogeneousList(Registries.BLOCK)`（与 `BlockPredicate` 同一 codec）：
  接受方块 id、`#tag`、或它们的列表；不另造选择器语言。
- 匹配顺序：
  1. 上下文带 `LootContextParams.BLOCK_STATE` 时按该方块状态匹配（真实方块战利品上下文）；
  2. 否则取 `LootContextParams.TOOL`：方块物品按其 `Block` 匹配。
- `AGENTS.md` §10 允许的扩展叶子，`BindingPrimitives.CONSTRAINT_TYPES` 同步加入 `elesora:match_block`。

### 2. 删除 `elesora:has_tag`

- `CONSTRAINT_TYPES` 删除 `elesora:has_tag`；仓库内无任何数据使用它，只有 `BindingRulesTest` 的两个测试夹具，已改用 `elesora:lacks_tag`。
- 理由：不存在对应 loot condition，anchor 用它会解析失败；若要补 `has_tag` 条件，它又不在 §10 允许的扩展清单内。删除词汇比新增一个越界叶子更合规。
- 同类残留（本次未动）：`elesora:ratio/range/phase_is` 也没有对应 loot condition；`elesora:block_item` 已注册但不在约束词汇里。见“新问题”。

### 3. 删除 `elesora:item` / `elesora:tag` 并迁移数据

- `PredicateConditions` 删除 `ITEM`、`TAG` 及 `ItemCondition`、`TagCondition`。
- 数据迁移（全部改为已注册叶子）：
  - 单 id：`elesora:item_id`；
  - 多 id：`minecraft:any_of` + 多个 `elesora:item_id`；
  - 涉及 `rules/forms.json`、`binding/{class,container_view,exception,structure}/*.json`。
- 迁移后 `data/elesora` 中不再出现 `"elesora:item"` / `"elesora:tag"`。

### 4. 保留 `elesora:is_container` / `elesora:is_anchor`（无法用允许叶子表达）

- 它们不是选择器语言扩展，而是对 binding 自身 datapack 关系的查询：
  - `is_container` → `ContainerView.of(item)`，事实来自 `binding/container_view/*.json`；
  - `is_anchor` → `Anchors.anchored(item)`，事实来自 `binding/anchor/*.json`。
- 这些关系是运行期加载的动态集合，无法用静态 `item_id`/`target_tag`/`lacks_tag`/`block_item`/`match_block` 叶子等价表达；删除会直接破坏 `binding/exception/{container_view,anchor}.json` 的分类。
- 待决：要么修订 §10 明确允许“binding 事实叶子”，要么把这类事实生成成物品标签后再用 `target_tag`。本次保持现状并在报告记录。

### 5. `ContainerViewSpec` / `ContainerView` 去重

- `ContainerViewSpec` 原先额外解析 `when.predicate.items`，与 predicate 本身形成第二真相；数据迁移为 `any_of(item_id)` 后该字段为空，导致两个桶交互 GameTest 失败。
- 修复：删除 `items` 字段与解析；`ContainerView.itemsForShell` 直接遍历物品注册表（排序保证确定性），用 `Predicates.test(spec.predicate(), id)` 求候选。
- 行为对原数据等价，且支持任意外部 predicate 形状。

## 测试

### 必跑命令

`.\gradlew.bat test --tests "*Predicate*"`

一次完整执行（成功，原样输出）：

```
Calculating task graph as no cached configuration is available for tasks: test --tests *Predicate*

> Configure project :
[elesora-mirror] neoforged -> https://neoforged.forgecdn.net/mojang-meta/
[elesora-mirror] neoforged -> https://neoforged.forgecdn.net/releases/

> Task :createMinecraftArtifacts UP-TO-DATE

注: 某些输入文件使用或覆盖了已过时的 API。
注: 有关详细信息, 请使用 -Xlint:deprecation 重新编译。
> Task :compileJava

> Task :generateAssetIndex UP-TO-DATE
> Task :generateModMetadata UP-TO-DATE
> Task :processResources UP-TO-DATE
> Task :classes

> Task :compileTestJava UP-TO-DATE
> Task :processTestResources UP-TO-DATE
> Task :testClasses UP-TO-DATE
> Task :test

[Incubating] Problems report is available at: file:///C:/Users/yang/.local/share/opencode/worktree/681765/predicates/build/reports/problems/problems-report.html

Deprecated Gradle features were used in this build, making it incompatible with Gradle 10.

You can use '--warning-mode all' to show the individual deprecation warnings and determine if they come from your own scripts or plugins.

For more on this, please refer to https://docs.gradle.org/9.1.0/userguide/command_line_interface.html#sec:command_line_warnings in the Gradle documentation.

BUILD SUCCESSFUL in 4s
8 actionable tasks: 2 executed, 6 up-to-date
Configuration cache entry discarded because incompatible task was found: 'task `:generateAssetIndex` of type `org.gradle.api.DefaultTask`'.
```

后续 `--rerun-tasks` 复跑同样 `BUILD SUCCESSFUL in 15s`（8 actionable tasks: 8 executed）。

### 全量单测

`.\gradlew.bat test` → `BUILD SUCCESSFUL`；121 个测试类，443 tests，0 failures，0 errors，0 skipped。

### GameTest

`.\gradlew.bat runGameTestServer` → `================= 137 GAME TESTS COMPLETE IN 16.91 s ==================`，`BUILD SUCCESSFUL in 37s`（137/137）。

- 新增 `PredicateGameTests.matchBlockMatchesBlockItemsByIdTagAndList`：方块 id、`#minecraft:anvil` 标签、id 列表。
- 新增 `PredicateGameTests.matchBlockComposesWithReferenceAndInverted`：`reference` 解析到 `match_block` 实体、`inverted` 组合。
- 既有 `predicateReferenceResolvesThroughPreds`、`predicateCompositionHonoursInvertedAndAllOf`、`failedPredicateParseIsNotCached`、`randomChanceUsesDeterministicContextRng` 继续通过。
- 新增 `PredicateDataShapeTest`：扫描 `data/elesora`，所有 `elesora:` condition 必须在已注册/已知集合内（防止 `item/tag/has_tag` 回流）。
- 新增 `PredicateVocabularyTest`：`CONSTRAINT_TYPES` 含 `match_block`、不含 `has_tag`。

## 提交

- `5a4dcf9` refactor(binding): resolve container view fill candidates through predicates
- `be6c721` fix(predicates): align condition types with AGENTS section 10
- 本报告单独提交（见 `git log`）。

## 开放问题

1. `preds/water_not_flammable.json` 用 `elesora:target_tag` 匹配 `#minecraft:water`；1.21.1 里这是流体标签，物品注册表没有同名标签，因此该 anchor 很可能永远不命中。需要决定是改写成容器/水桶语义，还是删除该 anchor。
2. `match_block` 在没有 `BLOCK_STATE` 时只能匹配“有物品的方块”；`minecraft:fire`、`minecraft:water` 这类无物品方块经 `Predicates.test` 仍不可达。若需要，应增加方块注册表入口而不是在条件里特判。
3. `is_container` / `is_anchor` 仍在 §10 扩展清单之外（见变更 4），需要文档层裁决。
4. `DATAPACK.md`、`BINDINGS.md`、`ANCHORS.md` 等文档仍写着“`match_block` 尚未注册”“`has_tag` 是约束词汇”；按任务约束未改 `BUGS.md` / `DECISIONS.md` / `README.md`，其余文档留待统一的文档同步。
5. 删除 `elesora:item` 后，外部数据包若依赖 `ItemPredicate` 的 components/count/durability 等字段会失效；如确有需要，应通过 §10 允许的新叶子或命名 `preds` 重新表达，而不是恢复第二套条件。

## 新问题（无 BUGS 编号）

- `ContainerViewSpec` 曾把同一 predicate 解析两遍（condition + `predicate.items`）；已去重，后续新消费者不应再手写 predicate 子集解析。
- `BindingPrimitives.CONSTRAINT_TYPES` 仍包含 `elesora:ratio` / `elesora:range` / `elesora:phase_is`（无 loot condition），anchor 若使用会静默解析失败；与本次 `has_tag` 同类漂移，建议后续统一裁决。
- `elesora:block_item` 已注册但不在 `CONSTRAINT_TYPES`，词汇表与注册表仍不完全对称。
- `preds/water_not_flammable.json` 的标签目标问题（见开放问题 1）。
