package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.content.ModFluids;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class H1WbDualSourceGameTests {
    private static final String TAG = "H1-WB-D14-D15";
    private static final double EPS = 1.0e-9;
    private static final BlockPos SAME_CHUNK_WEST = new BlockPos(32868, 5, 32832);
    private static final BlockPos CAPACITY_WEST = new BlockPos(32884, 5, 32848);
    private static final BlockPos CROSS_WEST = new BlockPos(32831, 5, 32816);

    private H1WbDualSourceGameTests() {
    }

    private record Boundary(double environmentMoles, double environmentVolume, double gasMoles) {
    }

    private record CellView(BlockPos pos, ChunkPos chunk, boolean loaded, ContentCell cell, double heat) {
    }

    private static synchronized void record(String tag, String line) {
        String text = tag + " | " + line;
        Elesora.LOGGER.info("{} {}", TAG, text);
        try {
            Path file = Path.of(System.getProperty("user.dir", ".")).resolve("build")
                    .resolve("h1-wb-d14-dual-source-evidence.txt");
            Files.createDirectories(file.getParent());
            Files.writeString(file, text + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException error) {
            Elesora.LOGGER.error("{} evidence write failed {}", TAG, error.toString());
        }
    }

    private static boolean require(GameTestHelper helper, boolean condition, String message) {
        if (!condition) {
            helper.fail(message);
        }
        return condition;
    }

    private static String fmt(double value) {
        return String.format(Locale.ROOT, "%.12f", value);
    }

    private static CompositionData species(int element, int variant, int count, String label) {
        return new CompositionData("D14S" + element + "v" + variant + "c" + count + "_" + label,
                List.of(new ElementCount(element, variant, count)));
    }

    private static String speciesKey(CompositionData species) {
        return species.formula() + "@" + species.canonicalKey();
    }

    private static String describe(ContentCell cell) {
        Map<String, Double> sorted = new TreeMap<>();
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            sorted.merge(speciesKey(entry.getKey()), entry.getValue(), Double::sum);
        }
        StringBuilder builder = new StringBuilder("V=").append(fmt(cell.volume()))
                .append(" T=").append(fmt(cell.temperature())).append(" moles={");
        boolean first = true;
        for (Map.Entry<String, Double> entry : sorted.entrySet()) {
            if (!first) {
                builder.append(',');
            }
            first = false;
            builder.append(entry.getKey()).append('=').append(fmt(entry.getValue()));
        }
        return builder.append('}').toString();
    }

    private static double amount(ContentCell cell, CompositionData species) {
        return cell.moles().getOrDefault(species, 0.0);
    }

    private static double closeTolerance(double first, double second) {
        return Math.max(1.0e-12, Math.max(Math.abs(first), Math.abs(second)) * 1.0e-9);
    }

    private static boolean close(double first, double second) {
        return Double.isFinite(first) && Double.isFinite(second)
                && Math.abs(first - second) <= Math.max(EPS, closeTolerance(first, second));
    }

    private static boolean sameMoles(Map<CompositionData, Double> first,
                                     Map<CompositionData, Double> second) {
        TreeSet<CompositionData> keys = new TreeSet<>(
                (left, right) -> left.canonicalKey().compareTo(right.canonicalKey()));
        keys.addAll(first.keySet());
        keys.addAll(second.keySet());
        for (CompositionData key : keys) {
            double a = first.getOrDefault(key, 0.0);
            double b = second.getOrDefault(key, 0.0);
            if (Math.abs(a - b) > closeTolerance(a, b)) {
                return false;
            }
        }
        return true;
    }

    private static boolean sameCell(ContentCell first, ContentCell second) {
        return Math.abs(first.volume() - second.volume()) <= EPS
                && Math.abs(first.temperature() - second.temperature()) <= EPS
                && sameMoles(first.moles(), second.moles());
    }

    private static double totalVolume(ContentCell... cells) {
        double total = 0.0;
        for (ContentCell cell : cells) {
            total += cell.volume();
        }
        return total;
    }

    private static double totalHeat(ElementTable table, ContentCell... cells) {
        double total = 0.0;
        for (ContentCell cell : cells) {
            if (!cell.empty()) {
                total += HeatCapacity.of(table, cell) * cell.temperature();
            }
        }
        return total;
    }

    private static Boundary boundary(ServerLevel level) {
        ContentLedger.Audit audit = ContentLedger.audit(level);
        return new Boundary(audit.environmentMoles(), audit.environmentVolume(), audit.gasMoles());
    }

    private static CellView view(ServerLevel level, BlockPos pos, ElementTable table) {
        ContentCell cell = level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder
                ? holder.cell() : ContentCell.EMPTY;
        double heat = table == null ? 0.0 : HeatCapacity.of(table, cell) * cell.temperature();
        ChunkPos chunk = new ChunkPos(pos);
        boolean loaded = level.getChunkSource().getChunkNow(chunk.x, chunk.z) != null;
        return new CellView(pos, chunk, loaded, cell, heat);
    }

    private static void logBlockCell(ServerLevel level, ElementTable table, String tag,
                                     String stage, String label, BlockPos pos) {
        CellView value = view(level, pos, table);
        BlockPos posValue = value.pos();
        ChunkPos chunk = value.chunk();
        record(tag, stage + " label=" + label
                + " pos=" + posValue.getX() + ',' + posValue.getY() + ',' + posValue.getZ()
                + " chunk=" + chunk.x + ',' + chunk.z
                + " localX=" + Math.floorMod(posValue.getX(), 16)
                + " loaded=" + value.loaded()
                + " block=" + level.getBlockState(posValue).getBlock()
                + " cell={" + describe(value.cell()) + "}"
                + " heat=" + fmt(value.heat()));
    }

    private static void logFieldCell(ServerLevel level, ContentField field, ElementTable table,
                                     String tag, String stage, String label, BlockPos pos) {
        ContentCell cell = field.cell(pos);
        double heat = table == null ? 0.0 : HeatCapacity.of(table, cell) * cell.temperature();
        ChunkPos chunk = new ChunkPos(pos);
        boolean loaded = level.getChunkSource().getChunkNow(chunk.x, chunk.z) != null;
        record(tag, stage + " label=" + label
                + " pos=" + pos.getX() + ',' + pos.getY() + ',' + pos.getZ()
                + " chunk=" + chunk.x + ',' + chunk.z
                + " localX=" + Math.floorMod(pos.getX(), 16)
                + " loaded=" + loaded
                + " block=" + level.getBlockState(pos).getBlock()
                + " capacity=" + fmt(ContentCapacity.of(level, pos))
                + " cell={" + describe(cell) + "}"
                + " heat=" + fmt(heat));
    }

    private static SubstanceLiquidBlockEntity placeCell(ServerLevel level, BlockPos pos, ContentCell cell) {
        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(pos, ModFluids.SUBSTANCE.get().defaultFluidState().createLegacyBlock(), 3);
        if (!(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder)) {
            throw new IllegalStateException("missing liquid block entity at " + pos);
        }
        holder.setCell(cell);
        return holder;
    }

    private static void cleanupBlocks(ServerLevel level, TreeSet<BlockPos> positions) {
        for (BlockPos pos : positions) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(pos.below(), Blocks.AIR.defaultBlockState(), 3);
        }
    }

    private static String recordLedger(String tag, String label, Boundary before, Boundary after,
                                       ContentCell westBefore, ContentCell westAfter,
                                       ContentCell eastBefore, ContentCell eastAfter,
                                       ContentCell targetBefore, ContentCell targetAfter,
                                       List<CompositionData> species) {
        double envMolesDelta = after.environmentMoles() - before.environmentMoles();
        double envVolumeDelta = after.environmentVolume() - before.environmentVolume();
        double gasDelta = after.gasMoles() - before.gasMoles();
        record(tag, "boundary label=" + label
                + " envMoles=" + fmt(before.environmentMoles()) + "->" + fmt(after.environmentMoles())
                + " envVolume=" + fmt(before.environmentVolume()) + "->" + fmt(after.environmentVolume())
                + " gasMoles=" + fmt(before.gasMoles()) + "->" + fmt(after.gasMoles())
                + " deltaEnvMoles=" + fmt(envMolesDelta)
                + " deltaEnvVolume=" + fmt(envVolumeDelta)
                + " deltaGasMoles=" + fmt(gasDelta));
        if (Math.abs(envMolesDelta) > EPS || Math.abs(envVolumeDelta) > EPS
                || Math.abs(gasDelta) > EPS) {
            return label + " explicit boundary changed envMoles=" + envMolesDelta
                    + " envVolume=" + envVolumeDelta + " gasMoles=" + gasDelta;
        }
        double volumeBefore = totalVolume(westBefore, eastBefore, targetBefore);
        double volumeAfter = totalVolume(westAfter, eastAfter, targetAfter);
        record(tag, "volume label=" + label + " before=" + fmt(volumeBefore)
                + " after=" + fmt(volumeAfter) + " delta=" + fmt(volumeAfter - volumeBefore));
        if (Math.abs(volumeBefore - volumeAfter) > EPS * 10.0) {
            return label + " volume changed " + volumeBefore + "->" + volumeAfter;
        }
        for (ContentCell cell : List.of(westAfter, eastAfter, targetAfter)) {
            if (!Double.isFinite(cell.volume()) || cell.volume() < -EPS
                    || cell.volume() > LiquidVolume.FULL + EPS) {
                return label + " cell volume out of range: " + cell;
            }
            for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
                if (!Double.isFinite(entry.getValue()) || entry.getValue() < -EPS) {
                    return label + " non-finite or negative moles for " + entry.getKey();
                }
            }
        }
        for (CompositionData identity : species) {
            double westB = amount(westBefore, identity);
            double westA = amount(westAfter, identity);
            double eastB = amount(eastBefore, identity);
            double eastA = amount(eastAfter, identity);
            double targetB = amount(targetBefore, identity);
            double targetA = amount(targetAfter, identity);
            double outWest = westB - westA;
            double outEast = eastB - eastA;
            double inTarget = targetA - targetB;
            boolean closed = Math.abs(outWest + outEast - inTarget)
                    <= closeTolerance(outWest + outEast, inTarget);
            record(tag, "ledger label=" + label + " species=" + speciesKey(identity)
                    + " westBefore=" + fmt(westB) + " westAfter=" + fmt(westA)
                    + " westDelta=" + fmt(outWest)
                    + " eastBefore=" + fmt(eastB) + " eastAfter=" + fmt(eastA)
                    + " eastDelta=" + fmt(outEast)
                    + " targetBefore=" + fmt(targetB) + " targetAfter=" + fmt(targetA)
                    + " targetDelta=" + fmt(inTarget)
                    + " boundaryDelta=" + fmt(inTarget - outWest - outEast)
                    + " closure=" + closed);
            if (!closed) {
                return label + " species closure failed for " + speciesKey(identity)
                        + " sourceOut=" + (outWest + outEast) + " targetIn=" + inTarget;
            }
        }
        return null;
    }

    @GameTest(template = "empty", timeoutTicks = 120,
            batch = "serial_h1_wb_d14_same_chunk_empty_receiver")
    public static void sameChunkTwoSourcesEmptyReceiverSameTick(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (!require(helper, table != null && table.elements().size() >= 2,
                "element table too small")) {
            return;
        }
        ServerLevel level = helper.getLevel();
        String tag = "D14_SAME_CHUNK_EMPTY";
        BlockPos westPos = SAME_CHUNK_WEST;
        BlockPos targetPos = westPos.east();
        BlockPos eastPos = targetPos.east();
        ChunkPos westChunk = new ChunkPos(westPos);
        ChunkPos targetChunk = new ChunkPos(targetPos);
        ChunkPos eastChunk = new ChunkPos(eastPos);
        if (!require(helper, westChunk.x == targetChunk.x && targetChunk.x == eastChunk.x
                        && westChunk.z == targetChunk.z && targetChunk.z == eastChunk.z
                        && (westPos.getX() & 15) == 4 && (eastPos.getX() & 15) == 6,
                "same-chunk fixture crossed a chunk boundary")) {
            return;
        }
        CompositionData westSpecies = species(0, 0, 2, "west");
        CompositionData eastSpecies = species(1, 0, 3, "east");
        ContentCell westInitial = new ContentCell(1.0, Map.of(westSpecies, 2.0), 300.0);
        ContentCell eastInitial = new ContentCell(1.0, Map.of(eastSpecies, 3.0), 420.0);
        ContentCell targetInitial = ContentCell.EMPTY;
        TreeSet<BlockPos> cleanup = new TreeSet<>(List.of(westPos, targetPos, eastPos));
        try {
            level.getChunkAt(targetPos);
            SubstanceLiquidBlockEntity west = placeCell(level, westPos, westInitial);
            SubstanceLiquidBlockEntity target = placeCell(level, targetPos, targetInitial);
            SubstanceLiquidBlockEntity east = placeCell(level, eastPos, eastInitial);
            if (!require(helper, sameCell(west.cell(), westInitial)
                            && target.cell().empty() && sameCell(east.cell(), eastInitial),
                    "same-chunk fixture initial cells mismatch")) {
                return;
            }
            Boundary before = boundary(level);
            double heatBefore = totalHeat(table, westInitial, targetInitial, eastInitial);
            long tickBefore = level.getGameTime();
            record(tag, "fixture sameChunk=true chunk=" + targetChunk.x + ',' + targetChunk.z
                    + " westChunk=" + westChunk.x + ',' + westChunk.z
                    + " targetChunk=" + targetChunk.x + ',' + targetChunk.z
                    + " eastChunk=" + eastChunk.x + ',' + eastChunk.z
                    + " targetCapacity=" + fmt(LiquidVolume.FULL)
                    + " combinedSourceVolume=" + fmt(westInitial.volume() + eastInitial.volume())
                    + " tick=" + tickBefore);
            logBlockCell(level, table, tag, "before", "west", westPos);
            logBlockCell(level, table, tag, "before", "target", targetPos);
            logBlockCell(level, table, tag, "before", "east", eastPos);
            boolean first = west.levelNetwork(level);
            long tickAfter = level.getGameTime();
            boolean settledFirst = west.settled(tickBefore) && target.settled(tickBefore)
                    && east.settled(tickBefore);
            logBlockCell(level, table, tag, "after", "west", westPos);
            logBlockCell(level, table, tag, "after", "target", targetPos);
            logBlockCell(level, table, tag, "after", "east", eastPos);
            record(tag, "sequence phase=first callPos=" + westPos.toShortString()
                    + " tickBefore=" + tickBefore + " tickAfter=" + tickAfter
                    + " result=" + first + " settledAtTick=" + settledFirst
                    + " sameTick=" + (tickBefore == tickAfter));
            if (!require(helper, first, "same-chunk dual source network did not settle")) {
                return;
            }
            if (!require(helper, tickBefore == tickAfter && settledFirst,
                    "same-chunk settlement tick metadata mismatch")) {
                return;
            }
            ContentCell westAfter = west.cell();
            ContentCell targetAfter = target.cell();
            ContentCell eastAfter = east.cell();
            if (!require(helper, targetAfter.volume() > EPS
                            && targetAfter.moles().containsKey(westSpecies)
                            && targetAfter.moles().containsKey(eastSpecies)
                            && westAfter.volume() < westInitial.volume() - EPS
                            && eastAfter.volume() < eastInitial.volume() - EPS
                            && targetAfter.volume() <= LiquidVolume.FULL + EPS,
                    "same-chunk empty receiver did not collect both sources within capacity")) {
                return;
            }
            ContentCell westRepeatBefore = west.cell();
            ContentCell targetRepeatBefore = target.cell();
            ContentCell eastRepeatBefore = east.cell();
            boolean repeat = east.levelNetwork(level);
            long tickRepeat = level.getGameTime();
            boolean repeatChanged = !sameCell(westRepeatBefore, west.cell())
                    || !sameCell(targetRepeatBefore, target.cell())
                    || !sameCell(eastRepeatBefore, east.cell());
            record(tag, "sequence phase=repeatSameTick callPos=" + eastPos.toShortString()
                    + " tickBefore=" + tickBefore + " tickAfter=" + tickRepeat
                    + " result=" + repeat + " changed=" + repeatChanged
                    + " settledAtTick=" + (west.settled(tickBefore) && target.settled(tickBefore)
                    && east.settled(tickBefore)));
            if (!require(helper, !repeat && !repeatChanged && tickRepeat == tickBefore,
                    "same-tick repeat settlement changed cells or returned true")) {
                return;
            }
            Boundary after = boundary(level);
            double heatAfter = totalHeat(table, westRepeatBefore, targetRepeatBefore, eastRepeatBefore);
            record(tag, "heat sameTick before=" + fmt(heatBefore) + " after=" + fmt(heatAfter)
                    + " delta=" + fmt(heatAfter - heatBefore));
            if (!require(helper, Math.abs(heatAfter - heatBefore)
                    <= Math.max(1.0e-7, Math.abs(heatBefore) * 1.0e-9),
                    "same-chunk dual source settlement changed total heat")) {
                return;
            }
            String ledgerError = recordLedger(tag, "sameChunkEmpty", before, after,
                    westInitial, westRepeatBefore, eastInitial, eastRepeatBefore,
                    targetInitial, targetRepeatBefore, List.of(westSpecies, eastSpecies));
            if (!require(helper, ledgerError == null, String.valueOf(ledgerError))) {
                return;
            }
            double westLoss = westInitial.volume() - westRepeatBefore.volume();
            double eastLoss = eastInitial.volume() - eastRepeatBefore.volume();
            if (!require(helper, close(westLoss, eastLoss),
                    "symmetric sources donated unequal volume west=" + westLoss
                            + " east=" + eastLoss)) {
                return;
            }
            record(tag, "counters cells=3 identities=2 cellsWithContent=3 "
                    + "sameTickSettlements=1 repeatedSettlements=0 "
                    + "westLoss=" + fmt(westLoss) + " eastLoss=" + fmt(eastLoss)
                    + " targetGain=" + fmt(targetRepeatBefore.volume()));
        } finally {
            cleanupBlocks(level, cleanup);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120,
            batch = "serial_h1_wb_d14_same_chunk_insufficient_capacity")
    public static void sameChunkTwoSourcesInsufficientCapacity(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (!require(helper, table != null && table.elements().size() >= 2,
                "element table too small")) {
            return;
        }
        ServerLevel level = helper.getLevel();
        String tag = "D14_SAME_CHUNK_CAPACITY";
        BlockPos westPos = CAPACITY_WEST;
        BlockPos targetPos = westPos.east();
        BlockPos eastPos = targetPos.east();
        ChunkPos westChunk = new ChunkPos(westPos);
        ChunkPos targetChunk = new ChunkPos(targetPos);
        ChunkPos eastChunk = new ChunkPos(eastPos);
        if (!require(helper, westChunk.x == targetChunk.x && targetChunk.x == eastChunk.x
                        && westChunk.z == targetChunk.z && targetChunk.z == eastChunk.z
                        && (westPos.getX() & 15) == 4 && (eastPos.getX() & 15) == 6,
                "capacity fixture crossed a chunk boundary")) {
            return;
        }
        CompositionData westSpecies = species(0, 0, 2, "capacityWest");
        CompositionData eastSpecies = species(1, 0, 3, "capacityEast");
        ContentCell westInitial = new ContentCell(1.0, Map.of(westSpecies, 2.0), 300.0);
        ContentCell eastInitial = new ContentCell(1.0, Map.of(eastSpecies, 3.0), 300.0);
        ContentCell targetInitial = ContentCell.EMPTY;
        TreeSet<BlockPos> walls = new TreeSet<>();
        for (BlockPos center : List.of(westPos, targetPos, eastPos)) {
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos next = center.relative(direction);
                if (!next.equals(westPos) && !next.equals(targetPos) && !next.equals(eastPos)) {
                    walls.add(next);
                }
            }
        }
        TreeSet<BlockPos> cleanup = new TreeSet<>(List.of(westPos, targetPos, eastPos));
        cleanup.addAll(walls);
        ContentField field = ContentField.get(level);
        FluidRules original = FluidRules.get();
        FluidRules noEvaporation = new FluidRules(original.axes(), original.flow(),
                original.motion(), original.buoyancy(), original.fall(), original.canSwim(),
                original.canDrown(), original.anchors(), original.sounds(), original.effects(),
                new FluidRules.Evaporation(0.0), original.condensation(), original.phase(),
                original.reactions(), original.mixing(), original.immersion());
        try {
            FluidRules.set(noEvaporation);
            level.getChunkAt(targetPos);
            for (BlockPos pos : cleanup) {
                field.put(pos, ContentCell.EMPTY);
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            }
            for (BlockPos pos : List.of(westPos, targetPos, eastPos)) {
                field.put(pos.below(), ContentCell.EMPTY);
                level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 3);
            }
            for (BlockPos wall : walls) {
                level.setBlock(wall, Blocks.BARRIER.defaultBlockState(), 3);
            }
            level.setBlock(targetPos, Blocks.OAK_STAIRS.defaultBlockState(), 3);
            field.put(targetPos, targetInitial);
            double capacity = ContentCapacity.of(level, targetPos);
            if (!require(helper, capacity > EPS && capacity < LiquidVolume.FULL - EPS,
                    "partial capacity receiver was not set up: capacity=" + capacity)) {
                return;
            }
            if (!require(helper, capacity < 0.8,
                    "receiver capacity is not smaller than the two source shares: " + capacity)) {
                return;
            }
            field.put(westPos, westInitial);
            field.put(eastPos, eastInitial);
            Boundary before = boundary(level);
            long tickBefore = level.getGameTime();
            record(tag, "fixture sameChunk=true chunk=" + targetChunk.x + ',' + targetChunk.z
                    + " targetCapacity=" + fmt(capacity)
                    + " combinedSourceVolume=" + fmt(westInitial.volume() + eastInitial.volume())
                    + " tick=" + tickBefore);
            logFieldCell(level, field, table, tag, "before", "west", westPos);
            logFieldCell(level, field, table, tag, "before", "target", targetPos);
            logFieldCell(level, field, table, tag, "before", "east", eastPos);
            LiquidFieldTicker.tick(level);
            long tickAfter = level.getGameTime();
            logFieldCell(level, field, table, tag, "after", "west", westPos);
            logFieldCell(level, field, table, tag, "after", "target", targetPos);
            logFieldCell(level, field, table, tag, "after", "east", eastPos);
            ContentCell westAfter = field.cell(westPos);
            ContentCell targetAfter = field.cell(targetPos);
            ContentCell eastAfter = field.cell(eastPos);
            boolean wallsEmpty = true;
            for (BlockPos wall : walls) {
                wallsEmpty &= field.cell(wall).empty();
            }
            record(tag, "sequence phase=tick tickBefore=" + tickBefore + " tickAfter=" + tickAfter
                    + " sameTick=" + (tickBefore == tickAfter) + " wallsEmpty=" + wallsEmpty
                    + " targetSaturated=" + close(targetAfter.volume(), capacity)
                    + " targetWithinCapacity=" + (targetAfter.volume() <= capacity + EPS));
            if (!require(helper, tickBefore == tickAfter && wallsEmpty,
                    "capacity fixture timing or wall isolation failed")) {
                return;
            }
            if (!require(helper, targetAfter.volume() > EPS
                            && targetAfter.volume() <= capacity + EPS
                            && close(targetAfter.volume(), capacity)
                            && targetAfter.moles().containsKey(westSpecies)
                            && targetAfter.moles().containsKey(eastSpecies),
                    "capacity-limited target was not saturated by both sources: target="
                            + targetAfter + " capacity=" + capacity)) {
                return;
            }
            if (!require(helper, westAfter.volume() < westInitial.volume() - EPS
                            && eastAfter.volume() < eastInitial.volume() - EPS
                            && westAfter.volume() > EPS && eastAfter.volume() > EPS,
                    "capacity-limited sources did not retain their remainder: west="
                            + westAfter.volume() + " east=" + eastAfter.volume())) {
                return;
            }
            Boundary after = boundary(level);
            String ledgerError = recordLedger(tag, "sameChunkInsufficientCapacity", before, after,
                    westInitial, westAfter, eastInitial, eastAfter,
                    targetInitial, targetAfter, List.of(westSpecies, eastSpecies));
            if (!require(helper, ledgerError == null, String.valueOf(ledgerError))) {
                return;
            }
            double westLoss = westInitial.volume() - westAfter.volume();
            double eastLoss = eastInitial.volume() - eastAfter.volume();
            if (!require(helper, close(westLoss, eastLoss),
                    "capacity-limited sources donated unequal volume west=" + westLoss
                            + " east=" + eastLoss)) {
                return;
            }
            record(tag, "counters cells=3 identities=2 capacity=" + fmt(capacity)
                    + " targetVolume=" + fmt(targetAfter.volume())
                    + " retainedVolume=" + fmt(westAfter.volume() + eastAfter.volume())
                    + " wallsBlocked=" + walls.size());
        } finally {
            FluidRules.set(original);
            for (BlockPos pos : cleanup) {
                field.put(pos, ContentCell.EMPTY);
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                field.put(pos.below(), ContentCell.EMPTY);
                level.setBlock(pos.below(), Blocks.AIR.defaultBlockState(), 3);
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120,
            batch = "serial_h1_wb_d15_cross_chunk_empty_receiver")
    public static void crossChunkTwoSourcesEmptyReceiver(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (!require(helper, table != null && table.elements().size() >= 2,
                "element table too small")) {
            return;
        }
        ServerLevel level = helper.getLevel();
        String tag = "D15_CROSS_CHUNK_EMPTY";
        BlockPos westPos = CROSS_WEST;
        BlockPos targetPos = westPos.east();
        BlockPos eastPos = targetPos.east();
        ChunkPos westChunk = new ChunkPos(westPos);
        ChunkPos targetChunk = new ChunkPos(targetPos);
        ChunkPos eastChunk = new ChunkPos(eastPos);
        if (!require(helper, (westPos.getX() & 15) == 15 && (targetPos.getX() & 15) == 0
                        && westChunk.x + 1 == targetChunk.x && targetChunk.x == eastChunk.x
                        && westChunk.z == targetChunk.z && targetChunk.z == eastChunk.z,
                "cross-chunk fixture is not on an x=15/16 boundary")) {
            return;
        }
        CompositionData westSpecies = species(0, 0, 2, "crossWest");
        CompositionData eastSpecies = species(1, 0, 3, "crossEast");
        ContentCell westInitial = new ContentCell(1.0, Map.of(westSpecies, 2.0), 300.0);
        ContentCell eastInitial = new ContentCell(1.0, Map.of(eastSpecies, 3.0), 420.0);
        ContentCell targetInitial = ContentCell.EMPTY;
        TreeSet<BlockPos> cleanup = new TreeSet<>(List.of(westPos, targetPos, eastPos));
        try {
            level.getChunkAt(westPos);
            level.getChunkAt(targetPos);
            boolean westLoaded = level.getChunkSource().getChunkNow(westChunk.x, westChunk.z) != null;
            boolean targetLoaded = level.getChunkSource().getChunkNow(targetChunk.x, targetChunk.z) != null;
            boolean eastLoaded = level.getChunkSource().getChunkNow(eastChunk.x, eastChunk.z) != null;
            if (!require(helper, westLoaded && targetLoaded && eastLoaded,
                    "cross-chunk fixture chunks were not loaded")) {
                return;
            }
            SubstanceLiquidBlockEntity west = placeCell(level, westPos, westInitial);
            SubstanceLiquidBlockEntity target = placeCell(level, targetPos, targetInitial);
            SubstanceLiquidBlockEntity east = placeCell(level, eastPos, eastInitial);
            if (!require(helper, sameCell(west.cell(), westInitial)
                            && target.cell().empty() && sameCell(east.cell(), eastInitial),
                    "cross-chunk fixture initial cells mismatch")) {
                return;
            }
            Boundary before = boundary(level);
            double heatBefore = totalHeat(table, westInitial, targetInitial, eastInitial);
            long tickBefore = level.getGameTime();
            record(tag, "fixture boundary=x15_16 westChunk=" + westChunk.x + ',' + westChunk.z
                    + " targetChunk=" + targetChunk.x + ',' + targetChunk.z
                    + " eastChunk=" + eastChunk.x + ',' + eastChunk.z
                    + " westLoaded=" + westLoaded + " targetLoaded=" + targetLoaded
                    + " eastLoaded=" + eastLoaded
                    + " tick=" + tickBefore
                    + " scope=loadedChunksOnly noUnloadReload=true noDiskRecoveryClaim=true");
            logBlockCell(level, table, tag, "before", "west", westPos);
            logBlockCell(level, table, tag, "before", "target", targetPos);
            logBlockCell(level, table, tag, "before", "east", eastPos);
            boolean first = west.levelNetwork(level);
            long tickAfter = level.getGameTime();
            boolean settledFirst = west.settled(tickBefore) && target.settled(tickBefore)
                    && east.settled(tickBefore);
            boolean unchangedFirst = sameCell(west.cell(), westInitial)
                    && target.cell().empty() && sameCell(east.cell(), eastInitial);
            logBlockCell(level, table, tag, "after", "west", westPos);
            logBlockCell(level, table, tag, "after", "target", targetPos);
            logBlockCell(level, table, tag, "after", "east", eastPos);
            record(tag, "sequence phase=first callPos=" + westPos.toShortString()
                    + " tickBefore=" + tickBefore + " tickAfter=" + tickAfter
                    + " result=" + first + " settledAtTick=" + settledFirst
                    + " unchanged=" + unchangedFirst + " sameTick=" + (tickBefore == tickAfter));
            boolean repeat = east.levelNetwork(level);
            long tickRepeat = level.getGameTime();
            boolean settledRepeat = west.settled(tickBefore) && target.settled(tickBefore)
                    && east.settled(tickBefore);
            boolean unchangedRepeat = sameCell(west.cell(), westInitial)
                    && target.cell().empty() && sameCell(east.cell(), eastInitial);
            record(tag, "sequence phase=repeatSameTick callPos=" + eastPos.toShortString()
                    + " tickBefore=" + tickBefore + " tickAfter=" + tickRepeat
                    + " result=" + repeat + " settledAtTick=" + settledRepeat
                    + " unchanged=" + unchangedRepeat);
            Boundary after = boundary(level);
            double heatAfter = totalHeat(table, west.cell(), target.cell(), east.cell());
            record(tag, "SETTLED crossChunkEmptyReceiver levelNetworkReturn=" + first
                    + " settledAtTick=" + settledFirst
                    + " repeatReturn=" + repeat + " repeatSettled=" + settledRepeat
                    + " cellsUnchanged=" + unchangedFirst + " repeatUnchanged=" + unchangedRepeat
                    + " heatDelta=" + fmt(heatAfter - heatBefore));
            if (!require(helper, first && !repeat && tickBefore == tickAfter && tickRepeat == tickBefore,
                    "cross-chunk empty receiver must settle once and not again in the same tick")) {
                return;
            }
            if (!require(helper, settledFirst && settledRepeat && !unchangedFirst && !unchangedRepeat
                            && !target.cell().empty(),
                    "cross-chunk empty receiver must apply and mark every cell settled")) {
                return;
            }
            if (!require(helper, Math.abs(heatAfter - heatBefore)
                            <= Math.max(1.0e-7, Math.abs(heatBefore) * 1.0e-9),
                    "cross-chunk settlement changed total heat")) {
                return;
            }
            String ledgerError = recordLedger(tag, "crossChunkEmpty", before, after,
                    westInitial, west.cell(), eastInitial, east.cell(),
                    targetInitial, target.cell(), List.of(westSpecies, eastSpecies));
            if (!require(helper, ledgerError == null, String.valueOf(ledgerError))) {
                return;
            }
            record(tag, "counters cells=3 identities=2 chunks=2 loadedBefore=3 "
                    + "levelNetworkReturnTrue=1 repeatReturnFalse=1 appliedSettlements=1 DEFECT=false");
        } finally {
            cleanupBlocks(level, cleanup);
        }
        helper.succeed();
    }
}
