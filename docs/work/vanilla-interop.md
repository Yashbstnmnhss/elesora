# vanilla-interop work report

## Changes

### W30 - incomplete waterloggable target must keep the cell

- `Elesora.java` `EntityPlaceEvent` handler: the displaced cell is now spilled only when the placed block is not a `SubstanceLiquidBlock` **and** `LiquidFieldManager.canHold(placed, event.getPos())` is false. It uses the same `canHold` predicate as the `NeighborNotifyEvent` handler, so a waterloggable/incomplete target keeps its cell in both handlers; every other target spills once (the notify handler then sees an empty cell and returns).
- `LiquidPlaceBreakGameTests.placingWaterloggableBlockKeepsTheCell`: posts a real `EntityPlaceEvent` for oak stairs over a field cell and asserts the cell is still there.

### W31 - converted-block outflow transfers the real cell

- `SubstanceFlowing.spreadTo` override: records the ticking position in a `ThreadLocal`, lets vanilla place the target block, then drains the actual `ContentCell` portion from the source `SubstanceLiquidBlockEntity` (`SubstanceLiquidBlockEntity.drain`) into the new target block entity. The requested volume comes from the target's `FluidState` amount (`amount / 8`), so moles and volume are transferred instead of recomputed from the formula.
- `SubstanceLiquidBlock.onPlace` neighbour-copy removed: the old path rebuilt the target cell as `atoms(composition.counts())` moles and `fluidAmount()/8` volume. All remaining placement paths (`LiquidFieldTicker`, conversion branch, command placement) set the cell explicitly, so the rebuild was only reachable from vanilla spread.
- `SubstanceLiquidBlockEntity.split`: exact proportional split of a cell (volume and every species), with the remainder kept rather than rounded away. `drain` applies it, refreshes the derived views, syncs the BE, and removes the source block when its cell becomes empty.
- Audited by `SubstanceLiquidBlockEntityTest` (volume/mole conservation, per-species ratio, cap at source volume, empty input, trace species) and by `LiquidPlaceBreakGameTests.convertedBlockOutflowTransfersTheActualCell` (`ContentLedger.audit` balanced across one real fluid tick, neighbouring cell received liquid, source volume decreased).
- `LiquidPlaceBreakGameTests.convertedFluidBlockKeepsItsBlockEntityAndMoles` was updated: it used to require the converted cell to stay in place forever, which encoded the W31 duplication behaviour. It now asserts that the unique probe species is conserved across conversion and 20 ticks of flow.

### W35 - sync after the conversion branch

- `Elesora.java` `NeighborNotifyEvent` conversion branch: exactly one `LiquidFieldManager.sync(level, pos)` after `holder.setCell(cell)` / the field fallback, so the client payload drops the stale field cell at that position.
- Guarded by `ElesoraLiquidHandlersTest.conversionBranchSyncsTheFieldExactlyOnce` (source-shape test, same style as `LiquidFieldTickerSyncTest`).

## Tests

Command:

```
.\gradlew.bat test --tests "*Liquid*"
```

Result:

```
> Task :test

BUILD SUCCESSFUL in 2s
8 actionable tasks: 1 executed, 7 up-to-date
```

Test suites: 19 suites, 60 tests, 0 failures, 0 skipped, 0 errors.

Game tests (run separately because they are GameTest, not JUnit):

```
.\gradlew.bat runGameTestServer
```

Result:

```
========= 137 GAME TESTS COMPLETE IN 14.83 s ======================
All 137 required tests passed :)
BUILD SUCCESSFUL in 33s
```

## Commits

- `e0f0512` - `fix(liquid): keep waterloggable cells on place and sync conversion` (W30, W35)
- `93d8f5a` - `fix(liquid): transfer the real cell on converted-block outflow` (W31)

## W32 recommendation

- Model natural water/lava as a contact boundary species: when a `ContentCell` is adjacent to a vanilla water/lava block, feed the reservoir composition (already anchored in `rules/fluid.json`) into the reaction input for that tick without consuming the infinite side, then run the normal `LiquidReaction`/`ReactionEngine` path and keep products and heat in our ledger.
- Do not drive it from the `WATERLOGGED` blockstate view (W29): the vanilla `LiquidBlock.neighborChanged` quench must not own the reaction.
- Keep it data-driven by reusing the existing water/lava anchors; no `if (block == water)` branches in code.
- The vanilla side should stay an infinite boundary only for natural reservoirs; enclosed finite vanilla water should join the ledger so conservation still holds.

## New issues (no BUGS IDs)

- `LiquidFieldManager.sync` sends a full client replacement but only includes cells near the supplied centers. A sync for one region therefore drops the client visuals of distant regions until their next sync. Noticed while adding the W35 sync; existing sync callers share the behaviour.
- `SubstanceFlowing.spreadTo` now refuses to create outflow from an empty BE cell, but an empty `SubstanceLiquidBlock` that already exists is only cleaned up by vanilla decay; there is no explicit removal in `tick`. Consider removing empty BE blocks on tick.
- `SubstanceLiquidBlockEntity.setContent` still rebuilds the cell from atom counts and `fluidAmount()/8`. It is no longer on the outflow path, but command/phase-change callers that already have real moles should prefer `setCell` to avoid a second truth.

## Scope guidance (user, 2026-12-15)

- Generalised-waterlogged blocks are not easy to fix. Keep the W30/W31/W35 fixes conservative; do not change vanilla waterlogged semantics beyond what the entry needs.
- For visual verification, use tick stepping (`/tick` freeze/step) to capture precise frames instead of relying on wall-clock timing, then compare frames.
- Always clean up temporary blocks, entities, gamerules and saved state created for probes.
