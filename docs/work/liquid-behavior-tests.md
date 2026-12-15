# Liquid behavior tests work report

Worktree: `liquid-behavior-tests`. Scope: new automated tests for the liquid system;
no production code changed.

## New tests

### `LiquidMiscibilityChainTest` (unit)

- `chainEndsNeverShareALayer`: builds a polarity chain A~B, B~C with A!~C and asserts
  `LiquidLayers.of` never puts A and C in one layer, every layer is pairwise miscible,
  layer moles/volumes equal the cell totals and every cell species lands in exactly one
  layer. This is the W25 regression guard.
- `chainEndsStayApartWhenThePolarMiddleSpeciesIsScarce`: same chain with A and B at
  0.01 moles against 5.0 polar moles; the scarce bridge must not pull A and C together.
- `budgetAssignmentKeepsEveryLayerPairwiseMiscible`: a 36-species cell (over the
  24-species budget) forces the over-budget assignment path; every layer must stay
  pairwise miscible, every species must appear once and moles/volumes must conserve.

### `LiquidArtifactGuardTest` (unit)

Guard for the reported "blue region with empty formula" artifact. A renderable cell
must have a non-empty formula and at least one layer; layer volume sum must equal the
cell volume; layer mole sum must equal the cell moles; every layer species must have a
positive amount, a positive volume share, a non-empty formula and appear in exactly one
layer.

- `curatedCellsNeverRenderALayerWithoutFormulaOrVolume`: single species, miscible pair,
  immiscible pair, A~B~C chain, and a 36-species cell.
- `randomCellsNeverRenderALayerWithoutFormulaOrVolume`: 200 deterministic random cells.
- `layerBudgetKeepsEverySpeciesWithVolume`: `LiquidFieldManager.budgetLayers` with a
  budget of 1 keeps positive-amount species and redistributes the dropped volume.
- `smallMoleCellKeepsItsFormula`: a 0.001-mole cell must still produce a formula.
- `cellHoldingAnEmptySpeciesNeverLayersIntoAnEmptyFormula`: `ContentCell` must not keep
  `CompositionData.EMPTY`.

### `LiquidBehaviorConservationGameTests` (GameTest)

- `placeThenBreakWaterloggedBlockConservesFieldBlockAndLedger`: puts a cell into a
  waterlogged block, posts the placement event, asserts placement keeps the cell,
  breaks the block and after 20 ticks asserts, over `ContentField` +
  `SubstanceLiquidBlockEntity` + `ContentLedger` environment (+ gas):
  - moles are not created and not lost without a vent entry;
  - volume is not created and not lost without a vent entry;
  - if there is no vent entry at all the content is exactly unchanged;
  - the broken block leaves liquid somewhere (no silent deletion).
  A unique `batch` keeps it serial against the shared `ServerLevel` stores.

### `LiquidReactionProgressGameTests` (GameTest)

- `reactionConsumesReactantProducesGasAndResumesAfterProductRemoval`: with the
  water/lava reaction anchor present, ticks `LiquidFieldTicker` 10 times and asserts the
  reactant strictly decreases and the product gas strictly increases every tick, with no
  two-tick stall followed by a jump. It then absorbs the product gas and ticks 5 more
  times, asserting the reaction resumes (reactant decreases again, new gas appears).
  Evaporation is disabled locally for the duration and the rule is restored in a
  `finally`.

### `LiquidFlowContinuityGameTests` (GameTest)

- `spreadProgressesEveryTickWhileCapacityRemains`: an air cell surrounded by
  waterlogged blocks is refilled every tick; the moles stored in the neighbours must
  strictly increase every tick and must not show a two-tick stall followed by a jump.
  Evaporation is disabled locally and restored in a `finally`.

## Results

### Unit tests

Command:

```
.\gradlew.bat test --console=plain
```

Result: `477 tests completed, 2 failed`, `BUILD FAILED`:

```
LiquidArtifactGuardTest > smallMoleCellKeepsItsFormula() FAILED
    org.opentest4j.AssertionFailedError at LiquidArtifactGuardTest.java:104

LiquidArtifactGuardTest > cellHoldingAnEmptySpeciesNeverLayersIntoAnEmptyFormula() FAILED
    org.opentest4j.AssertionFailedError at LiquidArtifactGuardTest.java:111
```

Both failures are the findings below. All other new unit tests pass, including the W25
chain guards, the 200 random artifact-guard cells and the layer budget guard.

### GameTests

Command:

```
.\gradlew.bat runGameTestServer --console=plain
```

Result: `147 GAME TESTS COMPLETE IN 12.08 s`, `All 147 required tests passed :)`,
`BUILD SUCCESSFUL`.

An earlier run of the same command failed one test,
`spreadprogresseseverytickwhilecapacityremains`, with
`stored in neighbours did not increase at step 1: [0.0, 0.0, 0.0, 1.3333333333333326]`.
That was a defect in the new test, not in the product: the test placed its blocks at
`CENTER + 400` on Y, above the level build height, so the waterlogged neighbours were
never placed and the first real transfer happened only when the source overflowed.
After lowering the offsets (`+160`, `+200`, `+240`) the final run passes.

## Newly found bugs (described, no IDs)

1. **`ContentCell.mixture()` rounds sub-half-atom amounts away.** `mixture()` rounds
   each element total to an `int` and drops totals below 0.5. A cell holding
   0.001 moles of a one-atom species therefore has an empty mixture.
   `LiquidFieldManager.sync` computes the tint from `cell.mixture()`, so the cell is
   drawn with the neutral blue fallback (`SubstanceTint.NEUTRAL = 0xB8C6D9`) and an empty
   formula: the reported "blue region with empty formula". `LiquidLayerTooltip.mixture`
   has the same rounding. Evidence:
   `LiquidArtifactGuardTest.smallMoleCellKeepsItsFormula()` fails with
   `mixture() rounded a sub-half-atom amount away: {CompositionData[formula=X3X5, counts=[... count=1]]=0.001}`.

2. **`ContentCell` keeps `CompositionData.EMPTY`.** `ContentCell.canonical()` only
   filters null keys and non-positive amounts, so a species with formula `""` and no
   counts survives. `LiquidLayers.of` then emits a layer whose only species has an empty
   formula and `LiquidLayerTooltip.label` returns that empty label while the tint is the
   neutral blue: a second "blue region with empty formula" path. The `ContentCell`
   codec and `ContentField.readCell` can both produce such an entry. Evidence:
   `LiquidArtifactGuardTest.cellHoldingAnEmptySpeciesNeverLayersIntoAnEmptyFormula()`
   fails with `ContentCell kept an empty species: {CompositionData[formula=, counts=[]]=1.0}`.

## Commits

- `da3f1c8` test(liquid): add miscibility chain regression tests
- `a6402e5` test(liquid): add render artifact guard for layered cells
- `00c6079` test(liquid): add reaction progress and flow continuity gametests
- `f70dc8a` test(liquid): add waterlogged place/break conservation gametest
- this document (separate docs commit)
