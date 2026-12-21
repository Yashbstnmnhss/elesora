# A08 · 复核 BUGS W58（凝华/凝固/逆向释放守恒）2026-12-21

状态：只读复核，未改代码。基线 `HEAD 5584de8` 干净 worktree（不含主目录未提交液体改动）。

## W58 原文要点（`docs/BUGS.md:320`）

微量凝华和整格凝固可凭空增减物质。现在库存不足、混合物或非整单位液体暂不生成整块；正向反应按伙伴计量系数扣除，逆向释放失败不替换主体。验证 GameTest：`liquidSolidifiesIntoFormAndConservesLedger`、`gasDepositsIntoFormAndConservesLedger`、`reversePartnerReleaseConservesMassHeatAndBudget`。

## 本次证据（源码守卫）

- `FormThermal.solidifyLiquid`（`FormThermal.java:272-316`）：
  - `cell.empty()` 返回 false（`:278-280`）；
  - 仅允许空气或 `SubstanceLiquidBlock`（`:281-284`）；
  - **混合物不凝固**：`cell.moles().size() != 1` 直接返回 false（`:285-287`）；
  - **非整单位不凝固**：`Math.abs(amount - reactionMoles) > 1e-9` 返回 false（`:290-292`）；
  - 只在 `state.phase() == Phase.SOLID` 时置空 cell 并 `placeSolid` + 热账闭合（`:297-315`）。
- `FormThermal.depositGas`（`FormThermal.java:318-377`）：要求 `state.phase() == Phase.SOLID`（`:343-345`），`absorbGasIdentityExact` 实际吸收满足 `requested` 才放置固体（`:363-367`）；`requested` 不足返回 false。
- `FormReaction.reactAt`（`FormReaction.java:437-470`）：逆向反应先 `releasePartner(...).released()`，失败时恢复 `reactionProgress`/`diffusionGradientUsed`/催化剂状态并 `return false`，不调用 `applyComposition`（`:451-460`）；正向反应按 `partnerMoles(...)`（`partnerCoefficient`，`:166-175`）扣除伙伴，实际吸收不足 `required` 返回 false（`:464-468`）。
- 验证 GameTest 仍存在：`FormMaterializationGameTests.java:1345`（`liquidSolidifiesIntoFormAndConservesLedger`）、`:1402`（`gasDepositsIntoFormAndConservesLedger`）、`:1959`（`reversePartnerReleaseConservesMassHeatAndBudget`）；本轮未运行 GameTest（需 `runGameTestServer`）。

## 结论与行号说明

W58 描述的四条守恒守卫在源码中均可定位；**未发现新缺陷**。原证据行号已漂移：`FormThermal.java:267,337` → 现 `solidifyLiquid:272`、`depositGas:318`；`FormReaction.java:221,442,562,624` → 现 `partnerMoles:166-175`、`releasePartner:204`、`reactAt` 相关守卫 `:437-470`（属代码增长，按 append-only 不改旧行）。

## 覆盖

scope `a08-w58`：W58 行、`FormThermal.java`、`FormReaction.java`、`FormMaterializationGameTests.java`，由 `audit-coverage.ps1 -Record/-DeclareComplete` 登记。
