# D27 证据：retainedProductStallsAndResumesAfterDrain 锚点缺失复现

状态：已完成（旧日志核对 + 当前 HEAD 隔离复跑）。未改生产代码。
结论：**当前 HEAD 无法复现**；旧失败来自更早代码状态的测试前置脆弱性，不是可归因于当前代码的产品错误。

## 旧失败证据

- 日志：`build/empty-recipient-check/run/logs/latest.log`，2026-12-18 21:39:15：
  `retainedproductstallsandresumesafterdrain failed ... ! water/lava anchor compositions missing`。
- 该隔离副本**没有 `.git`**，目录时间 2026-12-18 21:27:58，早于当前 HEAD 之后的多轮修复；不能当作当前代码的结果（H1-IMPLEMENTATION 也注明这是主档迁移之前的结果）。
- 同一日志显示失败前的共享状态变化：
  - 21:39:08 `binding snapshot: stale (saved fingerprint=-3085526994619288317 current=4145009850194098994); reset and rebuilding`
  - 21:39:10 `saved 1225 compositions ... seed=350705582755287186`
  - 21:39:14 提取 batch 运行，21:39:15 失败。
  - 21:39:19 起才出现 `binding rebuild` 与 `serial_bindin_*` batch，即失败前没有绑定重建测试。

## 测试前置条件

`ExtractionGameTests.retainedProductStallsAndResumesAfterDrain`（`:41-48`）直接读全局 `CompositionStore.get(minecraft:water_bucket / lava_bucket)`；为空即失败。`CompositionStore.get` 无回退（`CompositionStore.java:31-33`），而全仓测试有 43 处 `CompositionStore.clear()`（含 GameTest）。该测试原 batch 为 `liquid_behavior_extraction`，与 `takingAPhaseClosesTheLedger` 共用，且后者同样修改全局 `FluidRules`/`ExtractionRules`（`try/finally` 恢复）。按 BUGS W50 的既定策略，读写共享 Store 或全局规则的 GameTest 应有独立 `serial_*` batch；此 batch 未被串行化。

## 当前 HEAD 隔离复跑（worktree `d27-anchor-repro`，HEAD `3926d28`）

| 运行 | 条件 | 结果 |
|---|---|---|
| run 1 | 全新世界，旧 batch 名 | **326/326 required passed**（30.06 s）；`binding snapshot: saved 1232 compositions ... seed=0`；无 `anchor compositions missing` |
| run 2 | 修改 batch 名后，同一世界重启 | **326/326 required passed**（29.01 s）；`binding snapshot: loaded 1232 ... seed=0`；`Running test batch 'serial_liquid_behavior_extraction:0' (2 tests)` |

两次均 `BUILD SUCCESSFUL`。旧副本 `seed=350705582755287186`、1225 条、distinct=216；当前 `seed=0`、1232 条、distinct=216。种子不同不直接解释失败，因为锚点应由编译产物提供，与种子无关；旧副本的差异只能说明它是不同的世界/代码状态。

## 采取的最小修复

把 `ExtractionGameTests` 两个测试的 batch 改为 `serial_liquid_behavior_extraction`。理由：它们读取共享 `CompositionStore` 并修改全局规则，符合 W50 已定策略；该改动只影响测试调度，不改变测试断言或产品行为。

## 未覆盖

- 没有人为注入 `CompositionStore.clear()` 来强制复现竞态，因此“旧失败的具体触发者”仍未确定；只能证明当前 HEAD 两次运行均通过且旧副本不是当前代码。
- 旧副本的世界/数据状态不可重建（无 `.git`），无法逐字段比对。
