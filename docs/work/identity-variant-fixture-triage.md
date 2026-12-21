# 身份/单位失败定位：世界质量快照变体越界（2026-12-21）

状态：测试夹具修复 + GameTest 前后对照，**未改生产代码**。基线为干净 worktree `HEAD 07453d1`（不含主目录未提交的液体改动）。

## 根因

`rules/isotopes.json:2-3` 规定 `min_variants=1, max_variants=3`，因此世界中合法变体 id 只有 `0..2`。`WorldMassBasis.fromModel`（`binding/query/WorldMassBasis.java:113-146`）只把实际生成的变体写入质量快照，`Elesora.java:355` 用该快照调用 `ElementMass.install`。`ElementMass.mass`（`substance/element/ElementMass.java:42-58`）在同 seed 快照中查不到 key 时抛出 `Element variant absent from world mass snapshot`（`:50`）。

多个 GameTest 夹具硬编码了越界变体 id（`3/4/5/6/7/9`），导致断言在到达到测试目标之前就抛出该异常。这是**测试夹具缺陷**，不是化学身份或守恒实现缺陷；生产侧的严格抛错符合"未知不等于零、不得用任意数字补齐"。

## 修改（仅测试夹具）

| 文件 | 修改 | 理由 |
|---|---|---|
| `src/test/java/com/agsl/elesora/materialize/form/H1DropFormMolGameTests.java:89` | `ElementCount(element.index(), 3, count)` → 变体 `0` | 合法主变体 |
| `src/test/java/com/agsl/elesora/materialize/form/H1DropGasRejectGameTests.java:223,226` | 同上 ×2 | 合法主变体 |
| `src/test/java/com/agsl/elesora/materialize/form/H1DropStackBoundaryGameTests.java:233,234` | 同上 ×2；`:510,633,739` 的 `ElementCount(0,9,1)` → `ElementCount(1,0,1)` | 前者取合法主变体；后者以**不同元素**保持"异组成占位"语义 |
| `src/test/java/com/agsl/elesora/materialize/liquid/LiquidConservationFixGameTests.java:262` | `VARIANT` 变体 `7` → `1` | 保持非主变体（`:451` 的 `allMatch(mainVariant)` 守卫要求），且 id 合法 |
| `src/test/java/com/agsl/elesora/materialize/liquid/LiquidJointSettlementGameTests.java:484-488` | helper 用 `Math.floorMod(variant, max(1, IsotopeParameters.get().maxVariants()))` 归一变体，formula 仍保留原标签 | 按规则派生合法 id，不改各夹具的身份区分 |

## 前后证据（同一命令，同一 worktree）

命令：`.\gradlew.bat runGameTestServer --console=plain`（完整输出保存在 `C:\Users\yang\AppData\Local\Temp\opencode\gametest-variant-fix.log` 与 `gametest-variant-fix2.log`）

| 阶段 | 结果 |
|---|---|
| 修复前（上一 worktree 基线） | `329 GAME TESTS COMPLETE`，`30 required tests failed`，全部 29 个不同失败名均为 `Element variant absent from world mass snapshot`（含重复项 30） |
| 第 1 轮修复后 | `329 COMPLETE`，`20 failed`（form/矩阵部分解除） |
| 第 2 轮修复后 | `329 COMPLETE`，`14 failed`；其中 9 项变为 `identity fixture collapsed`（`VARIANT` 被我误设为主变体），3 项仍越界，2 项转为真实预算断言 |
| 第 3 轮修复后（当前） | `329 COMPLETE IN 28.32 s`，**`3 required tests failed`** |

第 3 轮剩余失败（均为**新的、不同语义的**断言，不再是越界异常）：

```
overheatgasbudgetmergeablenodeacceptsatfullbudget ! mergeable existing node at full budget did not accept exactly once
reverseformreactionmergeablenodeacceptsatfullbudget ! mergeable reverse release at full budget did not accept exactly once
overheateditemtransitionsandconservesledger ! overheated solid item survived phase transition: 1 elesora:form_ingot
```

其中 `overheateditemtransitionsandconservesledger` 此前被越界异常掩盖，修复夹具后才真正执行到断言。这 3 项属于气体预算/Form 相变行为，不在本次夹具修复范围内；需要独立反例与更强契约判断，不在本切片宣称已修复。

## 覆盖与边界

- scope `identity-variant-fixtures`：5 个修改过的测试文件，由 `audit-coverage.ps1 -Record/-DeclareComplete` 登记。
- 未改任何 `src/main/java`、rules JSON 或 datapack；`git diff --stat` 仅测试文件。
- 未运行 smoke / 客户端；GameTestServer 为隔离 worktree 内运行，不触碰主目录 `run/`。
- 合并主目录未提交的液体改动后仍需重跑：剩余 3 项可能受那些改动影响。
