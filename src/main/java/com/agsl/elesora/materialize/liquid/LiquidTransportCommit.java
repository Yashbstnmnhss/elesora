package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.content.ModFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.TreeMap;

final class LiquidTransportCommit {
    private record Column(int x, int z) {}

    private LiquidTransportCommit() {}

    static boolean apply(ServerLevel level, ContentField field, Map<BlockPos, ContentCell> initial,
                         Map<BlockPos, BlockState> states, Map<BlockPos, SubstanceLiquidBlockEntity> holders,
                         Collection<BlockPos> create, Map<BlockPos, ContentCell> updates,
                         Collection<BlockPos> changed, boolean vertical) {
        var invalidColumns = new HashSet<Column>();
        var reserved = new TreeMap<BlockPos, SubstanceLiquidBlockEntity>();
        for (BlockPos pos : create) {
            ContentCell planned = updates.get(pos);
            if (planned == null || planned.empty()) {
                continue;
            }
            var projection = ModFluids.SUBSTANCE.get().defaultFluidState().createLegacyBlock()
                    .setValue(LiquidBlock.LEVEL, LiquidVolume.toLevel(planned.volume()));
            if (!level.hasChunkAt(pos) || level.getBlockState(pos) != states.get(pos)
                    || !field.cell(pos).empty() || field.nativeOwned(pos)
                    || !level.setBlock(pos, projection, 3)
                    || !(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder)
                    || !holder.cell().empty() || holder.recovering()) {
                invalidColumns.add(new Column(pos.getX(), pos.getZ()));
                continue;
            }
            reserved.put(pos, holder);
            holders.put(pos, holder);
            states.put(pos, projection);
        }
        for (BlockPos pos : updates.keySet()) {
            var holder = holders.get(pos);
            if (!level.hasChunkAt(pos) || level.getBlockState(pos) != states.get(pos)
                    || !vertical && (field.transported(level, pos)
                    || holder != null && (holder.settled(level.getGameTime()) || field.gravityQueued(pos)))
                    || (holder == null
                    ? field.cell(pos) != initial.get(pos)
                    : level.getBlockEntity(pos) != holder || holder.recovering()
                    || holder.cell() != initial.get(pos) || !field.cell(pos).empty())) {
                invalidColumns.add(new Column(pos.getX(), pos.getZ()));
            }
        }
        if (!invalidColumns.isEmpty()) {
            if (vertical) {
                updates.keySet().removeIf(pos -> invalidColumns.contains(new Column(pos.getX(), pos.getZ())));
            } else {
                updates.clear();
            }
        }
        if (!vertical && !updates.isEmpty() && holders.keySet().containsAll(updates.keySet())
                && !journalHorizontal(level, holders, reserved, updates)) {
            updates.clear();
        }
        var blockUpdates = new TreeMap<BlockPos, ContentCell>();
        for (var entry : holders.entrySet()) {
            ContentCell target = updates.remove(entry.getKey());
            if (target != null) {
                blockUpdates.put(entry.getKey(), target);
            }
        }
        field.putAll(updates);
        for (BlockPos pos : updates.keySet()) {
            field.markTransport(level, pos);
        }
        for (var entry : blockUpdates.entrySet()) {
            holders.get(entry.getKey()).stageTransport(level, entry.getValue());
        }
        for (var entry : reserved.entrySet()) {
            BlockPos pos = entry.getKey();
            if (!blockUpdates.containsKey(pos) && level.hasChunkAt(pos)
                    && level.getBlockEntity(pos) == entry.getValue() && entry.getValue().cell().empty()) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            }
        }
        for (var entry : blockUpdates.entrySet()) {
            holders.get(entry.getKey()).publishTransport(level, entry.getValue());
        }
        for (BlockPos pos : updates.keySet()) {
            LiquidFieldManager.clearWaterlogged(level, pos);
            changed.add(pos);
            if (updates.get(pos).volume() < initial.get(pos).volume()) {
                LiquidGravity.wakeAbove(level, pos);
            }
        }
        return !updates.isEmpty() || !blockUpdates.isEmpty();
    }

    private static boolean journalHorizontal(ServerLevel level, Map<BlockPos, SubstanceLiquidBlockEntity> holders,
                                             Map<BlockPos, SubstanceLiquidBlockEntity> reserved,
                                             Map<BlockPos, ContentCell> updates) {
        BlockPos first = updates.keySet().iterator().next();
        if (updates.keySet().stream().allMatch(pos -> (pos.getX() >> 4) == (first.getX() >> 4)
                && (pos.getZ() >> 4) == (first.getZ() >> 4))) {
            return true;
        }
        LiquidJournal journal = LiquidJournal.get(level);
        var before = new TreeMap<BlockPos, LiquidJournal.State>();
        for (BlockPos pos : updates.keySet()) {
            var state = holders.get(pos).recoveryState();
            if (reserved.containsKey(pos) || state.generation() < 0) {
                state = new LiquidJournal.State(journal.nextGeneration(), state.revision(), state.cell());
            }
            before.put(pos, state);
        }
        long id = journal.commit(before, updates, reserved.keySet());
        if (id == 0) {
            return false;
        }
        for (var entry : before.entrySet()) {
            BlockPos pos = entry.getKey();
            holders.get(pos).journalRevision(entry.getValue().generation(), id);
            if (reserved.containsKey(pos)) {
                LiquidCreationReceipts.record(level, pos, id);
            }
        }
        return true;
    }
}
