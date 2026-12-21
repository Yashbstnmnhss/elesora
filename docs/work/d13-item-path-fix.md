# D13 修复：binding 数据迁出 `minecraft/` 命名空间目录（2026-12-21）

状态：数据迁移 + 测试路径更新；未改生产代码。基线 `HEAD 6ce1e46` 干净 worktree（不含主目录未提交液体改动）。

## 问题（D13）

`AGENTS.md` §10：不写 `minecraft/` 目标命名空间目录，目标 id 写在 JSON 的 `id`/`ids`/`tags` 里。扫描 `src/main/resources/data/elesora` 下所有 JSON，发现 2 个 `minecraft/` 子目录文件：

- `binding/item/minecraft/stone.json`（无 `id` 字段，路径推导为 `minecraft:stone`）
- `binding/food/overrides/minecraft/golden_apple.json`（已有 `"id": "minecraft:golden_apple"`，路径多此一举）

## 修改

| 文件 | 修改 |
|---|---|
| `src/main/resources/data/elesora/binding/item/minecraft/stone.json` | `git mv` → `binding/item/stone.json`，新增 `"id": "minecraft:stone"`（其余 `family`/`profile` 不变） |
| `src/main/resources/data/elesora/binding/food/overrides/minecraft/golden_apple.json` | `git mv` → `binding/food/overrides/golden_apple.json`（内容不变，已有 `id`） |
| `src/test/java/com/agsl/elesora/refactor/RefactorRulePathTest.java` | 三处存在性断言改到新路径（`:211,212,227`） |

加载器兼容性核对：`loadItems`（`RulesReloadListener.java:454-456`）已有 `id` 字段优先、无则 `itemIdOf(file)` 回退；`loadFoodOverrides`（`:478-482`）经 `FoodOverrideSpec.decode(json, pathId)` 同样优先 `id`。因此平铺路径 + 显式 `id` 直接生效；`itemIdOf`/`foodOverrideIdOf` 回退保留给外部数据包。

## 验证

```
.\gradlew.bat test --tests ...RefactorRulePathTest --tests ...RefactorRuleSourceSwitch2Test --tests ...RefactorRuleResourcesTest --tests ...BindingDataShapeTest --tests ...DataContractTest --console=plain
EXIT=0  BUILD SUCCESSFUL in 16s
BindingDataShapeTest tests=2 failures=0
DataContractTest tests=3 failures=0
RefactorRulePathTest tests=11 failures=0
RefactorRuleResourcesTest tests=3 failures=0
RefactorRuleSourceSwitch2Test tests=5 failures=0
```

`python tools/audit-datapack.py`（cwd = worktree）：`files: 374`、`lookup-table violations: none`、`variant duplicates=0`；`data/elesora` 下 `minecraft/` 路径文件数由 2 → 0。

## 保留项

- `RulesReloadListener.itemIdOf`/`foodOverrideIdOf` 的命名空间路径推导仍是兼容回退；是否移除需外部数据包兼容策略，本轮不动。
- `docs/DESIGN.md:1879-1880` 仍以 `binding/items/minecraft/stone.json` 为例；该文件在主目录有他人未提交改动，按约定未触碰，由整合者更新。
- 未重跑全量单测/GameTest（数据迁移，仅跑相关 5 个测试类）。
