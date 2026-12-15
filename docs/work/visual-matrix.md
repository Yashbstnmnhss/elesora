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
the finished entries).

## Case list (13 captures)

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

Samples are curated, not a cross product. All five angles, all five samples and all four
cases appear at least once. Species are picked at runtime from the world's element table
by `Solubility.polarityOf` against `FluidRules.mixing().polarityGap()`; the chosen formulas
are logged. If the table cannot supply a sample, its captures are skipped with a WARN.

## Actions under test

- break: `MultiPlayerGameMode.destroyBlock(pos)` followed by
  `MultiPlayerGameMode.startDestroyBlock(pos, face)`. `destroyBlock` alone destroys only on
  the client and sends no packet, so the probe also goes through `startDestroyBlock`, which
  is the real player action path and calls `destroyBlock` again in creative. The log line
  `action break path=...` states this.
- placement (sample d stairs): `MultiPlayerGameMode.useItemOn(player, MAIN_HAND,
  BlockHitResult)` with `minecraft:oak_stairs` in the selected slot. The log line
  `action place path=...` states this.
- setup/scaffolding (platform, cells, waterlogged block) is done server-side through
  `ServerLevel.setBlock`, `ContentField.put` and `LiquidFieldManager.sync`; every scene log
  line says `setup=server-direct`.

## Manifest

```json
{
  "matrix": "elesora-liquid-visual",
  "world": "<level name>",
  "worldSeed": 0,
  "elementSeed": 0,
  "entries": [
    {
      "file": "vis_a_settled_top.png",
      "sample": "a",
      "case": "settled",
      "angle": "top",
      "player": {"x": 0, "y": 0, "z": 0, "xRot": 90, "yRot": 0},
      "tick": 0,
      "clientTick": 0,
      "cells": [
        {"pos": [0, 0, 0], "block": "elesora:content_display",
         "volume": 1, "temperature": 300,
         "species": [{"formula": "X2", "moles": 1}],
         "layers": [{"tint": "9a6699", "volume": 0.5}]}
      ]
    }
  ]
}
```

`tick` is the server game time read on the server thread just before the capture;
`clientTick` is the probe's client tick counter. `cells` lists every non-empty cell (and
substance liquid block entity cell) within 3 blocks of the focus, with block state,
volume, temperature, species and derived layers.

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

Then inspect `run/screenshots/vis_*.png` and `run/elesora/visual-matrix/manifest.json`.
Log lines start with `liquid matrix:` and include scene contents, command ticks, camera
rotations, requested shots, written sizes and the final cleanup summary.

## Determinism

- One state machine driven by `ClientTickEvent.Post`; no sleeps, no timestamps in the
  manifest.
- `/tick freeze` is confirmed by a server-side `tickRateManager().isFrozen()` check before
  any scene work; `/tick unfreeze` is confirmed the same way in cleanup.
- Every capture runs `/tick step 1` (flow repeats it 20 times) and then waits 4 client
  ticks; the camera is re-applied every tick and settles for 3 ticks before a shot.
- Scene order, species selection and manifest entries are ordered lists; the case list and
  manifest serialization are unit tested (`LiquidVisualMatrixPlanTest`).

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

The final line is `liquid matrix: CLEANUP restored ...` with the restored values, block
and cell counts, capture count, pending screenshots and manifest path.

Caveat: if the process is killed mid-run, no cleanup can run; the world may keep the
temporary platform and cells until the next run's cleanup or a manual restore. The matrix
does not save the world explicitly.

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
  block is not drawn by the field renderer. The free-volume carrier in this matrix is
  therefore `elesora:content_display` (a transparent full block), not air.
- `MultiPlayerGameMode.destroyBlock(pos)` does not send a packet by itself; the probe pairs
  it with `startDestroyBlock(pos, face)` so the server really breaks the block.
- The `inside` angle puts the eye inside the neighbouring block volume, not inside the
  liquid cell: the renderer skips the cell in the camera's own block.
- Screenshot writes are asynchronous; sizes are logged in the write callback and the probe
  waits for pending writes before exiting.
- The visuals were not reviewed here: this worktree only compiled and ran unit tests. No
  client run was performed.

## Commits

- `878973b` test(visual): add deterministic liquid visual matrix plan and case list
- `dfdec96` feat(probe): add hidden-HUD liquid visual matrix captures
- `602e6f1` fix(probe): publish matrix state across client and server threads
- `bd87e7a` fix(visual): select liquid matrix species from a multi-element pool
- `e7a7fcf` test(visual): assert the multi-element species selection
- docs: this file (`1c2f602`, `8deacaa`, then this update)
