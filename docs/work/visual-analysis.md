# Visual matrix offline analysis

`tools/visual-diff.ps1` turns the liquid visual-matrix evidence (PNGs plus
`run/elesora/visual-matrix/manifest.json`) into numbers, so a human or agent does not
have to inspect every screenshot.

## Usage

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\visual-diff.ps1 `
    -Dir run\screenshots `
    -Manifest run\elesora\visual-matrix\manifest.json
```

| Parameter | Default | Meaning |
|---|---|---|
| `-Dir` | required | Screenshots directory holding the PNGs |
| `-Manifest` | none | Optional manifest; without it consecutive PNGs sorted by name are diffed |
| `-Step` | 8 | Pixel sampling step (must be >= 1) |
| `-SpikePct` | 25 | Changed-pixel percentage above which a pair is a SPIKE |
| `-FrozenTicks` | 3 | More than this many consecutive zero-change pairs in a case marks FROZEN |

With `-Manifest`, entries are grouped by `case/angle`, sorted by `tick`, and only
consecutive pairs whose PNG exists in `-Dir` are compared. Missing fields are tolerated
(`clientTick` is used when `tick` is absent, unknown case/angle fall back to
`unknown`). Pair diffs are sampled every `-Step` pixels and written as a table and as
`run/elesora/visual-matrix/diff.csv` relative to the current directory.

Flags:

- `FROZEN`: a run of more than `-FrozenTicks` consecutive pairs with 0 changed pixels
  (expected motion is absent).
- `SPIKE`: changed pixels above `-SpikePct` between two ticks (sudden jump).
- `SIZE`: compared PNGs have different dimensions (treated as 100% changed).
- `ERROR`: a PNG could not be read.

The manifest audit reports `layers-without-species`, `layer-volume-mismatch`
(layer volume sum differs from cell volume by more than 0.001), `species-without-volume`
(species present but cell volume missing or <= 0), `negative-cell-volume`,
`negative-layer-volume` and `negative-moles`.

Exit code is 1 when any flag or audit issue is found, otherwise 0.

## Verified output

Read-only run against the main checkout data:

```text
-Dir D:\AGSLGame\workspace\mc\elesora\run\screenshots
-Manifest D:\AGSLGame\workspace\mc\elesora\run\elesora\visual-matrix\manifest.json
```

```text
== Pair diffs ==

Group           From                      To                        TickFrom TickTo ChangedPct MeanDelta Flags
-----           ----                      --                        -------- ------ ---------- --------- -----
settled/oblique vis_a_settled_oblique.png vis_b_settled_oblique.png    20638  20661       2.18      0.37

== Manifest audit ==
no audit issues
CSV: ...\run\elesora\visual-matrix\diff.csv
Summary: pairs=1 spikes=0 frozen=0 audit=0 errors=0
```

Exit code 0. The CSV row:

```csv
"Group","From","To","TickFrom","TickTo","Sampled","ChangedPixels","ChangedPct","MeanDelta","Flags"
"settled/oblique","vis_a_settled_oblique.png","vis_b_settled_oblique.png","20638","20661","6420","140","2.18","0.37",""
```

Only one case/angle group has two existing captures in the current data, so no FROZEN
or SPIKE flag can appear there yet. Synthetic checks (identical frames, a red-to-blue
frame pair, malformed cells) produced `FROZEN` on the fourth zero pair, `SPIKE` at 100%
changed, every audit issue, and exit code 1.

## Commits

- `c708178` tools(visual): add liquid visual-matrix diff analyzer
- Base commit: `d88e77f`

`tools/` is listed in `.gitignore` (it was cleaned out in `7bdb59a`), so the script was
committed explicitly with `git add -f`. `run/` is ignored as well; `diff.csv` is a
generated artifact and is not committed.
