package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.event.level.ChunkEvent;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

public final class NativeLiquidBridge {
    private static final int BODY_BUDGET = 128;
    private static final int CONTACT_BUDGET = 128;
    private static final int CONVERSION_BUDGET = 32;
    private static final int SCAN_BUDGET = 1024;
    private static final int SCAN_BATCHES = 1;
    private static final Map<ServerLevel, Probe> PROBES = new WeakHashMap<>();
    private static final Map<ServerLevel, ScanQueue> SCANS = new WeakHashMap<>();

    private static final class Probe {
        private long tick = Long.MIN_VALUE;
        private int converted;
        private final Set<Long> visited = new HashSet<>();
    }

    private static final class Cursor {
        private final int x;
        private final int z;
        private int section;
        private int offset;
        private int unavailable;

        private Cursor(int x, int z) {
            this.x = x;
            this.z = z;
        }
    }

    private static final class ScanQueue {
        private final ArrayDeque<Cursor> pending = new ArrayDeque<>();
        private final Set<Long> queued = new HashSet<>();
    }
    private NativeLiquidBridge() {
    }

    public static void chunkLoaded(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getChunk() instanceof LevelChunk chunk)) {
            return;
        }
        if (FluidServerRuntime.deferOldChain(level)) {
            return;
        }
        ContentField.get(level);
        LiquidRemovalReceipts.loaded(level, chunk);
        NativeLiquidReceipts.loaded(level, chunk);
        ScanQueue queue = SCANS.computeIfAbsent(level, ignored -> new ScanQueue());
        if (queue.queued.add(chunk.getPos().toLong())) {
            queue.pending.addLast(new Cursor(chunk.getPos().x, chunk.getPos().z));
        }
    }

    static void scanLoaded(ServerLevel level) {
        LiquidRemovalReceipts.recover(level);
        NativeLiquidReceipts.recover(level);
        ScanQueue queue = SCANS.get(level);
        if (queue == null || queue.pending.isEmpty() || ElementTableHolder.get() == null) {
            return;
        }
        int budget = SCAN_BUDGET;
        int batches = SCAN_BATCHES;
        int remainingChunks = queue.pending.size();
        while (budget > 0 && batches > 0 && remainingChunks-- > 0 && !queue.pending.isEmpty()) {
            Cursor cursor = queue.pending.removeFirst();
            LevelChunk chunk = level.getChunkSource().getChunkNow(cursor.x, cursor.z);
            if (chunk == null) {
                if (++cursor.unavailable < 200) {
                    queue.pending.addLast(cursor);
                } else {
                    queue.queued.remove(ChunkPos.asLong(cursor.x, cursor.z));
                }
                continue;
            }
            cursor.unavailable = 0;
            var sections = chunk.getSections();
            while (budget > 0 && batches > 0 && cursor.section < sections.length) {
                var section = sections[cursor.section];
                if (cursor.offset == 0 && !section.maybeHas(NativeLiquidBridge::nativeSource)) {
                    cursor.section++;
                    cursor.offset = 0;
                    budget--;
                    continue;
                }
                int offset = cursor.offset++;
                int sectionIndex = cursor.section;
                int x = offset & 15;
                int z = (offset >> 4) & 15;
                int y = (offset >> 8) & 15;
                if (cursor.offset == 4096) {
                    cursor.section++;
                    cursor.offset = 0;
                }
                budget--;
                BlockState candidate = section.getBlockState(x, y, z);
                if (nativeSource(candidate)) {
                    batches--;
                    BlockPos pos = new BlockPos((cursor.x << 4) + x,
                            (chunk.getSectionYFromSectionIndex(sectionIndex) << 4) + y,
                            (cursor.z << 4) + z);
                    if (ContentField.get(level).nativeOwned(pos)) {
                        refreshNativeProjection(level, pos);
                        continue;
                    }
                    ReservoirRules.Entry rule = Reservoir.entryAt(level, pos);
                    var ownership = rule == null ? ReservoirHeat.Ownership.UNKNOWN
                            : ReservoirHeat.ownership(level, rule, pos);
                    boolean old = ownership == ReservoirHeat.Ownership.OWNED;
                    ReservoirHeat.State stored = old ? ReservoirHeat.state(level, rule, pos) : null;
                    if (stored != null && stored.volume() <= 0.0) {
                        Reservoir.tickLegacy(level, pos, candidate.getFluidState());
                    } else if (rule != null && ownership != ReservoirHeat.Ownership.UNKNOWN) {
                        if (probe(level).converted >= CONVERSION_BUDGET
                                || !old && ReservoirHeat.compositionOf(rule).empty()) {
                            cursor.section = sectionIndex;
                            cursor.offset = offset;
                            break;
                        }
                        boolean converted = convert(level, pos);
                        if (!converted && old && stored != null && hasLegacyOutlet(level, pos)) {
                            Reservoir.tickLegacy(level, pos, candidate.getFluidState());
                        }
                    }
                }
            }
            if (cursor.section < sections.length) {
                queue.pending.addLast(cursor);
            } else {
                queue.queued.remove(chunk.getPos().toLong());
            }
        }
    }

    private static boolean nativeSource(BlockState state) {
        return (state.getBlock() instanceof LiquidBlock && !(state.getBlock() instanceof SubstanceLiquidBlock)
                || LiquidFieldManager.waterlogged(state)) && state.getFluidState().isSource();
    }

    private static boolean hasLegacyOutlet(ServerLevel level, BlockPos pos) {
        for (Direction direction : List.of(Direction.DOWN, Direction.NORTH, Direction.SOUTH,
                Direction.WEST, Direction.EAST)) {
            BlockPos target = pos.relative(direction);
            if (direction == Direction.DOWN ? Reservoir.emptyOutlet(level, target)
                    : Reservoir.sideOutlet(level, target)) {
                return true;
            }
        }
        return false;
    }

    public static void contact(ServerLevel level, BlockPos origin) {
        for (Direction direction : Direction.values()) {
            BlockPos next = origin.relative(direction);
            if (!claim(level, next)) {
                continue;
            }
            if (!convert(level, next)) {
                Reservoir.releaseDown(level, next);
            }
        }
    }

    public static boolean tick(ServerLevel level, BlockPos pos) {
        if (ContentField.get(level).nativeOwned(pos)) {
            refreshNativeProjection(level, pos);
            return true;
        }
        BlockState before = level.getBlockState(pos);
        if (!(before.getBlock() instanceof LiquidBlock) && !LiquidFieldManager.waterlogged(before)
                || before.getBlock() instanceof SubstanceLiquidBlock) {
            return false;
        }
        if (claim(level, pos)) {
            boolean converted = convert(level, pos);
            if (converted && (LiquidFieldManager.waterlogged(before)
                    || !level.getBlockState(pos).equals(before))) {
                return true;
            }
        }
        if (LiquidFieldManager.waterlogged(before)) {
            return false;
        }
        ReservoirRules.Entry rule = Reservoir.entryAt(level, pos);
        if (rule == null) {
            return false;
        }
        var ownership = ReservoirHeat.ownership(level, rule, pos);
        if (ownership == ReservoirHeat.Ownership.OWNED) {
            return false;
        }
        var fluid = before.getFluidState().getType();
        if (ownership == ReservoirHeat.Ownership.UNKNOWN) {
            level.scheduleTick(pos, fluid, Math.max(1, fluid.getTickDelay(level)));
            return true;
        }
        if (!before.getFluidState().isSource()) {
            if (!InfiniteWaterSupply.promoteNative(level, pos)) {
                level.scheduleTick(pos, fluid, Math.max(1, fluid.getTickDelay(level)));
            }
            return true;
        }
        level.scheduleTick(pos, fluid, 1);
        return true;
    }

    static void prepareInteraction(ServerLevel level, BlockPos pos) {
        if (level.hasChunkAt(pos) && !level.isOutsideBuildHeight(pos)) {
            convert(level, pos);
        }
    }

    private static boolean claim(ServerLevel level, BlockPos pos) {
        Probe probe = probe(level);
        return probe.visited.size() < CONTACT_BUDGET && probe.visited.add(pos.asLong());
    }

    private static Probe probe(ServerLevel level) {
        Probe probe = PROBES.computeIfAbsent(level, ignored -> new Probe());
        if (probe.tick != level.getGameTime()) {
            probe.tick = level.getGameTime();
            probe.visited.clear();
            probe.converted = 0;
        }
        return probe;
    }

    private static boolean convert(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos)
                || ContentField.get(level).nativeOwned(pos)
                || !ContentField.get(level).cell(pos).empty()) {
            return false;
        }
        Probe probe = probe(level);
        if (probe.converted >= CONVERSION_BUDGET) {
            return false;
        }
        BlockState before = level.getBlockState(pos);
        var fluid = before.getFluidState();
        if (LiquidFieldManager.waterlogged(before)) {
            boolean converted = convertContained(level, pos, before);
            if (converted) {
                probe.converted++;
            }
            return converted;
        }
        if (!(before.getBlock() instanceof LiquidBlock) || before.getBlock() instanceof SubstanceLiquidBlock
                || fluid.isEmpty()) {
            return false;
        }
        ReservoirRules.Entry rule = Reservoir.entryAt(level, pos);
        if (rule == null) {
            return false;
        }
        var ownership = ReservoirHeat.ownership(level, rule, pos);
        if (ownership == ReservoirHeat.Ownership.OWNED) {
            return fluid.isSource() && convertLegacySource(level, pos, rule);
        }
        if (ownership != ReservoirHeat.Ownership.UNOWNED) {
            return false;
        }
        Map<BlockPos, BlockState> body = new LinkedHashMap<>();
        var queue = new ArrayDeque<BlockPos>();
        queue.add(pos.immutable());
        int sources = 0;
        boolean complete = true;
        while (!queue.isEmpty()) {
            BlockPos current = queue.removeFirst();
            if (body.containsKey(current)) {
                continue;
            }
            BlockState state = level.getBlockState(current);
            if (!Reservoir.matches(state.getFluidState(), rule.fluid())) {
                continue;
            }
            if (body.size() >= BODY_BUDGET) {
                complete = false;
                break;
            }
            if (!(state.getBlock() instanceof LiquidBlock) || state.getBlock() instanceof SubstanceLiquidBlock
                    || !ContentField.get(level).cell(current).empty()) {
                complete = false;
                continue;
            }
            body.put(current.immutable(), state);
            if (state.getFluidState().isSource()) {
                sources++;
            }
            for (Direction direction : Direction.values()) {
                BlockPos next = current.relative(direction);
                if (level.isOutsideBuildHeight(next)) {
                    continue;
                }
                if (!level.hasChunkAt(next)) {
                    complete = false;
                    continue;
                }
                if (Reservoir.matches(level.getFluidState(next), rule.fluid())) {
                    if ((next.getX() >> 4) != (pos.getX() >> 4)
                            || (next.getZ() >> 4) != (pos.getZ() >> 4)) {
                        complete = false;
                        continue;
                    }
                    queue.add(next);
                }
            }
        }
        if (sources == 0) {
            if (!complete) {
                return false;
            }
            boolean removed = false;
            for (var entry : body.entrySet()) {
                if (probe.converted >= CONVERSION_BUDGET) {
                    break;
                }
                if (level.getBlockState(entry.getKey()).equals(entry.getValue())
                        && level.setBlock(entry.getKey(), Blocks.AIR.defaultBlockState(), 2)) {
                    probe.converted++;
                    removed = true;
                }
            }
            return removed;
        }
        if (sources > CONVERSION_BUDGET - probe.converted) {
            complete = false;
        }
        var table = ElementTableHolder.get();
        var composition = ReservoirHeat.compositionOf(rule);
        var cell = ContentCell.fromVolume(table, composition, LiquidVolume.FULL, rule.temperature());
        if (cell.empty()) {
            return false;
        }
        ReservoirHeat.discardUnwritten(level, rule);
        ContentField field = ContentField.get(level);
        for (var entry : body.entrySet()) {
            BlockPos current = entry.getKey();
            if (!entry.getValue().getFluidState().isSource()) {
                continue;
            }
            if (probe.converted >= CONVERSION_BUDGET) {
                break;
            }
            if (!level.getBlockState(current).equals(entry.getValue())) {
                continue;
            }
            field.claimNative(current, rule.fluid(), "");
            field.put(current, cell);
            probe.converted++;
            LiquidFieldManager.sync(level, current);
        }
        if (complete) {
            for (var entry : body.entrySet()) {
                if (!entry.getValue().getFluidState().isSource()
                        && level.getBlockState(entry.getKey()).equals(entry.getValue())) {
                    level.setBlock(entry.getKey(), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        return true;
    }

    private static boolean convertLegacySource(ServerLevel level, BlockPos pos, ReservoirRules.Entry rule) {
        if (!ReservoirHeat.detachable(level, rule, pos)) {
            return false;
        }
        String key = ReservoirHeat.storedKey(level, rule, pos);
        if (key == null) {
            return false;
        }
        Reservoir.Withdrawal withdrawal = Reservoir.previewMixture(level, pos, LiquidVolume.FULL);
        if (withdrawal == null || !withdrawal.commit(level, pos)) {
            return false;
        }
        ReservoirHeat.moveRepresentative(level, rule, pos);
        ContentField field = ContentField.get(level);
        field.claimNative(pos, rule.fluid(), key);
        field.put(pos, withdrawal.result().cell());
        probe(level).converted++;
        ReservoirBody.invalidate(level, pos);
        LiquidFieldManager.sync(level, pos);
        return true;
    }

    public static void refreshNativeProjection(ServerLevel level, BlockPos pos) {
        ContentField field = ContentField.get(level);
        String fluid = field.nativeFluid(pos);
        if (fluid == null || !field.cell(pos).empty() || !level.hasChunkAt(pos)) {
            return;
        }
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof LiquidBlock && !(state.getBlock() instanceof SubstanceLiquidBlock)
                && Reservoir.matches(state.getFluidState(), fluid)) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            ReservoirBody.invalidate(level, pos);
        }
    }

    public static boolean allowNativeProjection(ServerLevel level, BlockPos pos, BlockState state) {
        ContentField field = ContentField.active(level);
        return field != null && field.nativeOwned(pos) && !field.cell(pos).empty()
                && state.getBlock() instanceof LiquidBlock && !(state.getBlock() instanceof SubstanceLiquidBlock)
                && Reservoir.matches(state.getFluidState(), field.nativeFluid(pos));
    }

    public static void recordProjectionChange(ServerLevel level, BlockPos pos, BlockState after) {
        ContentField field = ContentField.active(level);
        if (field == null || !field.nativeOwned(pos) || !level.hasChunkAt(pos)) {
            return;
        }
        BlockState before = level.getBlockState(pos);
        String fluid = field.nativeFluid(pos);
        if (before.getBlock() instanceof LiquidBlock && !(before.getBlock() instanceof SubstanceLiquidBlock)
                && before.getFluidState().isSource() && Reservoir.matches(before.getFluidState(), fluid)
                && !(after.getBlock() instanceof LiquidBlock && !(after.getBlock() instanceof SubstanceLiquidBlock)
                && Reservoir.matches(after.getFluidState(), fluid))) {
            NativeLiquidReceipts.record(level, pos, before, field.nativeReservoir(pos));
        }
    }

    private static boolean convertContained(ServerLevel level, BlockPos pos, BlockState state) {
        ReservoirRules.Entry rule = Reservoir.entryAt(level, pos);
        double volume = ContentCapacity.of(state, level, pos);
        if (rule == null || !(volume > 0.0)) {
            return false;
        }
        ContentCell cell;
        var ownership = ReservoirHeat.ownership(level, rule, pos);
        if (ownership == ReservoirHeat.Ownership.UNKNOWN) {
            return false;
        }
        if (ownership == ReservoirHeat.Ownership.OWNED) {
            Reservoir.Withdrawal withdrawal = Reservoir.previewMixture(level, pos, volume);
            if (withdrawal == null || !withdrawal.commit(level, pos)) {
                return false;
            }
            ReservoirHeat.moveRepresentative(level, rule, pos);
            cell = withdrawal.result().cell();
        } else {
            cell = ContentCell.fromVolume(ElementTableHolder.get(), ReservoirHeat.compositionOf(rule),
                    volume, rule.temperature());
            if (cell.empty()) {
                return false;
            }
        }
        ContentField.get(level).put(pos, cell);
        var natural = ReservoirHeat.compositionOf(rule);
        if (cell.moles().size() != 1 || !cell.moles().containsKey(natural)
                || cell.volume() < volume - 1.0e-9) {
            LiquidFieldManager.clearWaterlogged(level, pos);
        }
        LiquidFieldManager.sync(level, pos);
        return true;
    }

}
