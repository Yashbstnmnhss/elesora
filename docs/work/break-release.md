# Break release work report

Worktree: `break-release`. Scope: W42 (breaking an incomplete waterlogged block that
holds an Elesora cell leaves a residual sliver and stale vanilla water) plus the
vanilla-water control group for the visual matrix. No other system changed.

## Reproduction

The W42 manifest from the previous matrix run (`stairs/break` sequence):

| t | block before (frozen) | holder after | cell after | delta |
|---|---|---|---|---|
| 0 | `oak_stairs[waterlogged=true]` | `content_field` | `Ho2Sh2:v0.2` | 0 |
| 1 | `oak_stairs[waterlogged=true]` | `content_field` | `Ho2Sh2:v0.009331` | 0 |
| 2-4 | `oak_stairs[waterlogged=true]` | `content_field` | `Ho2Sh2:v0.009331` | 0 |
| 5 | `oak_stairs[waterlogged=true]` | `content_field` | `Ho2Sh2:v0.009331` | dV=-0.08 |
| 6 | `oak_stairs[waterlogged=true]` | `content_field` | `Ho2Sh2:v0.009331` | 0 |

The new GameTest `LiquidPlaceBreakGameTests.breakingWaterloggedBlockReleasesTheWholeCell`
reproduces the same path with a real `ServerLevel.destroyBlock` (before the fix it failed
with `vanilla fluid left at the broken focus: Block{minecraft:water}[level=0]`).

## Root cause

1. Breaking a waterlogged block leaves a vanilla `minecraft:water[level=0]` source at the
   position (the block's waterlogged fluid becomes a water block).
2. The `NeighborNotifyEvent` break handler only converted the cell when the position was
   air. A water block is "free" for `ContentCapacity`, so `LiquidFieldManager.canHold`
   returned true and the handler returned early: the cell stayed in the `ContentField`
   and the vanilla water was never removed.
3. `LiquidFieldTicker.spread` then moved at most 40% of the remaining cell per direction
   into adjacent air (`0.2 * 0.6 * ... = 0.009331`), leaving the sliver in the field at
   the water position. The water block kept rendering underneath it.
4. `LiquidFieldManager.sync` builds its payload from the `ContentField` only. Once a cell
   has moved into a block entity the payload can be empty, the client drops the position,
   and `LiquidBlockRendererMixin` stops suppressing the vanilla water there.
5. The manifest's `blockBefore` is captured at t0 and reused for the later ticks of a
   sequence by design (`sequenceBlockBefore`); the probe does not re-run its setup. It was
   impossible to tell that from the old manifest because no per-tick block state was
   recorded - `blockAfter` now is.

## Fix

`Elesora.java`, `NeighborNotifyEvent` break handler:

- a `plainFluid` check (`!state.getFluidState().isEmpty()` and not waterlogged and not a
  `SubstanceLiquidBlock`) now treats a vanilla fluid block at the focus as displaced;
- the focus cell is cleared first, then the vanilla fluid block is replaced by air, then
  the whole cell is converted into a `SubstanceLiquidBlock` (LEVEL from its volume) whose
  block entity receives the actual cell - the cell is transferred, never rebuilt from the
  composition;
- when the position cannot be replaced the cell is spilled instead (unchanged path);
- the field payload is synced exactly once at the end;
- waterlogged carriers still keep their cell (`canHold` + not a plain fluid), so the W30
  place behavior is unchanged.

The paired-control run shows the result for `stairs/break`: the focus becomes
`elesora:substance[level=6]` holding the full `0.2` cell in the block entity instead of a
`minecraft:water` block with a `0.009331` field sliver. The GameTest additionally asserts
that the focus has no sliver left after 20 more ticks (the flowing phase drains it).

## Control group

Every sequence capture now runs twice: `variant=elesora` (our cell) and `variant=water`
(vanilla water at the same position, no content cell). Control screenshots carry the
`_water` suffix; the manifest entry carries `variant`, and - for both variants - the fresh
per-tick `blockAfter`, `fluidAfter` (`<fluid>[amount=<n>]`) and `fluidAmount`.

| sample scene | vanilla control |
|---|---|
| waterloggable extreme (`stairs`, `slab`, `fence`, `wall`, `pane`, both trapdoors, `door_open`) | same block, `waterlogged=true`, no content cell |
| `air`, `place` target | `minecraft:water` source at the focus |
| `carpet`, `solid` | sample block stays, water source above it |
| layered `a/b/c/d/e` | `minecraft:water` source at the focus |

The 13 curated captures have no control (the content-display carrier has no vanilla-water
counterpart).

### Break at t1 (the W42 case)

| sample | ours block | holder | vol | moles | water block | water fluid | amount |
|---|---|---|---|---|---|---|---|
| air | Block{minecraft:air} | content_field | 0.023328 | 0.5 | Block{minecraft:water}[level=0] | minecraft:water[amount=8] | 8 |
| carpet | Block{elesora:substance}[level=4] | block_entity | 0.5 | 0.5 | Block{minecraft:air} | empty | 0 |
| door_open | Block{minecraft:air} | none | 0 | 0 | Block{minecraft:air} | empty | 0 |
| fence | Block{elesora:substance}[level=4] | block_entity | 0.5 | 0.5 | Block{minecraft:water}[level=0] | minecraft:water[amount=8] | 8 |
| pane | Block{elesora:substance}[level=4] | block_entity | 0.5 | 0.5 | Block{minecraft:water}[level=0] | minecraft:water[amount=8] | 8 |
| slab | Block{elesora:substance}[level=5] | block_entity | 0.4 | 0.4 | Block{minecraft:water}[level=0] | minecraft:water[amount=8] | 8 |
| solid | Block{elesora:substance}[level=7] | block_entity | 0.08 | 0.08 | Block{minecraft:air} | empty | 0 |
| stairs | Block{elesora:substance}[level=6] | block_entity | 0.2 | 0.2 | Block{minecraft:water}[level=0] | minecraft:water[amount=8] | 8 |
| trapdoor_closed | Block{elesora:substance}[level=4] | block_entity | 0.5 | 0.5 | Block{minecraft:water}[level=0] | minecraft:water[amount=8] | 8 |
| trapdoor_open | Block{elesora:substance}[level=4] | block_entity | 0.5 | 0.5 | Block{minecraft:water}[level=0] | minecraft:water[amount=8] | 8 |
| wall | Block{elesora:substance}[level=4] | block_entity | 0.5 | 0.5 | Block{minecraft:water}[level=0] | minecraft:water[amount=8] | 8 |

`air` is the deliberate no-block control: nothing is broken, so the forced cell stays in
the field. For every waterloggable sample the broken cell is now a whole flowing cell in a
block entity, and no break row has a vanilla water block left at the focus.

### stairs/break, per tick

| t | ours block | holder | cell | vol | moles | water block | water fluid | amount |
|---|---|---|---|---|---|---|---|---|
| 0 | Block{minecraft:oak_stairs}[facing=north,half=bottom,shape=straight,waterlogged=true] | content_field | Ho2Sh2 | 0.2 | 0.2 | Block{minecraft:oak_stairs}[facing=north,half=bottom,shape=straight,waterlogged=true] | minecraft:water[amount=8] | 8 |
| 1 | Block{elesora:substance}[level=6] | block_entity | Ho2Sh2 | 0.2 | 0.2 | Block{minecraft:water}[level=0] | minecraft:water[amount=8] | 8 |
| 2 | Block{elesora:substance}[level=6] | block_entity | Ho2Sh2 | 0.2 | 0.2 | Block{minecraft:water}[level=0] | minecraft:water[amount=8] | 8 |
| 3 | Block{elesora:substance}[level=6] | block_entity | Ho2Sh2 | 0.2 | 0.2 | Block{minecraft:water}[level=0] | minecraft:water[amount=8] | 8 |
| 4 | Block{elesora:substance}[level=6] | block_entity | Ho2Sh2 | 0.2 | 0.2 | Block{minecraft:water}[level=0] | minecraft:water[amount=8] | 8 |
| 5 | Block{elesora:substance}[level=6] | block_entity | Ho2Sh2 | 0.2 | 0.2 | Block{minecraft:water}[level=0] | minecraft:water[amount=8] | 8 |
| 6 | Block{elesora:substance}[level=6] | block_entity | Ho2Sh2 | 0.2 | 0.2 | Block{minecraft:water}[level=0] | minecraft:water[amount=8] | 8 |

Paired screenshots: `run/screenshots/vis_stairs_break_oblique_t0..t6.png` and
`..._t0..t6_water.png`. The full 195-row table is
`run/elesora/visual-matrix/compare.csv` (generated by
`tools/visual-compare.ps1 -Manifest run\elesora\visual-matrix\manifest.json`).

Summary of the paired run: 195 rows (182 paired + 13 curated without a control),
`block-differs=132`, `volume-differs=162`, no missing Elesora entry.

## Verification

Unit tests:

```
.\gradlew.bat test --rerun-tasks --console=plain
BUILD SUCCESSFUL in 22s
suites=130 tests=487 failures=0 errors=0 skipped=0
```

GameTests:

```
.\gradlew.bat runGameTestServer --console=plain
========= 148 GAME TESTS COMPLETE IN 10.64 s ============
All 148 required tests passed :)
BUILD SUCCESSFUL in 26s
```

Client matrix with the water control:

```
$env:ELESORA_LIQUID_MATRIX='1'; $env:ELESORA_SCENE_EXIT='1'; $env:ELESORA_QUICKPLAY='matrix'; .\gradlew.bat runClient
liquid matrix: start origin=BlockPos{x=18, y=-56, z=-8} ... captures=377 bounded=true
...
liquid matrix: CLEANUP restored ... captures=377 pendingShots=0 manifest=.\elesora\visual-matrix\manifest.json
liquid matrix: exit requested
BUILD SUCCESSFUL in 3m 47s
```

No summary line has `fail>0` (all 377 captures pass their assertions; `anomalies=0`).
The run needs `run/options.txt` with `onboardAccessibility:false` in a fresh run directory,
otherwise the first-launch onboarding screen blocks quick play.

## Commits

- `931f09f` fix(liquid): release a broken waterlogged cell instead of stranding it
- `61956ae` feat(visual): pair every matrix sequence with a vanilla-water control
- this document (separate docs commit)

## New issues (no BUGS ID)

- The 6-tick BREAK window ends before the viscosity-scaled fluid tick
  (`flow rate 10 * viscosity / 1000` = 6-10 ticks), so the matrix shows the immediate
  post-break state for both variants; the flow phase itself is covered by the GameTest
  (focus fully empty after 20 more ticks). A longer window would need a smaller plan.
- The PLACE control does not show a placed block for the vanilla water in the window: the
  focus stays `minecraft:water[level=0]` after `useItemOn` reports SUCCESS, while the
  Elesora variant converted to `elesora:form_block` at t4 in this run. The placement
  outcome is independent of the break path; the rows are recorded verbatim instead of
  being reinterpreted.
- The matrix clears and restores cells only in the +-7 region around the origin. Liquid
  that flows outside it between captures is not reclaimed, so a long paired run can carry
  stray cells into later scenes; the cleanup guarantee in `visual-matrix.md` should be
  read with that limit.
