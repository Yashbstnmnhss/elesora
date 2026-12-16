# Container playable sample deposit/withdraw MVP

Worktree: `subsystem-mvp`. Scope: make `elesora:container` a minimal playable test
carrier so a cell can be moved between a held sample and the block by right-click,
with the liquid visible and the state surviving a break/replace. No other system
changed. No shared register was edited.

## One authoritative owner

`ContainerStateSavedData` (keyed by `ContainerSpace.of(pos)`) is the **only**
persistence authority for a container's cell. `ContentField` is a **runtime/index
view for rendering** only: `LiquidFieldRenderer` draws from it via
`LiquidFieldManager.sync`. The mirror is one-way on writes:

- deposit/withdraw/restore: write the cell to `ContainerStateSavedData` first, then
  mirror the same value into `ContentField`;
- break: keep the cell in `ContainerStateSavedData`, clear the `ContentField` cell;
- reconnect: `ContainerStateBlockEntity.onLoad` re-reads the cell from
  `ContainerStateSavedData` (via the existing `ContainerSpace.scan` / CT7 rescan and
  WARN semantics) and mirrors it back into `ContentField`.

There is never a second writable truth. The block entity's in-memory `cell` and
`ContainerStateHolder` are read-through views of the SavedData value; neither is a
storage authority. A failed rescan discards the state with a WARN (`ContainerSpace.warn`)
and clears the field cell, so no cell silently disappears without a record.

## Conservation rule

Every transfer is a whole-cell move through the existing container-state API
(`ContainerStateBlockEntity.setCell` -> `ContainerStateSavedData.put`). For a cell
`c`:

- deposit: `Σn_item + Σn_container` and `ΣV_item + ΣV_container` are unchanged; the
  stack loses `ElesoraComponents.CONTENT_CELL` and `COMPOSITION`, and the container
  gains exactly `c`;
- withdraw: the reverse, identical sums, cell written back to the stack components;
- partial transfers are forbidden in this MVP: a deposit is refused if the container
  is not empty, if capacity is unavailable, or if `c.volume() > capacity`; a withdraw
  is refused if the carrier is not empty/compatible or the container has no cell.

A refusal performs **no mutation** and sends a clear message to the player. No branch
drops volume to the environment, duplicates a cell, or rebuilds a cell from a
composition string. `ContentCell` is moved by value, never re-derived.

## Why this is a test/display fixture

The container is a display carrier, not a player-facing machine. It has no GUI, no
recipe, no discovery hook, and no workstation logic. Its only purpose is to exercise
the real `ContentCell`/`ContentField`/`ContainerStateSavedData` pipeline end-to-end
in-game and in GameTests: a right-click with a liquid-bearing sample deposits, a
right-click with an empty compatible carrier withdraws, and the liquid is drawn by
the existing `LiquidFieldRenderer`. Compatibility is recognised generically via the
`elesora:container_carrier` item tag and the `ContentCarrier` marker interface, never
via a concrete item/block/element name in code.

## Acceptance evidence

GameTests in `ContainerCarrierGameTests` cover:

- deposit moves the whole cell into SavedData and mirrors it into `ContentField`;
- withdraw moves the whole cell back to the carrier and clears authority + field;
- conservation: `Σn`/`ΣV` over item + container are constant across a deposit and a
  withdraw, and refusals do not mutate;
- break/replace keeps the cell in SavedData, clears the field cell, and reconnect
  mirrors it back so the field cell is visible again;
- client view is read-only: a client-side cell write or transfer helper call cannot
  change the authoritative stored amount.

Verified with narrow tests, full `gradlew test`, and `gradlew runGameTestServer`.

## Out of scope

- vanilla workstation interaction (other worktree owns `/elesora container` commands
  and `WorkstationContainer`);
- discovery / naming / Elebook integration;
- GUI or screen for the container;
- phase change, reaction, or multi-component separation;
- multi-cell rooms / enclosure geometry;
- changing the container's registered item, block model, or capacity binding.
