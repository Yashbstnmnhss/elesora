package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

public final class LiquidPlacement implements AutoCloseable {
    private static final ThreadLocal<LiquidPlacement> ACTIVE = new ThreadLocal<>();
    private final LiquidPlacement parent;
    private final ServerLevel level;
    private final List<Removal> removals = new ArrayList<>();
    private final Map<BlockPos, Block> absorbents = new TreeMap<>();
    private final TreeSet<BlockPos> occupied = new TreeSet<>();
    private boolean accepted;
    private boolean checked;

    public static boolean fits(ServerLevel level, List<BlockPos> positions) {
        var scope = ACTIVE.get();
        ContentField field = ContentField.get(level);
        if (scope == null || scope.level != level) {
            for (BlockPos pos : positions) {
                if (field.cell(pos).volume() > ContentCapacity.of(level, pos) + 1.0e-9) {
                    return false;
                }
            }
            return true;
        }
        for (BlockPos pos : positions) {
            scope.occupied.add(pos.immutable());
        }
        scope.checked = true;
        return scope.planField(false);
    }

    private boolean planField(boolean commit) {
        if (occupied.isEmpty()) {
            return true;
        }
        var field = ContentField.get(level);
        var table = ElementTableHolder.get();
        var updates = new TreeMap<BlockPos, ContentCell>();
        var overflow = new TreeMap<BlockPos, List<ContentCell>>();
        var detached = new TreeMap<BlockPos, List<ContentCell>>();
        var pending = new TreeMap<BlockPos, List<ContentCell>>();
        var applied = new ArrayList<Removal>();
        for (Removal removal : removals) {
            BlockPos pos = removal.pos();
            if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder
                    && holder.recoveryState().equals(removal.state())) {
                continue;
            }
            if (removal.recovering() && !commit) {
                return false;
            }
            applied.add(removal);
            if (!removal.pickedUp() && !removal.state().cell().empty()) {
                detached.computeIfAbsent(pos, ignored -> new ArrayList<>()).add(removal.state().cell());
            }
        }
        for (BlockPos pos : occupied) {
            ContentCell original = field.cell(pos);
            var parts = detached.getOrDefault(pos, List.of());
            if (original.empty() && parts.isEmpty()) {
                continue;
            }
            if (!level.hasChunkAt(pos)) {
                if (!commit) {
                    return false;
                }
                if (!parts.isEmpty()) {
                    pending.put(pos, parts);
                }
                continue;
            }
            var state = level.getBlockState(pos);
            double capacity = ContentCapacity.of(state, level, pos);
            if (original.empty() && (LiquidFieldManager.waterlogged(state) || Reservoir.entryAt(level, pos) != null)) {
                capacity = 0.0;
            }
            ContentCell retained = original;
            if (original.volume() > capacity) {
                var split = SubstanceLiquidBlockEntity.split(original, original.volume() - capacity);
                if (split.portion().empty() || split.remaining().volume() > capacity + 1.0e-9
                        || !LiquidPhaseChange.debited(original, split.remaining(), split.portion().moles())) {
                    if (!commit) {
                        return false;
                    }
                    retained = ContentCell.EMPTY;
                    overflow.computeIfAbsent(pos, ignored -> new ArrayList<>()).add(original);
                } else {
                    retained = split.remaining();
                    overflow.computeIfAbsent(pos, ignored -> new ArrayList<>()).add(split.portion());
                }
            }
            for (ContentCell part : parts) {
                var transfer = table == null ? null : LiquidTransfer.plan(table, part, retained, part.volume(), capacity);
                if (transfer != null) {
                    retained = transfer.target();
                    part = transfer.source();
                }
                if (!part.empty()) {
                    overflow.computeIfAbsent(pos, ignored -> new ArrayList<>()).add(part);
                }
            }
            if (retained != original) {
                updates.put(pos, retained);
            }
        }
        var graph = new LiquidDisplacement();
        overflow.forEach((pos, parts) -> parts.forEach(cell -> graph.supply(pos, cell.volume())));
        for (BlockPos pos : overflow.keySet()) {
            for (Direction face : LiquidFieldManager.SPILL_ORDER) {
                BlockPos target = pos.relative(face);
                if (occupied.contains(target) || level.isOutsideBuildHeight(target) || !level.hasChunkAt(target)) {
                    continue;
                }
                var state = level.getBlockState(target);
                if (!ContentCapacity.free(state) || state.getBlock() instanceof SubstanceLiquidBlock
                        || !state.getFluidState().isEmpty() && !field.nativeOwned(target)) {
                    continue;
                }
                graph.outlet(pos, target, ContentCapacity.of(state, level, target) - field.cell(target).volume());
            }
        }
        if (!graph.transfer(level, field, overflow, updates, pending, commit)) {
            return false;
        }
        if (commit) {
            field.putAll(updates);
            pending.forEach((pos, parts) -> parts.forEach(part -> field.holdDisplaced(pos, part)));
            for (var removal : applied) {
                if (!removal.recovering()) {
                    LiquidRemovalReceipts.record(level, removal.pos(), removal.state());
                }
            }
            for (BlockPos pos : updates.keySet()) {
                field.markTransport(level, pos);
                LiquidFieldManager.clearWaterlogged(level, pos);
            }
            LiquidFieldManager.sync(level, updates.keySet());
        }
        return true;
    }

    private record Removal(BlockPos pos, LiquidJournal.State state, boolean recovering, boolean pickedUp) {}

    public LiquidPlacement(ServerLevel level) {
        this.level = level;
        parent = ACTIVE.get();
        ACTIVE.set(this);
    }

    public void accept() {
        accepted = true;
    }

    static boolean defer(ServerLevel level, BlockPos pos, SubstanceLiquidBlockEntity holder) {
        var scope = ACTIVE.get();
        if (scope == null || scope.level != level || !level.captureBlockSnapshots || level.restoringBlockSnapshots) {
            return false;
        }
        scope.occupied.add(pos.immutable());
        scope.removals.add(new Removal(pos.immutable(), holder.recoveryState(), holder.recovering(), holder.pickingUp()));
        return true;
    }

    public static void absorb(ServerLevel level, BlockPos pos, Block block, AbsorbentSpec spec) {
        var scope = ACTIVE.get();
        if (scope == null || scope.level != level) {
            SpongeContent.absorb(level, pos, spec);
        } else {
            scope.absorbents.put(pos.immutable(), block);
        }
    }

    @Override
    public void close() {
        if (parent == null) {
            ACTIVE.remove();
        } else {
            ACTIVE.set(parent);
        }
        if (!accepted && !checked && !removals.isEmpty()) {
            removals.removeIf(removal -> level.hasChunkAt(removal.pos())
                    && level.getBlockEntity(removal.pos()) instanceof SubstanceLiquidBlockEntity);
            occupied.clear();
            removals.forEach(removal -> occupied.add(removal.pos()));
            planField(true);
        }
        if (accepted) {
            planField(true);
            absorbents.forEach((pos, block) -> {
                if (level.hasChunkAt(pos) && level.getBlockState(pos).is(block)) {
                    var spec = AbsorbentSpec.Holder.match(block);
                    if (spec != null) {
                        SpongeContent.absorb(level, pos, spec);
                    }
                }
            });
        }
    }
}
