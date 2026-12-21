# A08 · 复核 BUGS X26（谓词扩展词汇收敛）2026-12-21

状态：只读复核 + 窄单测，未改代码。基线 `HEAD f66a06e` 干净 worktree（不含主目录未提交液体改动）。

## X26 原文要点（`docs/BUGS.md:293`）

已修复 2026-12-16：`BindingPrimitives.PREDICATE_EXTENSIONS` 为唯一扩展清单（item_id/target_tag/lacks_tag/block_item/match_block）；`CONSTRAINT_TYPES` 删除 `has_tag/ratio/range/phase_is`、补 `block_item`；`Predicates.flatten` 对清单外 `elesora:` 词汇打 WARN 并拒绝；删除越界 `is_container`/`is_anchor` loot condition；`binding/exception/{anchor,container_view}.json` 改用 `minecraft:any_of` + `elesora:item_id`；`preds/water_not_flammable.json` 改用 `elesora:item_id minecraft:water_bucket`。

## 本次证据

- `BindingPrimitives.java:16-22`：`PREDICATE_EXTENSIONS` 恰为 5 个扩展叶子（item_id/target_tag/lacks_tag/block_item/match_block）。
- `BindingPrimitives.java:44-59`：`CONSTRAINT_TYPES` 含 5 个扩展 + 组合算子，无 `has_tag/ratio/range/phase_is`。
- `PredicateConditions.java:29-42`：仅注册 `item_id`、`match_block`、`target_tag`、`lacks_tag`、`block_item` 五种 `LootItemConditionType`；无 `is_container`/`is_anchor`。
- `preds/water_not_flammable.json`：`minecraft:all_of` → `elesora:item_id minecraft:water_bucket` + `elesora:lacks_tag minecraft:volatile`。
- `binding/exception/anchor.json`、`container_view.json`：改用具名 `minecraft:any_of` + 多条 `elesora:item_id`；`exception/water_bucket_content.json` 同样为 `elesora:item_id`。
- 窄单测（`x26-test.log`）：

```
.\gradlew.bat test --tests "com.agsl.elesora.content.PredicateVocabularyTest" --tests "com.agsl.elesora.content.PredicateDataShapeTest" --console=plain
EXIT=0  BUILD SUCCESSFUL in 9s
PredicateDataShapeTest.xml: tests=1 failures=0 errors=0
PredicateVocabularyTest.xml: tests=3 failures=0 errors=0
```

（`PredicateGameTests` 中的 3 个 GameTest 未单独运行，需 `runGameTestServer`。）

## 结论

X26 修复结论仍成立且可复验：扩展词汇唯一清单、仅 5 个注册叶子、越界条件已删、越界数据改用 `any_of`+`item_id`、`water_not_flammable` 谓词正确。**未发现新缺陷**。

## 覆盖

scope `a08-x26`：X26 行、`BindingPrimitives.java`、`PredicateConditions.java`、`Predicates.java`、`preds/water_not_flammable.json`、3 个 `binding/exception/*.json`、`PredicateVocabularyTest`、`PredicateDataShapeTest`、`PredicateGameTests`，由 `audit-coverage.ps1 -Record/-DeclareComplete` 登记。
