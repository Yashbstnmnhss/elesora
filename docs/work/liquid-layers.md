# Liquid layers work report

## Changes

### W25 — pairwise miscibility grouping

- `LiquidLayers.of` no longer uses union-find over the pairwise `miscible()` predicate.
- Selected species are ordered by `CompositionData::canonicalKey` and grouped greedily into landmark groups; a species joins the first group only when it is `miscible()` with every existing member. Otherwise it starts a new group.
- Species beyond the species budget are assigned to the nearest group whose every member is miscible with them; if no compatible group exists, a new group is started instead of breaking the pairwise invariant or dropping the species.
- Density ordering, volume/mole conservation, and `volumeShare` are unchanged.
- Added `LiquidLayersTest.miscibleLayersArePairwiseMiscibleWithoutTransitiveClosure` using polarities 0 / 0.4 / 0.8 and `polarity_gap` 0.5, asserting A and C never share a layer and volume/moles are conserved.

### W28 — variantId in ContentCell signature

- `ContentCell.signature(CompositionData)` now includes `count.variantId()` alongside `elementIndex` and `count`, matching `CompositionData.canonicalKey()`.
- Added `ContentCellTest.speciesDifferingOnlyByVariantIdBothSurvive`, constructing a cell with two species differing only by `ElementCount.variantId` and asserting both survive with their amounts.

## Tests

Command:

```
.\gradlew.bat test --tests "*LiquidLayers*" --tests "*ContentCell*"
```

Result: `BUILD SUCCESSFUL`

Test suites:

- `LiquidLayersTest`: 6 tests, 0 failures, 0 errors
- `LiquidLayersBudgetTest`: 4 tests, 0 failures, 0 errors
- `ContentCellTest`: 11 tests, 0 failures, 0 errors
- `ContentCellOrderTest`: 2 tests, 0 failures, 0 errors

## Commits

- `30c5b58` — `fix(liquid): require pairwise miscibility when grouping liquid layers (W25)`
- `bd0be3c` — `fix(liquid): include variantId in ContentCell species signature (W28)`

## Newly noticed issue

- `docs/systems/07-materialize.md` §9.1 still describes `LiquidLayers.of` as union-find grouping followed by density-span splitting. The implementation is now landmark grouping on pairwise miscibility, so that documentation is stale (not edited here per task scope).
