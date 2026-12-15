# Cell mixture fix work report

Worktree: `cell-mixture-fix`. Scope: fix the "blue region with empty formula"
artifact (W40) in `ContentCell` and its duplicate in `LiquidLayerTooltip`; no other
system changed.

## Root cause

1. `ContentCell.mixture()` summed `element count * moles` per element, rounded each
   total to `int` and dropped every total below 0.5. A cell holding 0.001 moles of a
   species therefore produced an empty mixture. `GasSubstance.of` turns an empty
   mixture into the synthetic substance with formula `""` and the neutral tint, and
   `LiquidFieldManager.sync` derives the field tint from `cell.mixture()`: the cell is
   drawn neutral blue with an empty formula. `LiquidLayerTooltip` carried a verbatim
   copy of the same rounding for layer tints.
2. `ContentCell.canonical()` only filtered null keys and non-positive amounts, so a
   species equal to `CompositionData.EMPTY` (formula `""`, no counts) survived.
   `LiquidLayers.of` could then emit a layer whose only species had an empty formula
   while the tint fell back to neutral blue. The `ContentCell` codec/stream codec and
   `ContentField.readCell` all construct through `canonical()`, so persisted or
   networked data could reach this state.

## Changes

- `ContentCell.canonical()`: drops species where `CompositionData.empty()` is true
  (`!entry.getKey().empty()`), keeping the existing `TreeMap`-by-signature ordering.
- `ContentCell.mixture()`: now delegates to a new
  `ContentCell.mixture(Map<CompositionData, Double>)`. Each positive element total
  becomes `Math.max(1, (int) Math.round(total))`; non-positive totals are skipped.
  This keeps the existing rounding for normal amounts, gives every contributing
  element at least one atom, and never returns empty for a non-empty cell. Counts
  stay bounded by the rounded totals, so downstream `O(atoms)` work
  (`CompoundGenerator`, `MoleculeGraphBuilder`, heat capacity) cannot explode the way
  rescaling a trace element up to the smallest total would.
- `LiquidLayerTooltip`: deleted the private duplicate rounding and calls
  `ContentCell.mixture(layer.amounts())`.
- Consumers of `mixture()` checked for rounding assumptions: `LiquidFieldManager.sync`
  (field and per-layer tint), `LiquidFieldTicker` (evaporation `CompoundGenerator`,
  `LatentHeat`, `placedComposition`), `LiquidCarrier.sampleOf`, `Miscibility.density`,
  `SubstanceLiquidBlockEntity.refresh` and `LiquidVisualMatrixProbe`. All expect a
  usable composition for a non-empty cell; none depends on `mixture()` being empty.
- `ContentCellTest.mixtureKeepsEveryElementOfATinyCell`: regression guard for a mixed
  0.001-mole cell.

## Test results

### Unit tests

Command:

```
.\gradlew.bat test --console=plain
```

Result: `BUILD SUCCESSFUL in 11s` with 130 suites / 486 tests / 0 failures /
0 errors / 0 skipped (counted from `build/test-results/test/*.xml`). The added test
raises the previous 485 to 486. The two W40 guards now pass:

```
LiquidArtifactGuardTest > smallMoleCellKeepsItsFormula() PASSED
LiquidArtifactGuardTest > cellHoldingAnEmptySpeciesNeverLayersIntoAnEmptyFormula() PASSED
```

### GameTests

Command:

```
.\gradlew.bat runGameTestServer --console=plain
```

Result:

```
147 GAME TESTS COMPLETE IN 2.581 min
All 147 required tests passed :)
BUILD SUCCESSFUL in 2m 55s
```

## Commits

- `1d0c285` fix(liquid): keep sub-half-atom elements and drop empty species in cells
- `9a63ada` test(liquid): guard tiny cell mixtures against element loss
- this document (separate docs commit)

## Newly found issue (no BUGS ID)

`ReservoirHeat.State.composition()` repeats the same absolute-rounding pattern
independently of `mixture()`: a reservoir that holds only trace amounts can project
`CompositionData.EMPTY`. Left unchanged here because it is a separate mechanism
outside this slice.
