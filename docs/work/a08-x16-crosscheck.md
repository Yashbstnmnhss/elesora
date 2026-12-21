# A08 · 复核 BUGS X16（规范排序 / 确定性）2026-12-21

状态：只读复核 + 窄单测，未改代码。基线 `HEAD 9646dbd` 干净 worktree（不含主目录未提交液体改动）。

## X16 原文要点（`docs/BUGS.md:167`）

标记"已修复 2026-12-15"：`Map.copyOf` 顺序未指定，下游按该顺序累加/分配容量。修复：`CompositionData.canonicalKey()`；`LiquidLayers.Layer` 构造器将 `amounts`/`species` 规范化为按 `canonicalKey` 排序的不可变 `LinkedHashMap`/List；`ReservoirHeat.State.species` 规范化排序并分数归一，`ReservoirHeat.snapshot` 改 `TreeMap` 不可变视图；`ContentCell` 用排序 `LinkedHashMap`，`ContentField.snapshot` 用 `TreeMap`；新增单测 `LiquidLayersTest.layerAmountsKeepCanonicalOrderIndependentOfInsertion`、`reservoirSpeciesKeepCanonicalOrderAndFractions`。

## 本次证据

- `CompositionData.canonicalKey()`（`binding/CompositionData.java:50-52`）现委托 `identity.key()`（`SpeciesIdentity.java:85-93`：逐 `elementIndex:variantId:count,` + 可选 `#structureHash`）；`displayOrderKey()`（`CompositionData.java:46-48`）= `formula + "|" + canonicalKey()`。X16 原文说 canonicalKey 含 formula，现拆分到 displayOrderKey；属后续细化，排序结果仍确定。
- `LiquidLayers.Layer`（`LiquidLayers.java:18-34`）用 `TreeMap` 按 `displayOrderKey()` 排序后在 `LinkedHashMap` 重建，`amounts` 为 `Collections.unmodifiableMap(ordered)`、`species = List.copyOf(ordered.keySet())`；无 `Map.copyOf`。
- `ReservoirHeat.State`（`ReservoirHeat.java:49-73`）同样按 `displayOrderKey()` 排入 `LinkedHashMap`，总和非零时保持分数归一；`ReservoirHeat.snapshot` 返回 `unmodifiableMap(new TreeMap<>(...states))`（`:334`）。
- 单测位置：`LiquidLayersTest.java:116` `layerAmountsKeepCanonicalOrderIndependentOfInsertion`、`:135` `reservoirSpeciesKeepCanonicalOrderAndFractions`（都在 `LiquidLayersTest` 中，X16 未写类名）。
- 窄单测（`x16-test.log`）：

```
.\gradlew.bat test --tests "com.agsl.elesora.materialize.liquid.LiquidLayersTest" --tests "com.agsl.elesora.materialize.liquid.ReservoirHeatTest" --console=plain
EXIT=0  BUILD SUCCESSFUL in 9s
TEST-...LiquidLayersTest.xml: tests=7 failures=0 errors=0
TEST-...ReservoirHeatTest.xml: tests=8 failures=0 errors=0
```

## 结论

X16 修复结论仍成立且可复验：层/水库状态按确定 key 排序、无 `Map.copyOf` 参与顺序、相关单测 15/15 通过。**未发现新缺陷**；仅 `canonicalKey`/`displayOrderKey` 职责拆分与单测类名属文档描述漂移（不改旧行）。

## 覆盖

scope `a08-x16`：X16 行、`CompositionData.java`、`SpeciesIdentity.java`、`LiquidLayers.java`、`ReservoirHeat.java`、`ContentField.java`、`ContentCell.java`、`LiquidLayersTest.java`、`ReservoirHeatTest.java`，由 `audit-coverage.ps1 -Record/-DeclareComplete` 登记。
