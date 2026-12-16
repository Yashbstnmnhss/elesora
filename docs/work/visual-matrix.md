# Liquid visual matrix

Deterministic, hidden-HUD screenshot matrix for liquid rendering. Worktree:
`visual-matrix`.

## What it does

`ELESORA_LIQUID_MATRIX=1` makes `LiquidSceneProbe` hand its client tick to
`LiquidVisualMatrixProbe`; without the variable `LiquidSceneProbe` behaves exactly as
before. The matrix builds a small stone platform around the player, fills cells on the
server, freezes the integrated server with `/tick freeze`, and drives every capture with
`/tick step 1` plus client tick counters. There are no wall-clock waits.

Captures are written by the vanilla `Screenshot` path to `run/screenshots/`, and one
manifest entry per capture is written to
`run/elesora/visual-matrix/manifest.json` (rewritten after every capture, so a crash keeps
the finished entries). The manifest also carries a per-case summary and series.

## Capture plan (377 captures, bounded)

Every sequence capture is paired: the same scene runs once with the Elesora cell
(`variant=elesora`) and once with vanilla water at the same position and no content cell
(`variant=water`). Control files get a `_water` suffix (`vis_stairs_break_oblique_t1_water.png`).
The paired manifest entries are the control group: the diff between the two columns is the
behavior under test.

The 13 curated captures (no control; the content-display carrier has no vanilla-water
counterpart):

| # | file | sample | case | angle |
|---|---|---|---|---|
| 1 | `vis_a_settled_top.png` | a: two immiscible species | settled | top (90/0) |
| 2 | `vis_a_settled_oblique.png` | a | settled | oblique (45/135) |
| 3 | `vis_a_break_oblique.png` | a | real player break | oblique |
| 4 | `vis_a_flow_oblique.png` | a | flow after 20 ticks | oblique |
| 5 | `vis_b_settled_oblique.png` | b: chain A~B, B~C, A!~C | settled | oblique |
| 6 | `vis_b_settled_inside.png` | b | settled | inside (0/135) |
| 7 | `vis_b_natural_oblique.png` | b | natural waterlogged neighbour break | oblique |
| 8 | `vis_c_settled_side.png` | c: low volume 0.25 | settled | side (0/0) |
| 9 | `vis_c_settled_grazing.png` | c | settled | grazing (10/180) |
| 10 | `vis_d_settled_oblique.png` | d: same liquid in a free carrier and in waterlogged stairs | settled | oblique |
| 11 | `vis_e_settled_top.png` | e: miscible pair + immiscible third | settled | top |
| 12 | `vis_e_settled_oblique.png` | e | settled | oblique |
| 13 | `vis_e_break_oblique.png` | e | real player break | oblique |

The 11 extreme samples (`stairs`, `slab`, `fence`, `wall`, `pane`, `trapdoor_closed`,
`trapdoor_open`, `door_open`, `carpet`, `air`, `solid`) add per-tick sequences at the
fixed oblique angle, always starting at t0:

| group | samples | ticks after t0 | captures (pair) |
|---|---|---|---|
| BREAK | all 11 extremes | 6 | 154 |
| SETTLED | stairs, slab, fence, pane, trapdoor_open, carpet | 6 | 84 |
| SETTLED | layered a, b, e | 6 | 42 |
| PLACE | stairs, slab, fence, wall, pane, trapdoor_closed | 6 | 84 |

Total = 13 + 154 + 84 + 42 + 84 = 377. With 8 post-action ticks the plan would be 481,
over the cap of 400, so it is bounded to 6 ticks (this also drops the top-down t0 shots and
keeps only the oblique angle). The manifest header records `"bounded": true` and
`"plannedCaptures": 377`; `LiquidVisualMatrixPlanTest` asserts the exact count, the
pairing and the group sizes.

Control definitions (`putVanillaScene`):

| sample scene | vanilla control |
|---|---|
| waterloggable extreme (`stairs`, `slab`, `fence`, `wall`, `pane`, both trapdoors, `door_open`) | same block with `waterlogged=true`, no content cell |
| `air`, `place` target | `minecraft:water` source block at the focus |
| `carpet`, `solid` | the sample block stays, water source above it |
| layered `a/b/c/d/e` | `minecraft:water` source block at the focus |

Extreme samples and their blocks:

| sample | block at the focus | notes |
|---|---|---|
| `stairs` | `oak_stairs[waterlogged=true]` | contained void |
| `slab` | `oak_slab[waterlogged=true]` | contained void |
| `fence` | `oak_fence[waterlogged=true]` | contained void |
| `wall` | `cobblestone_wall[waterlogged=true]` | contained void |
| `pane` | `glass_pane[waterlogged=true]` | contained void |
| `trapdoor_closed` | `oak_trapdoor[open=false, waterlogged=true]` | contained void |
| `trapdoor_open` | `oak_trapdoor[open=true, waterlogged=true]` | contained void |
| `door_open` | `oak_door[open=true, waterlogged=true]` | both halves placed, cell in the lower half |
| `carpet` | `white_carpet` | no capacity; the cell is forced |
| `air` | `air` | control; no block to break, `destroyBlock` returns false |
| `solid` | `stone` | control; no void, the cell is forced |

## Per-tick sequences

Each sequence is one scene followed by capture t0, the action (break or place, settled
has none), then one `/tick step 1` per captured tick. The camera is the fixed oblique
angle for the whole sequence and the HUD stays hidden. The action path is logged:

- BREAK: `MultiPlayerGameMode.destroyBlock(pos)` followed by
  `MultiPlayerGameMode.startDestroyBlock(pos, face)`. `destroyBlock` alone destroys only on
  the client and sends no packet, so the probe also goes through `startDestroyBlock`, which
  is the real player action path and calls `destroyBlock` again in creative.
- PLACE: `MultiPlayerGameMode.useItemOn(player, MAIN_HAND, BlockHitResult)` with the block
  item matching the sample (`oak_stairs`, `oak_slab`, ...) in the selected slot, placing the
  waterloggable block into a cell that already holds liquid.
- Setup/scaffolding (platform, cells, waterlogged block) is done server-side through
  `ServerLevel.setBlock`, `ContentField.put` and `LiquidFieldManager.sync`; every scene log
  line says `setup=server-direct`.

## Assertions

The checks run inside the server-side snapshot (`LiquidVisualMatrixChecks`) and are copied
into each manifest entry as `{"name", "expected", "actual", "pass", "skipped"}`:

| name | expected | pass means |
|---|---|---|
| `conservation` | no creation: `dVolume<=0` and `dMoles<=0` over the snapshot cells | an increase is a failure; decreases are reported as vent/environment loss |
| `layer_sanity` | layers have formulas and their mole sum equals the cell sum | no empty formula, no moles without volume, no layers without species, layer sum matches |
| `miscibility_chain` | `>=2` layers and A,C separated | only for sample b while both A and C are present; skipped otherwise |
| `reaction_progress` | product moles increase, reactant moles decrease | activates only when a species set changes; skipped when no reaction anchor is detected |
| `artifact_plain_break` | volume/moles must not increase across a plain break | compares each tick of a BREAK sequence with its t0 |

The artifact guard for the previously reported "blue region with empty formula" is the
`layer_sanity` empty-formula/layers-without-species/moles-without-volume checks.

## Deltas and anomalies

Each entry has `"delta": {"volume", "moles", "layers"}` against the previous captured tick.
A sequence is flagged in `"anomaly"` when:

- three or more consecutive ticks have zero delta and the next tick jumps, or
- `abs(dVolume) > 2.5 * max(0.25, max(previousVolume, volume))` (same for moles).

The bound is a heuristic (the spread engine moves at most a cell volume per direction per
tick); it is recorded only as a flag, never as a pass/fail of a chemical assertion.

## Summary

After every capture the probe updates a per-case summary, written to the manifest
(`"summary"`) and logged at cleanup:

```
liquid matrix: SUMMARY <sample>/<case> ticks=... pass=... fail=... skip=...
  maxDVolume=... maxDMoles=... anomalies=...
```

Each summary also keeps the full `series` of `{t, volume, moles, layers}` points, so an
offline script can re-check continuity without parsing the PNGs.

## Manifest

```json
{
  "matrix": "elesora-liquid-visual",
  "world": "<level name>",
  "worldSeed": 0,
  "elementSeed": 0,
  "bounded": true,
  "plannedCaptures": 377,
  "capturedEntries": 1,
  "summary": [
    {"case": "stairs/break", "ticks": 2, "passed": 8, "failed": 0, "skipped": 1,
     "maxDeltaVolume": 0.2, "maxDeltaMoles": 0.2, "anomalies": 0,
     "series": [{"t": 0, "volume": 0.2, "moles": 0.2, "layers": 1}]}
  ],
  "entries": [
    {
      "file": "vis_stairs_break_oblique_t1.png",
      "sample": "stairs",
      "case": "break",
      "angle": "oblique",
      "variant": "elesora",
      "tickOffset": 1,
      "player": {"x": 0, "y": 0, "z": 0, "xRot": 45, "yRot": 135},
      "tick": 0,
      "clientTick": 0,
      "blockBefore": "minecraft:oak_stairs[facing=north,half=bottom,shape=straight,waterlogged=true]",
      "blockAfter": "Block{elesora:substance}[level=6]",
      "holderBefore": "content_field",
      "holderAfter": "block_entity",
      "fluidAfter": "elesora:flowing_substance[amount=2]",
      "fluidAmount": 2,
      "cellBefore": {"formula": "X2", "volume": 0.2, "temperature": 300},
      "cellAfter": {"formula": "X2", "volume": 0.2, "temperature": 300},
      "delta": {"volume": 0, "moles": 0, "layers": 0},
      "anomaly": "",
      "assertions": [
        {"name": "conservation", "expected": "no creation", "actual": "dVolume=0 dMoles=0",
         "pass": true, "skipped": false}
      ],
      "cells": [
        {"pos": [0, 0, 0], "block": "elesora:content_display",
         "volume": 1, "temperature": 300,
         "species": [{"formula": "X2", "moles": 1}],
         "layers": [{"tint": "9a6699", "volume": 0.5, "moles": 1}]}
      ]
    }
  ]
}
```

`tick` is the server game time read on the server thread just before the capture;
`clientTick` is the probe's client tick counter. `tickOffset` is the number of ticks after
the action (`0` = before it). `blockBefore`, `holderBefore` and `cellBefore` are captured at
t0 of a sequence and reused for its later ticks (they are the "before" column, not a
re-setup: `blockAfter` is read fresh at every tick); `blockAfter`, `holderAfter`,
`fluidAfter`, `fluidAmount` and `cellAfter` are captured at this tick. `fluidAfter` is
`<fluid id>[amount=<n>]` (vanilla water reports `amount=8` for a source) or `empty`.
`holder` is `content_field`, `block_entity` or `none`. `cells` lists every non-empty cell
(and substance liquid block entity cell) within 3 blocks of the focus, with block state,
volume, temperature, species and derived layers, so consecutive frames can be diffed
offline by `sample`/`case`/`angle`/`tickOffset`.

## Comparison table

`tools/visual-compare.ps1` pairs each Elesora entry with the vanilla-water entry of the
same file base and prints a Markdown table plus a CSV:

| column | meaning |
|---|---|
| `ours block`, `holder`, `cell`, `vol`, `moles` | the Elesora variant at the focus |
| `water block`, `water fluid`, `amount` | the vanilla control at the focus |
| `flags` | `missing-elesora`, `missing-water`, `block-differs`, `volume-differs`, `water-fluid` |

```powershell
.\tools\visual-compare.ps1 -Manifest run\elesora\visual-matrix\manifest.json
```

`tools/visual-diff.ps1` groups by `variant/case/angle`, so the paired screenshots are
diffed within their own variant instead of being interleaved.

## Environment variables

| variable | meaning |
|---|---|
| `ELESORA_LIQUID_MATRIX=1` | required; runs the matrix instead of the old scene |
| `ELESORA_SCENE_EXIT=1` | optional; stop the game after cleanup and pending screenshots |
| `ELESORA_QUICKPLAY=<world>` | existing run config hook used to join a world directly |

`/tick` needs permission level 3, so the world must have cheats enabled (the old probe's
`/gamerule` needs level 2). Singleplayer only: the probe needs
`Minecraft.getSingleplayerServer()`.

## How to run

In the main checkout after merging (client run only, from PowerShell):

```powershell
$env:ELESORA_LIQUID_MATRIX='1'
$env:ELESORA_SCENE_EXIT='1'
$env:ELESORA_QUICKPLAY='<world name>'
.\gradlew.bat runClient
```

A fresh run directory must already contain an `options.txt` with
`onboardAccessibility:false`; otherwise the first-launch onboarding screen blocks quick play
and the matrix never starts. Then inspect `run/screenshots/vis_*.png` and
`run/elesora/visual-matrix/manifest.json`.
Log lines start with `liquid matrix:` and include scene contents, command ticks, camera
rotations, requested shots, written sizes, per-case summaries and the cleanup summary.

## Determinism

- One state machine driven by `ClientTickEvent.Post`; no sleeps, no timestamps in the
  manifest.
- `/tick freeze` is confirmed by a `tickRateManager().isFrozen()` check before any scene
  work; `/tick unfreeze` is confirmed the same way in cleanup.
- Every capture is preceded by a server snapshot; sequence ticks are exactly one
  `/tick step 1` each, with a 4 client-tick wait for the command round-trip.
- Awaits are bounded (200 ticks) and drive `/tick step 1` on retries; the overall deadline
  is 12000 client ticks (the paired run is 377 captures).
- Scene order, species selection, assertions and manifest entries are ordered lists; the
  case list, manifest serialization, species selection and check engine are unit tested
  (`LiquidVisualMatrixPlanTest`, `LiquidVisualMatrixSpeciesTest`,
  `LiquidVisualMatrixChecksTest`).

## Cleanup guarantees

Cleanup runs as the final stages of the same state machine, and on failure through the
catch path. It restores:

- `options.hideGui`, `player.noPhysics`, selected hotbar slot and its item, player
  position and rotation, night vision (re-given with its old duration/amplifier or
  cleared);
- server time (`setDayTime`), weather (`clear/rain/thunder` timers and booleans),
  gamerules `doDaylightCycle`, `doWeatherCycle`, `doMobSpawning`, `doFireTick`,
  `randomTickSpeed`, player game mode and flying;
- every block in the snapshot region (x/z +-7, y -3..+6 around the origin), including
  original block entity NBT, and every content cell in that region (cleared, then the
  original cells put back and synced).

The final lines are the per-case `SUMMARY` table and
`liquid matrix: CLEANUP restored ...` with the restored values, block and cell counts,
capture count, pending screenshots and manifest path.

Caveat: if the process is killed mid-run, no cleanup can run; the world may keep the
temporary platform and cells until the next run's cleanup or a manual restore. The matrix
does not save the world explicitly.

## Deadlock and timeouts

Evidence from a merged matrix run in the main checkout:

```
action natural-neighbour-break path=gameMode.destroyBlock(...)=true then startDestroyBlock=true
(no further matrix log for 8 minutes; the client had to be killed; BUILD FAILED exit -1)
```

Root cause: `AWAIT_*` retried a server-side condition once per client tick without a bound.
When the break was rejected on the server (for example by the `canInteractWithBlock` reach
check) the condition never became true, and the loop retried forever without logging and
without driving `/tick step`.

Fix:

- the await check runs synchronously in the client tick against the frozen server level, so
  the retry counter always advances (a stuck server task cannot block it);
- on retries it sends `/tick step 1` before re-checking (`driveTicks`); freeze/unfreeze
  awaits do not step;
- every await is bounded by `AWAIT_TIMEOUT = 200` ticks. On timeout it logs
  `liquid matrix: ABORT <case> <file> waited=<ticks> await=<what>` and continues with the
  next case;
- the matrix keeps an overall deadline (`DEADLINE_TICKS = 6000` client ticks, 5 minutes).
  On expiry the failure path restores the client state, sends `tick unfreeze`, restores the
  server region and stops the matrix, so cleanup still runs on abort.

## Root cause and fix: empty species pool

The first matrix run in the main checkout produced no captures:

```
liquid matrix: skip vis_a_... (sample a unavailable)
...
liquid matrix: no sample can be built from the element table
```

Root cause: the first selector only built single-element species
(`ElementCount(index, 2)`). `CompoundMetrics` leaves the polarity of a one-element
composition at `0`, so every pair had gap `0`, `chain()` returned null and `outsider`
stayed null; `supports()` was false for every sample.

Fix (`LiquidVisualMatrixSpecies`):

- primary pool: every element pair as `2:1`, `1:2` and `2:2`, plus `1:1:1` triples over
  the affinity-sorted element list; counts are canonicalized with
  `GasSubstance.canonical` and the pool is ordered by `canonicalKey`;
- polarity from `Solubility.polarityOf`; immiscible = the two polarity extremes, chain =
  a centre whose lowest/highest species within `mixing.polarity_gap` span more than the
  gap, miscible = an adjacent pair, outsider = an extreme more than the gap away from
  both members;
- pure-element `X2` species are only added when the primary pool cannot fill every
  sample. The probe logs `species pool=... fallback=...` and a WARN
  `species pool fell back to pure-element species` in that case.
- `LiquidVisualMatrixSpeciesTest` generates a fixed-seed table and asserts the
  immiscible/chain/miscible/outsider relations, determinism, the non-fallback pool and
  the single-element fallback.

## Notes and new issues (no BUGS IDs)

- `LiquidFieldRenderer` skips cells whose block shape is empty, so liquid in a truly air
  block is not drawn by the field renderer. The free-volume carrier in the curated scenes is
  `elesora:content_display` (a transparent full block), not air. The `air` extreme sample is
  a deliberate control for that case.
- `carpet`, `air` and `solid` have no liquid capacity (`ContentCapacity` is 0 for a partial
  non-waterlogged shape or a full solid), so their cells are forced through
  `ContentField.put`; `putExtremeCell` logs `forced=true` with the capacity.
- The `inside` angle puts the eye inside the neighbouring block volume, not inside the
  liquid cell: the renderer skips the cell in the camera's own block.
- Screenshot writes are asynchronous; sizes are logged in the write callback and the probe
  waits for pending writes before exiting.
- The reaction-progress check is heuristic: it activates when a species set changes, which
  a physical move (for example a break into a block entity) can also cause. It is skipped
  when no change is detected.
- The visuals were not reviewed here: this worktree only compiled and ran unit tests. No
  client run was performed.

## Commits

- `878973b` test(visual): add deterministic liquid visual matrix plan and case list
- `dfdec96` feat(probe): add hidden-HUD liquid visual matrix captures
- `602e6f1` fix(probe): publish matrix state across client and server threads
- `bd87e7a` fix(visual): select liquid matrix species from a multi-element pool
- `e7a7fcf` test(visual): assert the multi-element species selection
- `99bfef1` feat(visual): capture extreme liquid samples with bounded tick waits
- `fe96f61` feat(visual): add per-tick sequences with server-side assertions
- docs: this file (`1c2f602`, `8deacaa`, then this update)
