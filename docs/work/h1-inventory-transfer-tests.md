# H1 普通模型任务：InventoryTransferTest 边界补充（2026-12-22）

状态：只补纯计算单测，未改生产代码。基线 `HEAD b72fdb1` 隔离 worktree（主目录未提交改动不在内）。

## 任务来源

`docs/H1-IMPLEMENTATION.md` 本轮普通模型独立任务："为 `InventoryTransferTest` 补溢出、微量可表示边界、同组成不同结构和输入遍历顺序的测试，不能将纯计算测试报告为世界级守恒。"

## 既有覆盖与新增

原有 2 个测试：
- `partialTransferKeepsIndependentSpeciesAndInputsUnchanged`
- `rejectsOverdrawNonfiniteAndUnrepresentableCredit`

新增 3 个测试（`src/test/java/com/agsl/elesora/materialize/InventoryTransferTest.java`）：
1. `rejectsTargetOverflowAndNegativeInventory`：目标 `Double.MAX_VALUE` 加入同值溢出（`targetAfter` 非有限）拒绝；源 `+Infinity`、源/目标负库存拒绝。
2. `tinyAmountsMustBeRepresentableOnBothSides`：源=目标量=1e-12 时可表达并完成转移；目标 1e16 加 1e-12 入账被舍入为 0 拒绝；源 1.0 扣 1e-12 时 `debited` 相对误差超过 `amount*1e-9` 被拒绝（不会留下无来源增量）。
3. `sameCountsDifferentStructureAndVariantsStayDistinctAcrossInputOrders`：四个身份（同计数不同结构哈希 11/22、同元素不同变体、不同元素）以相反插入顺序的 `LinkedHashMap` 输入，`Plan` 相等且 source/target/moved 键顺序一致；逐身份源/目标/moved 数值正确；原输入 map 不被修改。

## 运行证据

```
.\gradlew.bat test --tests "com.agsl.elesora.materialize.InventoryTransferTest" --console=plain
EXIT=0  BUILD SUCCESSFUL in 1s
TEST-com.agsl.elesora.materialize.InventoryTransferTest.xml: tests=5 failures=0 errors=0
```

（首次运行因新增断言漏写 SECOND 目标值失败，修正断言后通过；未修改生产逻辑。）

## 边界

- 以上只证明 `InventoryTransfer.plan` 纯函数行为，不证明目标容量、热量、实体版本、存储提交或崩溃恢复。
- 未运行完整 `gradlew test` / `runGameTestServer`（主目录仍有未提交改动，且本切片只动单测）。
- 特别提醒：`ElementMass` 相关质量期望失败（D11×16）与 A7 反向边仍在 `H1-HANDOFF.md` 待强模型裁决，与本切片无关。
