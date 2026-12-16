# workstation-mvp design note

## Scope

One unified concept for adapting vanilla workstations (furnace, brewing stand, anvil,
barrel, cauldron, campfire, ...) to hold an Elesora `ContentCell` at a world position.
"Single block" means ONE adapter for all resolved workstations, not a special test block.
The carrier `elesora:container` block and its GameTests stay as a fixture; they are not
the architecture core and are not reworked here.

## Why it is the unified workstation concept

- Identity is already position-based and block-agnostic: `ContainerSpace.of(pos)` -> `cell:<pos>`.
- `ContainerSpace.isContainer` already accepts any block whose registry id resolves via
  `ContainerResolver` (not just `ContainerBlock`).
- `ContainerResolver.systemFor(kind, ambient)` already turns a resolved `ContainerKind`
  into one `ThermoSystem`.
- `ContainerStateSavedData` is already keyed by that space id and survives block
  replacement / chunk unload / world reload by NBT round-trip.

`WorkstationContainer` only wires these together: `get`/`set`/`clear` of a `ContentCell`
plus `system` from the resolved `ContainerKind`. No per-block branches, no new registry,
no new datapack type.

## Data ownership

- Block -> `ContainerKind` mapping: `data/elesora/binding/container/<id>.json`
  (furnace, barrel, brewing_stand, anvil, cauldrons, campfires, ...). Loading stays in
  `rules/RulesReloadListener`; runtime reads the `ContainerRulesHolder` snapshot.
- Cell storage: `ContainerStateSavedData` (`elesora_container_state`), key `cell:<pos>`.
- Cell on a carried sample: the generic `elesora:content_cell` / `elesora:composition`
  item components (`ElesoraComponents`). No hardcoded item id in production code.
- Command layer is thin and server-authoritative; presentation stays read-only and
  never writes back.

CT7: a state is kept until a re-scan fails, then discarded with a WARN. The adapter's
`set` runs `ContainerSpace.scan` and refuses to write (with WARN) if the target no
longer resolves; `ContainerStateSavedData.rescan(level)` remains the full-sweep path.
`get` is read-only and never scans, publishes, writes or discards.

## Acceptance tests

- A vanilla workstation selected by data mapping (furnace / barrel) accepts a cell via
  `WorkstationContainer.set`; `get` returns it; the read-only `ContainerStateHolder`
  publishes it.
- State reconnects after the block is replaced at the same position and after a
  `save`/`load` NBT round-trip (chunk unload / world reload analogue).
- CT7: a failed re-scan discards the cell and emits a WARN containing the space id; a
  `set` on a non-resolving block is refused with a WARN.
- `ThermoSystem` boundary / thermal / pressure come from the resolved `ContainerKind`
  (furnace = SEMI/CONDUCTIVE, barrel = SEALED/INSULATING), not from code constants.
- `/elesora container get` is read-only: it prints space id, kind, cell volume/moles/
  temperature and the derived system boundary; stored state is unchanged afterwards.
- In-game path: `/elesora container get|set|clear` targets the looked-at block (or an
  explicit pos); `set` reads the held sample's content component.

## Explicitly out of scope

- Multi-cell rooms / enclosure bbox identity (CT1/CT2); this is single-cell only.
- Discovery / naming and any new item or block.
- Phase change, gas volume share, reactions driven by the stored cell.
- A new GUI or client-side write path; no network payload additions.
- Changing the existing `elesora:container` carrier block or its tests.
