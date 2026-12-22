package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.content.ModFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

public final class LiquidCellIndex {
    private static final Map<String, Set<Long>> POSITIONS = new ConcurrentHashMap<>();

    private static final Map<String, Set<Long>> RESUMING = new ConcurrentHashMap<>();
    private static final Map<ServerLevel, LinkedHashSet<BlockPos>> CHANGED_SUPPORT = new WeakHashMap<>();
    private static final int SUPPORT_WAKE_BUDGET = 256;
    private static final int RECOVERY_BUDGET = 128;

    static void supportChanged(ServerLevel level, BlockPos pos) {
        CHANGED_SUPPORT.computeIfAbsent(level, ignored -> new LinkedHashSet<>()).add(pos.immutable());
    }

    static void fallSoon(ServerLevel level, BlockPos pos) {
        BlockPos below = pos.below();
        if (level.isOutsideBuildHeight(below) || !level.hasChunkAt(below)) {
            return;
        }
        if (level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity source
                && !source.recovering() && !source.cell().empty()
                && LiquidGravity.canDrop(level, pos, source)) {
            supportChanged(level, pos);
        }
    }

    private static void wakeSupportChanges(ServerLevel level) {
        var pending = CHANGED_SUPPORT.get(level);
        if (pending == null) {
            return;
        }
        int budget = Math.min(SUPPORT_WAKE_BUDGET, pending.size());
        List<BlockPos> ready = new ArrayList<>(budget);
        while (budget-- > 0 && !pending.isEmpty()) {
            ready.add(pending.removeFirst());
        }
        ready.sort(BlockPos::compareTo);
        for (BlockPos pos : ready) {
            if (level.hasChunkAt(pos)
                    && level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder
                    && !holder.recovering() && !holder.cell().empty()) {
                if (holder.settled(level.getGameTime())) {
                    supportChanged(level, pos);
                    continue;
                }
                if (LiquidGravity.queueSource(level, pos, holder)) {
                    continue;
                }
                var state = level.getFluidState(pos);
                if (state.getType() instanceof SubstanceFlowing) {
                    state.tick(level, pos);
                }
            }
        }
        if (pending.isEmpty()) {
            CHANGED_SUPPORT.remove(level);
        }
    }

    static void loaded(ServerLevel level, BlockPos pos) {
        add(level, pos);
        RESUMING.computeIfAbsent(level.dimension().location().toString(),
                ignored -> ConcurrentHashMap.newKeySet()).add(pos.asLong());
    }

    static void resume(ServerLevel level) {
        resumeLoaded(level);
        wakeSupportChanges(level);
    }

    private static void resumeLoaded(ServerLevel level) {
        var pending = RESUMING.remove(level.dimension().location().toString());
        if (pending == null) {
            return;
        }
        try {
            Set<Long> retry = wakeLoaded(level, pending);
            if (!retry.isEmpty()) {
                RESUMING.computeIfAbsent(level.dimension().location().toString(),
                        ignored -> ConcurrentHashMap.newKeySet()).addAll(retry);
            }
        } catch (RuntimeException failure) {
            RESUMING.computeIfAbsent(level.dimension().location().toString(),
                    ignored -> ConcurrentHashMap.newKeySet()).addAll(pending);
            throw failure;
        }
    }

    private static Set<Long> wakeLoaded(ServerLevel level, Set<Long> pending) {
        if (pending.isEmpty()) {
            return Set.of();
        }
        Set<BlockPos> wake = new TreeSet<>();
        Set<Long> retry = ConcurrentHashMap.newKeySet();
        retry.addAll(pending);
        List<Long> ordered = new ArrayList<>(pending);
        ordered.sort(Long::compare);
        int count = Math.min(RECOVERY_BUDGET, ordered.size());
        int start = (int) Math.floorMod(level.getGameTime() * RECOVERY_BUDGET, ordered.size());
        Set<Long> selected = ConcurrentHashMap.newKeySet();
        for (int i = 0; i < count; i++) {
            long raw = ordered.get((start + i) % ordered.size());
            selected.add(raw);
            retry.remove(raw);
            BlockPos pos = BlockPos.of(raw);
            wake.add(pos);
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos other = pos.relative(direction);
                if ((other.getX() >> 4) != (pos.getX() >> 4) || (other.getZ() >> 4) != (pos.getZ() >> 4)) {
                    wake.add(other);
                }
            }
        }
        for (BlockPos pos : wake) {
            if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder) {
                if (selected.contains(pos.asLong()) && holder.recovering()) {
                    if (!recoverGroup(level, pos, holder)) {
                        retry.add(pos.asLong());
                    }
                    continue;
                }
                if (holder.recovering() || holder.cell().empty()) {
                    continue;
                }
                if (selected.contains(pos.asLong())) {
                    holder.resumeInventory(level);
                    fallSoon(level, pos);
                }
                var fluid = level.getFluidState(pos).getType();
                level.scheduleTick(pos, fluid, fluid.getTickDelay(level));
            }
        }
        return retry;
    }

    private static boolean recoverGroup(ServerLevel level, BlockPos root, SubstanceLiquidBlockEntity first) {
        var journal = LiquidJournal.get(level);
        var holders = new TreeMap<BlockPos, SubstanceLiquidBlockEntity>();
        var available = new TreeMap<BlockPos, LiquidJournal.State>();
        var missingCreations = new TreeMap<BlockPos, LiquidJournal.Entry>();
        var removed = new TreeSet<BlockPos>();
        holders.put(root, first);
        available.put(root, first.recoveryState());
        for (int round = 0; round < 128; round++) {
            var plan = journal.planRecovery(root, available, 128);
            if (plan.status() == LiquidJournal.RecoveryStatus.MISSING) {
                boolean added = false;
                for (BlockPos pos : plan.missing()) {
                    if (!level.hasChunkAt(pos) || available.containsKey(pos)) {
                        return false;
                    }
                    if (level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder) {
                        holders.put(pos, holder);
                        available.put(pos, holder.recoveryState());
                    } else {
                        var creation = journal.pendingCreation(pos);
                        if (creation == null) {
                            return false;
                        }
                        long applied = LiquidCreationReceipts.applied(level, pos);
                        if (applied == creation.after().revision()) {
                            removed.add(pos);
                            available.put(pos, creation.after());
                        } else if (applied < creation.after().revision() && vacant(level, pos)) {
                            missingCreations.put(pos, creation);
                            available.put(pos, creation.before());
                        } else {
                            return false;
                        }
                    }
                    added = true;
                }
                if (!added) {
                    return false;
                }
                continue;
            }
            if (plan.status() != LiquidJournal.RecoveryStatus.READY) {
                return false;
            }
            for (BlockPos pos : removed) {
                if (!available.get(pos).equals(plan.updates().get(pos))) {
                    return false;
                }
            }
            if (!restoreCreations(level, missingCreations, holders, available, plan)) {
                return false;
            }
            for (BlockPos pos : holders.keySet()) {
                if (holders.get(pos).recovering() && !missingCreations.containsKey(pos)) {
                    journal.acknowledgeLoaded(pos, available.get(pos));
                }
            }
            holders.forEach((pos, holder) -> holder.stageRecovery(plan.updates().get(pos)));
            for (var entry : missingCreations.entrySet()) {
                LiquidCreationReceipts.record(level, entry.getKey(), entry.getValue().after().revision());
            }
            holders.forEach((pos, holder) -> holder.publishRecovery(available.get(pos)));
            for (var entry : holders.entrySet()) {
                var holder = entry.getValue();
                if (!holder.cell().empty()) {
                    holder.resumeInventory(level);
                    fallSoon(level, entry.getKey());
                    var fluid = level.getFluidState(entry.getKey()).getType();
                    level.scheduleTick(entry.getKey(), fluid, fluid.getTickDelay(level));
                }
            }
            return true;
        }
        return false;
    }

    private static boolean vacant(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos) || !level.getBlockState(pos).isAir()) {
            return false;
        }
        ContentField field = ContentField.get(level);
        return !field.nativeOwned(pos) && field.cell(pos).empty();
    }

    private static boolean restoreCreations(ServerLevel level, Map<BlockPos, LiquidJournal.Entry> creations,
                                            Map<BlockPos, SubstanceLiquidBlockEntity> holders,
                                            Map<BlockPos, LiquidJournal.State> available,
                                            LiquidJournal.RecoveryPlan plan) {
        if (creations.isEmpty()) {
            return true;
        }
        var created = new TreeMap<BlockPos, SubstanceLiquidBlockEntity>();
        boolean ready = false;
        try {
            for (var entry : creations.entrySet()) {
                BlockPos pos = entry.getKey();
                var result = plan.updates().get(pos);
                if (result == null || result.revision() < entry.getValue().after().revision()
                        || result.cell().empty() || !vacant(level, pos)) {
                    return false;
                }
                var projection = ModFluids.SUBSTANCE.get().defaultFluidState().createLegacyBlock()
                        .setValue(LiquidBlock.LEVEL, LiquidVolume.toLevel(result.cell().volume()));
                if (!level.setBlock(pos, projection, 3)
                        || !(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder)
                        || !holder.cell().empty() || holder.recovering()) {
                    return false;
                }
                created.put(pos, holder);
                holders.put(pos, holder);
            }
            for (var entry : holders.entrySet()) {
                BlockPos pos = entry.getKey();
                var holder = entry.getValue();
                if (!level.hasChunkAt(pos) || level.getBlockEntity(pos) != holder
                        || (created.containsKey(pos) ? !holder.cell().empty() || holder.recovering()
                        || ContentField.get(level).nativeOwned(pos) || !ContentField.get(level).cell(pos).empty()
                        : !holder.recoveryState().equals(available.get(pos)))) {
                    return false;
                }
            }
            ready = true;
            return true;
        } finally {
            if (!ready) {
                created.forEach((pos, holder) -> {
                    if (level.hasChunkAt(pos) && level.getBlockEntity(pos) == holder && holder.cell().empty()) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                    }
                });
            }
        }
    }

    private LiquidCellIndex() {
    }

    public static void add(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) {
            return;
        }
        POSITIONS.computeIfAbsent(level.dimension().location().toString(),
                ignored -> ConcurrentHashMap.newKeySet()).add(pos.asLong());
    }

    public static void remove(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) {
            return;
        }
        Set<Long> positions = POSITIONS.get(level.dimension().location().toString());
        if (positions != null) {
            positions.remove(pos.asLong());
        }
    }

    public static List<ContentCell> loadedCells(ServerLevel level) {
        List<ContentCell> cells = new ArrayList<>();
        forEachLoaded(level, (pos, cell) -> cells.add(cell));
        return cells;
    }

    static void forEachLoaded(ServerLevel level, BiConsumer<BlockPos, ContentCell> consumer) {
        if (level == null) {
            return;
        }
        Set<Long> positions = POSITIONS.get(level.dimension().location().toString());
        if (positions == null || positions.isEmpty()) {
            return;
        }
        for (Long raw : new TreeSet<>(positions)) {
            BlockPos pos = BlockPos.of(raw);
            LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4,
                    pos.getZ() >> 4);
            if (chunk == null) {
                continue;
            }
            if (chunk.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder
                    && !holder.cell().empty()) {
                consumer.accept(pos, holder.cell());
            }
        }
    }

    public static void clear() {
        POSITIONS.clear();
        RESUMING.clear();
        CHANGED_SUPPORT.clear();
    }
}
