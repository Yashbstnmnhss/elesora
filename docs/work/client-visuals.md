# Client visuals work report

Scope: V1, V3, V4, V5, V6, V7 (docs/BUGS.md §六), presentation/client rendering and
probe/tooltip classes. Worktree: `client-visuals`.

## Changes

### V7 - probe camera tick race

- `LiquidSceneProbe` is now driven by named tick constants instead of literals:
  top-down camera `90..159`, angled camera `160..179`; capture A at `145` (15 ticks
  before the switch), capture B at `176` (16 ticks after the switch). No capture shares
  a tick with a camera switch.
- Each capture logs the player position and `xRot/yRot`, so a screenshot is tied to a
  camera phase in `latest.log`.
- The probe no longer teleports 2048 blocks into chunks that need generation: that
  stalled the server for 9-13 s and queued the scene commands behind the captures.
  It now builds the scene at the player's current position.
- The top-down camera moved from `target + 1.0` to `target + 2.0`; at +1.0 the eye sits
  on the block's top plane and the shot is an extreme close-up.

### V6 - cold-start 0 KB screenshots

- Verified in 1.21.1 `Screenshot` source (via the `mc-ai-coding` MCP): `grab` reads the
  framebuffer on the render thread, but the PNG is written asynchronously on the IO pool;
  the probe ignored the completion callback.
- Captures now go through `capture(...)`: render-target/window size guard, a pending
  counter, a completion log (`liquid_scene_a.png written: ...`), and the probe only
  stops when `pending == 0` (deadline: exit tick + 60).
- The 0 KB frame itself was not reproduced in this worktree (first capture was 150611 B).

### V1 - layer separation

- New `LiquidSurfaceColors` derives interface rims from the layer tints: for a stack the
  visible surface gets one ring per layer below (outer ring = layer just below), and the
  tint is forced to contrast when the two layers are close in luminance. A single
  partial surface gets a brighter meniscus ring instead.
- `LiquidFieldRenderer.surface(...)` draws the top face plus up to 4 concentric rings;
  ring quads are lifted 0.0005 above the surface.

### V3 - low-volume liquid

- Surface offset scales with the layer thickness (`min(0.006, height * 0.25)`) and the
  top is clamped below the container ceiling, so a full block no longer pokes 6 mm above
  the block and a thin layer is not lifted by a full offset.
- Side quads now start at the layer bottom (the old `bottom - SURFACE_OFFSET` overlapped
  the layer below by 0.012 and double-blended the seam).
- Side quads are shaded (`SIDE_SHADE = 0.8`) while the top keeps the full tint, so a
  low layer reads as a volume with a lit surface instead of a flat slab.
- The meniscus ring is only drawn on partial surfaces; a full surface does not get a
  per-block rim (which would look like a grid over a pool).

### V4 - atomic fraction legible

- New `SegmentLabels` (server-safe, no client imports) chooses the in-bar text:
  `symbol percent%` if it fits, else `percent%`, else `symbol`, else nothing; it also
  decides the below-bar label that restores whatever the bar could not show.
- `ClientSegmentBar` now draws the percentage in every segment with room and uses the
  legend row when the in-bar text was truncated.

### V5 - unknown element

- `SubstanceText.formula` renders partially known compositions share by share: known
  symbols keep their element colour and hover, an unknown element becomes one dark-grey
  `?` (no embedded count, no `I?2` literal). Fully unknown compositions still fall back
  to the server formula; the existing GameTest for that path is unchanged.
- Added GameTest `TextComponentGameTests.partiallyKnownCompositionShowsUnknownAsOneGreyQuestionMark`.

## Evidence

Unit tests, final code (`fd8c0b0`):

```
.\gradlew.bat test --tests "*LiquidLayer*" --tests "*CompositionBar*"
BUILD SUCCESSFUL (exit 0)

.\gradlew.bat test
exit=0 suites=121 tests=452 failures=0 errors=0

.\gradlew.bat runGameTestServer
136 GAME TESTS COMPLETE IN 13.74 s
All 136 required tests passed :)
BUILD SUCCESSFUL in 32s
```

Client auto-demo (2026-12-15 20:25, HEAD `fd8c0b0`):

```
$env:ELESORA_LIQUID_SCENE='1'; $env:ELESORA_LIQUID_DEMO='1'; $env:ELESORA_SCENE_EXIT='1'; $env:ELESORA_QUICKPLAY='新的世界'; .\gradlew.bat runClient
```

Log lines:

```
liquid scene: top down cells=[ 4125,261,4102v0.2m0.5 4124,262,4102v0.25m2.0 4126,262,4102v0.25m2.0
  [4125,261,4102v0.2 l1 925f99@0.2]
  [4124,262,4102v0.25 l2 9a6699@0.1750581 944c92@0.0749419]
  [4126,262,4102v0.25 l2 9a6699@0.1750581 944c92@0.0749419]]
liquid scene: screenshot liquid_scene_a.png requested pos=BlockPos{x=4125, y=264, z=4102} rot=90.0/0.0
liquid scene: liquid_scene_a.png written: 已将截图保存为liquid_scene_a.png
liquid scene: screenshot liquid_scene_b.png requested pos=BlockPos{x=4127, y=263, z=4104} rot=45.0/135.0
liquid scene: liquid_scene_b.png written: 已将截图保存为liquid_scene_b.png
...
liquid scene: exit requested pending=0
```

Screenshots (`run/screenshots`, 2026-12-15 20:25-20:26):

| file | bytes |
|---|---|
| `liquid_scene_a.png` | 150611 |
| `liquid_scene_b.png` | 327725 |
| `liquid_inside.png` | 311974 |
| `liquid_break.png` | 270324 |
| `liquid_natural_break.png` | 251375 |

Text scene (`ELESORA_TEXT_SCENE=1 ELESORA_SCENE_EXIT=1`): `text scene: tooltip
elements=6`, `text scene: screenshot requested`, `text_scene.png` 238912 B.

The interface-rim geometry was proven to render by temporarily forcing the ring colour
to opaque magenta: 207 magenta pixels appeared in `liquid_scene_a.png` inside
`(492,178)-(622,254)`; the override was reverted before the commits. The real rim colour
is the lower layer's tint (contrast-adjusted), so it blends into a purple-on-purple
scene; the colour rule is unit tested (`LiquidSurfaceColorsTest`).

## Commits

- `cf5a8ef` - fix(tooltip): show atomic fraction per segment and render unknown elements as one grey question mark (V4/V5)
- `b9ba367` - fix(render): draw stacked liquid layers with an interface rim and shaded sides (V1/V3)
- `db6d918` - fix(probe): separate camera phases from capture ticks, wait for screenshot writes and keep the scene in loaded chunks (V6/V7)
- `fd8c0b0` - fix(render): keep the meniscus rim for partial surfaces only

## Unverified

- No human visual review of the screenshots. Rim geometry is proven to render and rim
  colours are unit tested, but aesthetic legibility is not machine-checked.
- V6: a genuinely black first frame cannot be detected by the probe; the guard only
  covers async write completion and logs it. The 0 KB case was not reproduced here.
- V4: text legibility in `text_scene.png` is not OCR-checked; the label selection is
  unit tested (`SegmentLabelsTest`).

## New issues (no BUGS ID)

- `fillLiquidLayersAt` (`Elesora.java:1368`, used by `/elesora debugscene ... confirm`
  and `/elesora liquidlayers`) searches for two immiscible **pure elements**. After the
  X1 polarity change, pure single-element species have polarity 0, so it always reports
  `no immiscible element pair` and leaves the centre cell empty. The liquid probe works
  around it with `ELESORA_LIQUID_DEMO`, which writes two controlled cells through the
  normal `ContentField` + `LiquidFieldManager.sync` path; the command itself is still
  broken.
- Documentation drift: `docs/systems/08-text-ponder.md:44` still says the formula falls
  back to the server string when an element is missing; partial compositions now render
  the known shares plus a grey `?`.

## Guidance for this scope (recorded 2026-12-15, no code changes made)

1. Visual probes should drive frames with tick stepping (`/tick` freeze/step) instead of
   wall-clock timing, so screenshots are deterministic and fine-grained.
2. Temporary blocks, entities, gamerules and saved state created for probes must always
   be cleaned up.
3. Generalised-waterlogged block rendering is delicate: its semantics must not be
   changed just to make a screenshot look better.

Applied to the work above: the renderer changes only affect face shading, surface
clamping and overlay rims; void/capacity/wetting semantics are untouched. The probe
clears its demo blocks and cells (`clearDemo`), and the screenshot guard waits for
pending writes. Not yet done: the probe still leaves `doDaylightCycle=false`,
`time set day`, `weather clear` and the night-vision effect in the world - it does not
restore them.
