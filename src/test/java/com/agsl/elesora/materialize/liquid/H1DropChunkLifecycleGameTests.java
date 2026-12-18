package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.content.ModFluids;
import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.materialize.gas.engine.GasParcel;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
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
import net.neoforged.neoforge.common.FarmlandWaterManager;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class H1DropChunkLifecycleGameTests {
    private static final String TAG = "H1DROPCHUNK";
    private static final int UNLOAD_DELAY = 5;
    private static final int WAKE_DELAY = 3;

    private H1DropChunkLifecycleGameTests() {
    }

    private record Probe(String name, BlockPos pos) {
    }

    private static synchronized void record(String tag, String line) {
        String text = tag + " | " + line;
        Elesora.LOGGER.info("{} {}", TAG, text);
        try {
            Path root = Path.of(System.getProperty("user.dir", "."));
            Path file = root.resolve("build").resolve("h1-drop-chunk-lifecycle-gametest.txt");
            Files.createDirectories(file.getParent());
            Files.writeString(file, text + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException error) {
            Elesora.LOGGER.error("{} save failed {}", TAG, error.toString());
        }
    }

    private static boolean check(GameTestHelper helper, boolean condition, String message) {
        if (!condition) {
            helper.fail(message);
        }
        return condition;
    }

    private static String fmt(double value) {
        return String.format(Locale.ROOT, "%.9f", value);
    }

    private static CompositionData species(ElementTable table, ElementCount count) {
        List<ElementCount> counts = List.of(count);
        return new CompositionData(GasSubstance.of(table, counts).formula(), counts);
    }

    private static String cellMoles(ContentCell cell) {
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            if (builder.length() > 0) {
                builder.append('+');
            }
            builder.append(entry.getKey().formula())
                    .append('@').append(entry.getKey().canonicalKey())
                    .append('=').append(fmt(entry.getValue()));
        }
        return builder.length() == 0 ? "none" : builder.toString();
    }

    private static void clearProbe(ServerLevel level, BlockPos pos) {
        ContentField.get(level).put(pos, ContentCell.EMPTY);
        LiquidCellArchive.remove(level, pos);
        LiquidCellIndex.remove(level, pos);
    }

    private static boolean inside(BlockPos pos, BlockPos min, BlockPos max) {
        return pos.getX() >= min.getX() && pos.getX() <= max.getX()
                && pos.getY() >= min.getY() && pos.getY() <= max.getY()
                && pos.getZ() >= min.getZ() && pos.getZ() <= max.getZ();
    }

    private static void clearFieldArea(ServerLevel level, BlockPos min, BlockPos max) {
        ContentField field = ContentField.get(level);
        List<BlockPos> stale = new ArrayList<>();
        for (Map.Entry<BlockPos, ContentCell> entry : field.snapshot().entrySet()) {
            if (inside(entry.getKey(), min, max)) {
                stale.add(entry.getKey());
            }
        }
        for (BlockPos pos : stale) {
            field.put(pos, ContentCell.EMPTY);
            LiquidCellArchive.remove(level, pos);
            LiquidCellIndex.remove(level, pos);
        }
    }

    private static void clearGasArea(ServerLevel level, GasGrid grid, BlockPos min, BlockPos max) {
        grid.refreshAvailability((x, y, z) ->
                level.getChunkSource().getChunkNow(x >> 4, z >> 4) == null);
        List<GasGrid.Node> stale = new ArrayList<>();
        for (GasGrid.Node node : grid.inventory()) {
            if (inside(new BlockPos(node.x(), node.y(), node.z()), min, max)) {
                stale.add(node);
            }
        }
        for (GasGrid.Node node : stale) {
            for (GasSubstance substance : node.parts().keySet()) {
                if (!substance.formula().isEmpty()) {
                    grid.absorb(node.x() + 0.5, node.y() + 0.5, node.z() + 0.5, 0.1,
                            substance.formula(), node.amount() + 1.0);
                }
            }
        }
    }

    private static void placeLiquid(ServerLevel level, BlockPos pos, ContentCell cell) {
        BlockState fluid = ModFluids.SUBSTANCE.get().defaultFluidState().createLegacyBlock();
        level.setBlock(pos, fluid, 11);
        if (level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder) {
            holder.setCell(cell);
        }
    }

    private static long generation(SubstanceLiquidBlockEntity holder, ServerLevel level) {
        CompoundTag tag = holder.getUpdateTag(level.registryAccess());
        return tag.getLong("liquid_generation");
    }

    private static long revision(SubstanceLiquidBlockEntity holder, ServerLevel level) {
        CompoundTag tag = holder.getUpdateTag(level.registryAccess());
        return tag.getLong("liquid_revision");
    }

    private static String describe(ServerLevel level, Probe probe) {
        BlockPos pos = probe.pos();
        ChunkPos chunk = new ChunkPos(pos);
        boolean loaded = level.getChunkSource().getChunkNow(chunk.x, chunk.z) != null;
        ContentField field = ContentField.get(level);
        ContentCell fieldCell = field.cell(pos);
        StringBuilder builder = new StringBuilder(probe.name())
                .append(" pos=").append(pos.getX()).append(',').append(pos.getY()).append(',').append(pos.getZ())
                .append(" chunk=").append(chunk.x).append(',').append(chunk.z)
                .append(" loaded=").append(loaded)
                .append(" field=");
        if (fieldCell.empty()) {
            builder.append("empty");
        } else {
            builder.append("v=").append(fmt(fieldCell.volume()))
                    .append(" T=").append(fmt(fieldCell.temperature()))
                    .append(" moles=").append(cellMoles(fieldCell));
        }
        builder.append(" archiveHeat=").append(fmt(LiquidCellArchive.heatAt(level, pos)));
        if (!loaded) {
            builder.append(" block=unloaded");
            return builder.toString();
        }
        BlockState state = level.getBlockState(pos);
        builder.append(" block=").append(state.getBlock());
        if (state.hasProperty(LiquidBlock.LEVEL)) {
            builder.append(" level=").append(state.getValue(LiquidBlock.LEVEL));
        }
        if (level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder) {
            ContentCell cell = holder.cell();
            ElementTable table = ElementTableHolder.get();
            double heat = table == null ? 0.0 : HeatCapacity.of(table, cell) * cell.temperature();
            builder.append(" cellEmpty=").append(cell.empty())
                    .append(" volume=").append(fmt(cell.volume()))
                    .append(" temperature=").append(fmt(cell.temperature()))
                    .append(" moles=").append(cellMoles(cell))
                    .append(" cellHeat=").append(fmt(heat))
                    .append(" generation=").append(generation(holder, level))
                    .append(" revision=").append(revision(holder, level));
        } else {
            builder.append(" blockEntity=none");
        }
        return builder.toString();
    }

    private static String ledgerSummary(ServerLevel level, String stage) {
        HeatLedger.Report report = HeatLedger.report(level);
        return stage
                + " ledgerCells=" + fmt(report.cells())
                + " ledgerGas=" + fmt(report.gas())
                + " ledgerTotal=" + fmt(report.total())
                + " loadedIndexCells=" + LiquidCellIndex.loadedCells(level).size()
                + " archiveUnloadedHeat=" + fmt(LiquidCellArchive.unloadedHeat(level))
                + " fluidTicks=" + level.getFluidTicks().count();
    }

    private static void recordState(ServerLevel level, String tag, String stage, List<Probe> probes) {
        for (Probe probe : probes) {
            record(tag, stage + " " + describe(level, probe));
        }
        record(tag, ledgerSummary(level, stage));
    }

    private static String gasParts(GasGrid.Node node) {
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<GasSubstance, GasParcel> entry : node.parts().entrySet()) {
            if (builder.length() > 0) {
                builder.append('+');
            }
            builder.append(entry.getKey().formula())
                    .append('@').append(entry.getKey().identity().key())
                    .append('=').append(fmt(entry.getValue().moles()));
        }
        return builder.length() == 0 ? "none" : builder.toString();
    }

    private static boolean inGasScope(GasGrid.Node node, List<BlockPos> scope) {
        for (BlockPos pos : scope) {
            if (node.x() == pos.getX() && node.y() == pos.getY() && node.z() == pos.getZ()) {
                return true;
            }
        }
        return false;
    }

    private static List<GasGrid.Node> gasNodes(GasGrid grid, List<BlockPos> scope, boolean active) {
        List<GasGrid.Node> nodes = new ArrayList<>();
        for (GasGrid.Node node : active ? grid.nodes() : grid.inventory()) {
            if (inGasScope(node, scope)) {
                nodes.add(node);
            }
        }
        return nodes;
    }

    private static double gasTotalMoles(GasGrid grid, List<BlockPos> scope) {
        double total = 0.0;
        for (GasGrid.Node node : gasNodes(grid, scope, false)) {
            for (GasParcel parcel : node.parts().values()) {
                total += parcel.moles();
            }
        }
        return total;
    }

    private static String gasInventoryExact(GasGrid grid, List<BlockPos> scope) {
        StringBuilder builder = new StringBuilder();
        for (GasGrid.Node node : gasNodes(grid, scope, false)) {
            builder.append(node.x()).append(',').append(node.y()).append(',').append(node.z())
                    .append('|').append(Double.toString(node.amount()))
                    .append('|').append(Double.toString(node.temperature()));
            for (Map.Entry<GasSubstance, GasParcel> entry : node.parts().entrySet()) {
                builder.append('|').append(entry.getKey().identity().key())
                        .append('=').append(Double.toString(entry.getValue().moles()))
                        .append('/').append(Double.toString(entry.getValue().volume()));
            }
            builder.append(';');
        }
        return builder.toString();
    }

    private static String gasSnapshot(GasGrid grid, String label, List<BlockPos> scope) {
        List<GasGrid.Node> active = gasNodes(grid, scope, true);
        List<GasGrid.Node> inventory = gasNodes(grid, scope, false);
        StringBuilder builder = new StringBuilder(label)
                .append(" activeNodes=").append(active.size())
                .append(" inventoryNodes=").append(inventory.size())
                .append(" totalMoles=").append(fmt(gasTotalMoles(grid, scope)))
                .append(" active=");
        for (GasGrid.Node node : active) {
            builder.append('[').append(node.x()).append(',').append(node.y()).append(',').append(node.z()).append(']');
        }
        for (GasGrid.Node node : inventory) {
            builder.append(" node=").append(node.x()).append(',').append(node.y()).append(',').append(node.z())
                    .append(" amount=").append(fmt(node.amount()))
                    .append(" temperature=").append(fmt(node.temperature()))
                    .append(" parts=").append(gasParts(node));
        }
        return builder.toString();
    }

    private static void removeProbe(ServerLevel level, BlockPos pos) {
        ContentField field = ContentField.get(level);
        field.put(pos, ContentCell.EMPTY);
        LiquidCellArchive.remove(level, pos);
        LiquidCellIndex.remove(level, pos);
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        field.put(pos, ContentCell.EMPTY);
        LiquidCellArchive.remove(level, pos);
        LiquidCellIndex.remove(level, pos);
    }

    private static void removeGasAt(GasGrid grid, BlockPos pos, GasSubstance substance) {
        grid.absorb(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 1.0,
                substance.formula(), 1000.0);
    }

    @GameTest(template = "empty", timeoutTicks = 400, batch = "serial_h1_drop_chunk_lifecycle_empty_side")
    public static void x15_16EmptySideRealUnloadReload(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        String tag = "x15_16_empty_side";
        BlockPos left = new BlockPos(32783, 5, 32768);
        BlockPos right = left.east();
        ChunkPos leftChunk = new ChunkPos(left);
        ChunkPos rightChunk = new ChunkPos(right);
        if (!check(helper, (left.getX() & 15) == 15 && (right.getX() & 15) == 0
                && leftChunk.x == 2048 && rightChunk.x == 2049, "not the x=15/16 chunk boundary")) {
            return;
        }
        clearFieldArea(level, new BlockPos(32760, 0, 32750), new BlockPos(32800, 20, 32780));
        clearProbe(level, left);
        clearProbe(level, right);
        level.setBlockAndUpdate(left.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(right.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(left, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(right, Blocks.AIR.defaultBlockState());
        CompositionData species = species(table, new ElementCount(0, 2));
        double ambient = LiquidFieldManager.ambient(level, left);
        ContentCell expected = new ContentCell(0.5, Map.of(species, 1.0), ambient);
        placeLiquid(level, left, expected);
        if (!check(helper, level.getBlockEntity(left) instanceof SubstanceLiquidBlockEntity,
                "left liquid block entity missing")) {
            return;
        }
        SubstanceLiquidBlockEntity holder = (SubstanceLiquidBlockEntity) level.getBlockEntity(left);
        if (!check(helper, expected.equals(holder.cell()),
                "placed cell mismatch: " + holder.cell())) {
            return;
        }
        int expectedLevel = LiquidVolume.toLevel(expected.volume());
        level.setBlock(left, level.getBlockState(left).setValue(LiquidBlock.LEVEL, 0), 2);
        if (!check(helper, level.getBlockState(left).getValue(LiquidBlock.LEVEL) == 0,
                "failed to stage stale block level")) {
            return;
        }
        double expectedHeat = HeatCapacity.of(table, expected) * expected.temperature();
        if (!check(helper, Math.abs(LiquidCellArchive.heatAt(level, left) - expectedHeat) <= 1.0e-6,
                "archive heat mismatch before unload: " + LiquidCellArchive.heatAt(level, left)
                        + " expected " + expectedHeat)) {
            return;
        }
        long expectedGeneration = generation(holder, level);
        long expectedRevision = revision(holder, level);
        List<Probe> probes = List.of(new Probe("x15_left", left), new Probe("x16_right", right));
        record(tag, "fixture expectedVolume=" + fmt(expected.volume())
                + " expectedTemperature=" + fmt(expected.temperature())
                + " expectedMoles=" + cellMoles(expected)
                + " expectedHeat=" + fmt(expectedHeat)
                + " expectedLevel=" + expectedLevel
                + " expectedGeneration=" + expectedGeneration
                + " expectedRevision=" + expectedRevision
                + " gameTime=" + level.getGameTime());
        recordState(level, tag, "before_save", probes);
        level.getChunkSource().save(true);
        level.getChunkSource().tick(() -> true, true);
        helper.runAfterDelay(UNLOAD_DELAY, () -> {
            boolean leftLoaded = level.getChunkSource().getChunkNow(leftChunk.x, leftChunk.z) != null;
            boolean rightLoaded = level.getChunkSource().getChunkNow(rightChunk.x, rightChunk.z) != null;
            if (!check(helper, !leftLoaded && !rightLoaded,
                    "chunks did not unload leftLoaded=" + leftLoaded + " rightLoaded=" + rightLoaded)) {
                return;
            }
            record(tag, "unloaded gameTime=" + level.getGameTime()
                    + " hasChunkLeft=" + level.getChunkSource().hasChunk(leftChunk.x, leftChunk.z)
                    + " hasChunkRight=" + level.getChunkSource().hasChunk(rightChunk.x, rightChunk.z));
            recordState(level, tag, "unloaded", probes);
            if (!check(helper, Math.abs(LiquidCellArchive.heatAt(level, left) - expectedHeat) <= 1.0e-6,
                    "unloaded archive entry mismatch: " + LiquidCellArchive.heatAt(level, left))) {
                return;
            }
            level.getChunkAt(right);
            recordState(level, tag, "reload_right_first", probes);
            if (!check(helper, level.getChunkSource().getChunkNow(rightChunk.x, rightChunk.z) != null
                    && level.getChunkSource().getChunkNow(leftChunk.x, leftChunk.z) == null,
                    "reverse load order loaded the wrong chunks")) {
                return;
            }
            level.getChunkAt(left);
            recordState(level, tag, "reload_left_second_before_wake", probes);
            if (!check(helper, level.getBlockEntity(left) instanceof SubstanceLiquidBlockEntity,
                    "left liquid block entity missing after reload")) {
                return;
            }
            SubstanceLiquidBlockEntity reloaded = (SubstanceLiquidBlockEntity) level.getBlockEntity(left);
            if (!check(helper, expected.equals(reloaded.cell()),
                    "reloaded cell changed expected=" + expected + " actual=" + reloaded.cell())) {
                return;
            }
            if (!check(helper, level.getBlockState(left).getValue(LiquidBlock.LEVEL) == 0,
                    "stale block level was not persisted until wake: "
                            + level.getBlockState(left).getValue(LiquidBlock.LEVEL))) {
                return;
            }
            if (!check(helper, level.getBlockState(right).isAir()
                    && ContentField.get(level).cell(right).empty()
                    && LiquidCellArchive.heatAt(level, right) == 0.0,
                    "empty side gained liquid across unload")) {
                return;
            }
            if (!check(helper, generation(reloaded, level) == expectedGeneration
                    && revision(reloaded, level) == expectedRevision,
                    "generation/revision changed on reload: gen=" + generation(reloaded, level)
                            + " rev=" + revision(reloaded, level))) {
                return;
            }
            helper.runAfterDelay(WAKE_DELAY, () -> {
                recordState(level, tag, "after_auto_wake_persisted", probes);
                if (!check(helper, level.getBlockState(left).getValue(LiquidBlock.LEVEL) == expectedLevel,
                        "auto wake did not repair block level: "
                                + level.getBlockState(left).getValue(LiquidBlock.LEVEL))) {
                    return;
                }
                recordState(level, tag, "after_auto_wake_verified", probes);
                if (!check(helper, expected.equals(reloaded.cell()),
                        "auto wake changed block cell: " + reloaded.cell())) {
                    return;
                }
                if (!check(helper, Math.abs(LiquidCellArchive.heatAt(level, left) - expectedHeat) <= 1.0e-6,
                        "auto wake changed archive heat: " + LiquidCellArchive.heatAt(level, left))) {
                    return;
                }
                if (!check(helper, generation(reloaded, level) == expectedGeneration
                        && revision(reloaded, level) == expectedRevision,
                        "auto wake changed generation/revision: gen=" + generation(reloaded, level)
                                + " rev=" + revision(reloaded, level))) {
                    return;
                }
                for (int round = 2; round <= 3; round++) {
                    LiquidCellIndex.loaded(level, left);
                    LiquidFieldTicker.tick(level);
                    recordState(level, tag, "after_repeat_wake_" + round, probes);
                    if (!check(helper, expected.equals(reloaded.cell())
                                    && level.getBlockState(left).getValue(LiquidBlock.LEVEL) == expectedLevel
                                    && Math.abs(LiquidCellArchive.heatAt(level, left) - expectedHeat) <= 1.0e-6
                                    && generation(reloaded, level) == expectedGeneration
                                    && revision(reloaded, level) == expectedRevision,
                            "repeat wake changed liquid state at round " + round)) {
                        return;
                    }
                }
                record(tag, "wake_counts auto_wait_ticks=" + WAKE_DELAY
                        + " repeated_manual_wakes=2 total_server_ticks_after_reload=" + WAKE_DELAY);
                removeProbe(level, left);
                level.setBlockAndUpdate(left.below(), Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(right.below(), Blocks.AIR.defaultBlockState());
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 400, batch = "serial_h1_drop_chunk_lifecycle_both_sides")
    public static void minus1_0BothSidesRealUnloadReload(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        String tag = "minus1_0_both_sides";
        BlockPos left = new BlockPos(-47985, 5, 32768);
        BlockPos right = left.east();
        ChunkPos leftChunk = new ChunkPos(left);
        ChunkPos rightChunk = new ChunkPos(right);
        if (!check(helper, (left.getX() & 15) == 15 && (right.getX() & 15) == 0
                && left.getX() == leftChunk.x * 16 + 15 && right.getX() == rightChunk.x * 16
                && leftChunk.x == -3000 && rightChunk.x == -2999,
                "not the x=-1/0 chunk boundary")) {
            return;
        }
        clearFieldArea(level, new BlockPos(-48010, 0, 32750), new BlockPos(-47960, 20, 32780));
        clearProbe(level, left);
        clearProbe(level, right);
        level.setBlockAndUpdate(left.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(right.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(left, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(right, Blocks.AIR.defaultBlockState());
        CompositionData first = species(table, new ElementCount(0, 2));
        CompositionData second = species(table, new ElementCount(1, 2));
        double ambient = LiquidFieldManager.ambient(level, left);
        Map<CompositionData, Double> mixture = new LinkedHashMap<>();
        mixture.put(first, 0.75);
        mixture.put(second, 0.75);
        ContentCell expected = new ContentCell(0.75, mixture, ambient);
        if (!check(helper, expected.moles().size() == 2,
                "expected two-species cell: " + cellMoles(expected))) {
            return;
        }
        placeLiquid(level, left, expected);
        placeLiquid(level, right, expected);
        if (!check(helper, level.getBlockEntity(left) instanceof SubstanceLiquidBlockEntity
                        && level.getBlockEntity(right) instanceof SubstanceLiquidBlockEntity,
                "liquid block entities missing")) {
            return;
        }
        SubstanceLiquidBlockEntity leftHolder = (SubstanceLiquidBlockEntity) level.getBlockEntity(left);
        SubstanceLiquidBlockEntity rightHolder = (SubstanceLiquidBlockEntity) level.getBlockEntity(right);
        if (!check(helper, expected.equals(leftHolder.cell()) && expected.equals(rightHolder.cell()),
                "placed cells mismatch left=" + leftHolder.cell() + " right=" + rightHolder.cell())) {
            return;
        }
        int expectedLevel = LiquidVolume.toLevel(expected.volume());
        double cellHeat = HeatCapacity.of(table, expected) * expected.temperature();
        double expectedTotalHeat = cellHeat * 2.0;
        long leftGeneration = generation(leftHolder, level);
        long leftRevision = revision(leftHolder, level);
        long rightGeneration = generation(rightHolder, level);
        long rightRevision = revision(rightHolder, level);
        List<Probe> probes = List.of(new Probe("xMinus1_left", left), new Probe("x0_right", right));
        record(tag, "fixture expectedVolume=" + fmt(expected.volume())
                + " expectedTemperature=" + fmt(expected.temperature())
                + " expectedMoles=" + cellMoles(expected)
                + " cellHeat=" + fmt(cellHeat)
                + " totalHeat=" + fmt(expectedTotalHeat)
                + " expectedLevel=" + expectedLevel
                + " leftGeneration=" + leftGeneration + " leftRevision=" + leftRevision
                + " rightGeneration=" + rightGeneration + " rightRevision=" + rightRevision
                + " gameTime=" + level.getGameTime());
        recordState(level, tag, "before_save", probes);
        level.getChunkSource().save(true);
        level.getChunkSource().tick(() -> true, true);
        helper.runAfterDelay(UNLOAD_DELAY, () -> {
            boolean leftLoaded = level.getChunkSource().getChunkNow(leftChunk.x, leftChunk.z) != null;
            boolean rightLoaded = level.getChunkSource().getChunkNow(rightChunk.x, rightChunk.z) != null;
            if (!check(helper, !leftLoaded && !rightLoaded,
                    "chunks did not unload leftLoaded=" + leftLoaded + " rightLoaded=" + rightLoaded)) {
                return;
            }
            record(tag, "unloaded gameTime=" + level.getGameTime()
                    + " hasChunkLeft=" + level.getChunkSource().hasChunk(leftChunk.x, leftChunk.z)
                    + " hasChunkRight=" + level.getChunkSource().hasChunk(rightChunk.x, rightChunk.z));
            recordState(level, tag, "unloaded", probes);
            if (!check(helper, Math.abs(LiquidCellArchive.heatAt(level, left) - cellHeat) <= 1.0e-6
                            && Math.abs(LiquidCellArchive.heatAt(level, right) - cellHeat) <= 1.0e-6,
                    "unloaded archive entries mismatch left=" + LiquidCellArchive.heatAt(level, left)
                            + " right=" + LiquidCellArchive.heatAt(level, right))) {
                return;
            }
            level.getChunkAt(right);
            recordState(level, tag, "reload_right_first", probes);
            if (!check(helper, level.getChunkSource().getChunkNow(rightChunk.x, rightChunk.z) != null
                    && level.getChunkSource().getChunkNow(leftChunk.x, leftChunk.z) == null,
                    "reverse load order loaded the wrong chunks")) {
                return;
            }
            level.getChunkAt(left);
            recordState(level, tag, "reload_left_second_before_wake", probes);
            if (!check(helper, level.getBlockEntity(left) instanceof SubstanceLiquidBlockEntity
                            && level.getBlockEntity(right) instanceof SubstanceLiquidBlockEntity,
                    "block entities missing after reload")) {
                return;
            }
            SubstanceLiquidBlockEntity reloadedLeft = (SubstanceLiquidBlockEntity) level.getBlockEntity(left);
            SubstanceLiquidBlockEntity reloadedRight = (SubstanceLiquidBlockEntity) level.getBlockEntity(right);
            if (!check(helper, expected.equals(reloadedLeft.cell()) && expected.equals(reloadedRight.cell()),
                    "reloaded cells changed left=" + reloadedLeft.cell() + " right=" + reloadedRight.cell())) {
                return;
            }
            if (!check(helper, level.getBlockState(left).getValue(LiquidBlock.LEVEL) == expectedLevel
                            && level.getBlockState(right).getValue(LiquidBlock.LEVEL) == expectedLevel,
                    "reloaded levels mismatch left=" + level.getBlockState(left).getValue(LiquidBlock.LEVEL)
                            + " right=" + level.getBlockState(right).getValue(LiquidBlock.LEVEL))) {
                return;
            }
            if (!check(helper, generation(reloadedLeft, level) == leftGeneration
                            && revision(reloadedLeft, level) == leftRevision
                            && generation(reloadedRight, level) == rightGeneration
                            && revision(reloadedRight, level) == rightRevision,
                    "generation/revision changed on reload")) {
                return;
            }
            helper.runAfterDelay(WAKE_DELAY, () -> {
                recordState(level, tag, "after_auto_wake_persisted", probes);
                if (!check(helper, expected.equals(reloadedLeft.cell()) && expected.equals(reloadedRight.cell())
                                && level.getBlockState(left).getValue(LiquidBlock.LEVEL) == expectedLevel
                                && level.getBlockState(right).getValue(LiquidBlock.LEVEL) == expectedLevel
                                && Math.abs(LiquidCellArchive.heatAt(level, left) - cellHeat) <= 1.0e-6
                                && Math.abs(LiquidCellArchive.heatAt(level, right) - cellHeat) <= 1.0e-6,
                        "auto wake changed two-sided cells or heat")) {
                    return;
                }
                recordState(level, tag, "after_auto_wake_verified", probes);
                for (int round = 2; round <= 3; round++) {
                    LiquidCellIndex.loaded(level, left);
                    LiquidCellIndex.loaded(level, right);
                    LiquidFieldTicker.tick(level);
                    recordState(level, tag, "after_repeat_wake_" + round, probes);
                    if (!check(helper, expected.equals(reloadedLeft.cell())
                                    && expected.equals(reloadedRight.cell())
                                    && level.getBlockState(left).getValue(LiquidBlock.LEVEL) == expectedLevel
                                    && level.getBlockState(right).getValue(LiquidBlock.LEVEL) == expectedLevel
                                    && Math.abs(LiquidCellArchive.heatAt(level, left) - cellHeat) <= 1.0e-6
                                    && Math.abs(LiquidCellArchive.heatAt(level, right) - cellHeat) <= 1.0e-6
                                    && generation(reloadedLeft, level) == leftGeneration
                                    && revision(reloadedLeft, level) == leftRevision
                                    && generation(reloadedRight, level) == rightGeneration
                                    && revision(reloadedRight, level) == rightRevision,
                            "repeat wake changed two-sided state at round " + round)) {
                        return;
                    }
                }
                record(tag, "wake_counts auto_wait_ticks=" + WAKE_DELAY
                        + " repeated_manual_wakes=2 total_server_ticks_after_reload=" + WAKE_DELAY);
                removeProbe(level, left);
                removeProbe(level, right);
                level.setBlockAndUpdate(left.below(), Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(right.below(), Blocks.AIR.defaultBlockState());
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 400, batch = "serial_h1_drop_chunk_lifecycle_field_gas")
    public static void x15_16FieldAndGasCoexistRealUnloadReload(GameTestHelper helper) {
        long phase = helper.getLevel().getGameTime() % 20L;
        if (phase == 0L || phase > 11L) {
            helper.runAfterDelay(phase == 0L ? 1L : 20L - phase + 1L,
                    () -> x15_16FieldAndGasCoexistRealUnloadReload(helper));
            return;
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        String tag = "x15_16_field_gas";
        BlockPos fieldPos = new BlockPos(32815, 6, 32810);
        BlockPos gasLeftPos = new BlockPos(32815, 8, 32800);
        BlockPos gasRightPos = new BlockPos(32816, 8, 32800);
        ChunkPos leftChunk = new ChunkPos(fieldPos);
        ChunkPos gasLeftChunk = new ChunkPos(gasLeftPos);
        ChunkPos rightChunk = new ChunkPos(gasRightPos);
        if (!check(helper, (fieldPos.getX() & 15) == 15 && (gasRightPos.getX() & 15) == 0
                && leftChunk.x == 2050 && gasLeftChunk.x == 2050 && rightChunk.x == 2051,
                "not the x=15/16 chunk boundary")) {
            return;
        }
        var seal = Blocks.BARRIER;
        BlockPos areaMin = new BlockPos(32780, 0, 32770);
        BlockPos areaMax = new BlockPos(32850, 20, 32830);
        clearFieldArea(level, areaMin, areaMax);
        clearGasArea(level, FieldManager.state(level).gasGrid(), areaMin, areaMax);
        clearProbe(level, fieldPos);
        clearProbe(level, gasLeftPos);
        clearProbe(level, gasRightPos);
        List<BlockPos> cleanup = new ArrayList<>();
        level.setBlockAndUpdate(fieldPos, Blocks.AIR.defaultBlockState());
        for (Direction direction : Direction.values()) {
            BlockPos wall = fieldPos.relative(direction);
            cleanup.add(wall);
            level.setBlockAndUpdate(wall, seal.defaultBlockState());
        }
        List<BlockPos> gasCells = List.of(gasLeftPos, gasRightPos);
        for (BlockPos cell : gasCells) {
            level.setBlockAndUpdate(cell, Blocks.AIR.defaultBlockState());
            for (Direction direction : Direction.values()) {
                BlockPos wall = cell.relative(direction);
                if (gasCells.contains(wall)) {
                    continue;
                }
                cleanup.add(wall);
                level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
            }
        }
        level.getChunkAt(fieldPos);
        level.getChunkAt(gasRightPos);
        CompositionData fieldSpecies = new CompositionData("P7L3",
                List.of(new ElementCount(0, 1, 7), new ElementCount(1, 1, 3)));
        ContentCell fieldExpected = new ContentCell(0.25, Map.of(fieldSpecies, 0.5),
                LiquidFieldManager.ambient(level, fieldPos));
        ContentField field = ContentField.get(level);
        field.put(fieldPos, fieldExpected);
        GasSubstance gasLeft = GasSubstance.of(table, List.of(new ElementCount(0, 2)));
        GasSubstance gasRight = GasSubstance.of(table, List.of(new ElementCount(1, 1)));
        GasGrid grid = FieldManager.state(level).gasGrid();
        double leftAmount = 0.5;
        double rightAmount = 0.25;
        if (!check(helper, grid.inject(gasLeft, gasLeftPos.getX() + 0.5, gasLeftPos.getY() + 0.5,
                        gasLeftPos.getZ() + 0.5, leftAmount, 310.0),
                "left gas injection failed")) {
            return;
        }
        if (!check(helper, grid.inject(gasRight, gasRightPos.getX() + 0.5, gasRightPos.getY() + 0.5,
                        gasRightPos.getZ() + 0.5, rightAmount, 330.0),
                "right gas injection failed")) {
            return;
        }
        double expectedGasMoles = leftAmount + rightAmount;
        if (!check(helper, gasNodes(grid, gasCells, false).size() == 2
                        && Math.abs(gasTotalMoles(grid, gasCells) - expectedGasMoles) <= 1.0e-9,
                "initial gas inventory mismatch: " + gasSnapshot(grid, "initial", gasCells))) {
            return;
        }
        double fieldHeat = HeatCapacity.of(table, fieldExpected) * fieldExpected.temperature();
        List<Probe> probes = List.of(new Probe("x15_field", fieldPos),
                new Probe("x15_gas", gasLeftPos), new Probe("x16_gas", gasRightPos));
        record(tag, "fixture seal=" + seal
                + " barrierCapacity=" + ContentCapacity.of(level, fieldPos.relative(Direction.UP))
                + " barrierSolid=" + level.getBlockState(fieldPos.relative(Direction.UP))
                        .isSolidRender(level, fieldPos.relative(Direction.UP))
                + " fieldVolume=" + fmt(fieldExpected.volume())
                + " fieldTemperature=" + fmt(fieldExpected.temperature())
                + " fieldMoles=" + cellMoles(fieldExpected)
                + " fieldHeat=" + fmt(fieldHeat)
                + " gasMoles=" + fmt(expectedGasMoles)
                + " gameTime=" + level.getGameTime());
        field.refreshIrrigation(level);
        record(tag, "setup irrigationTicket=" + FarmlandWaterManager.hasBlockWaterTicket(level, fieldPos));
        record(tag, "before_save " + gasSnapshot(grid, "before_save", gasCells));
        recordState(level, tag, "before_save", probes);
        level.getChunkSource().save(true);
        level.getChunkSource().tick(() -> true, true);
        helper.runAfterDelay(UNLOAD_DELAY, () -> {
            boolean leftLoaded = level.getChunkSource().getChunkNow(leftChunk.x, leftChunk.z) != null;
            boolean gasLeftLoaded = level.getChunkSource().getChunkNow(gasLeftChunk.x, gasLeftChunk.z) != null;
            boolean rightLoaded = level.getChunkSource().getChunkNow(rightChunk.x, rightChunk.z) != null;
            if (!check(helper, !leftLoaded && !gasLeftLoaded && !rightLoaded,
                    "chunks did not unload leftLoaded=" + leftLoaded + " gasLeftLoaded=" + gasLeftLoaded
                            + " rightLoaded=" + rightLoaded + " ticketLeft="
                            + FarmlandWaterManager.hasBlockWaterTicket(level, fieldPos)
                            + " forcedLeft=" + level.getForcedChunks().contains(leftChunk.toLong())
                            + " fieldCell=" + field.cell(fieldPos))) {
                return;
            }
            record(tag, "unloaded gameTime=" + level.getGameTime()
                    + " hasChunkLeft=" + level.getChunkSource().hasChunk(leftChunk.x, leftChunk.z)
                    + " hasChunkGasLeft=" + level.getChunkSource().hasChunk(gasLeftChunk.x, gasLeftChunk.z)
                    + " hasChunkRight=" + level.getChunkSource().hasChunk(rightChunk.x, rightChunk.z));
            grid.refreshAvailability((x, y, z) ->
                    level.getChunkSource().getChunkNow(x >> 4, z >> 4) == null);
            record(tag, "unloaded_paused " + gasSnapshot(grid, "unloaded_paused", gasCells));
            recordState(level, tag, "unloaded_paused", probes);
            if (!check(helper, gasNodes(grid, gasCells, true).isEmpty()
                            && gasNodes(grid, gasCells, false).size() == 2
                            && Math.abs(gasTotalMoles(grid, gasCells) - expectedGasMoles) <= 1.0e-9,
                    "paused gas inventory mismatch: " + gasSnapshot(grid, "unloaded_paused", gasCells))) {
                return;
            }
            for (Direction direction : Direction.values()) {
                if (!ContentField.get(level).cell(fieldPos.relative(direction)).empty()) {
                    helper.fail("field cell leaked into seal block at " + direction);
                    return;
                }
            }
            String pausedExact = gasInventoryExact(grid, gasCells);
            if (!check(helper, fieldExpected.equals(field.cell(fieldPos))
                            && field.cell(gasLeftPos).empty() && field.cell(gasRightPos).empty()
                            && Math.abs(HeatCapacity.of(table, field.cell(fieldPos))
                            * field.cell(fieldPos).temperature() - fieldHeat) <= 1.0e-6,
                    "unloaded field cell changed: " + field.cell(fieldPos))) {
                return;
            }
            level.getChunkAt(gasRightPos);
            grid.refreshAvailability((x, y, z) ->
                    level.getChunkSource().getChunkNow(x >> 4, z >> 4) == null);
            record(tag, "right_first_active_paused " + gasSnapshot(grid, "right_first_active_paused", gasCells));
            recordState(level, tag, "right_first_active_paused", probes);
            if (!check(helper, gasNodes(grid, gasCells, true).size() == 1
                            && gasNodes(grid, gasCells, true).getFirst().x() == gasRightPos.getX()
                            && gasNodes(grid, gasCells, false).size() == 2
                            && fieldExpected.equals(field.cell(fieldPos))
                            && level.getChunkSource().getChunkNow(leftChunk.x, leftChunk.z) == null
                            && Math.abs(gasTotalMoles(grid, gasCells) - expectedGasMoles) <= 1.0e-9,
                    "right-first activation mismatch: " + gasSnapshot(grid, "right_first_active_paused", gasCells))) {
                return;
            }
            level.getChunkAt(fieldPos);
            grid.refreshAvailability((x, y, z) ->
                    level.getChunkSource().getChunkNow(x >> 4, z >> 4) == null);
            record(tag, "left_second_both_active " + gasSnapshot(grid, "left_second_both_active", gasCells));
            recordState(level, tag, "left_second_both_active", probes);
            if (!check(helper, gasNodes(grid, gasCells, true).size() == 2
                            && gasNodes(grid, gasCells, false).size() == 2
                            && fieldExpected.equals(field.cell(fieldPos))
                            && pausedExact.equals(gasInventoryExact(grid, gasCells))
                            && Math.abs(gasTotalMoles(grid, gasCells) - expectedGasMoles) <= 1.0e-9,
                    "both-active restoration mismatch: " + gasSnapshot(grid, "left_second_both_active", gasCells))) {
                return;
            }
            double gasHeatBefore = HeatLedger.report(level).gas();
            for (int round = 1; round <= 3; round++) {
                LiquidFieldTicker.tick(level);
                record(tag, "after_tick_round_" + round + " "
                        + gasSnapshot(grid, "tick_" + round, gasCells));
                recordState(level, tag, "after_tick_round_" + round, probes);
                if (!check(helper, fieldExpected.equals(field.cell(fieldPos))
                                && field.cell(gasLeftPos).empty() && field.cell(gasRightPos).empty()
                                && gasNodes(grid, gasCells, true).size() == 2
                                && gasNodes(grid, gasCells, false).size() == 2
                                && pausedExact.equals(gasInventoryExact(grid, gasCells))
                                && Math.abs(HeatLedger.report(level).gas() - gasHeatBefore) <= 1.0e-6,
                        "repeated tick changed field/gas state at round " + round)) {
                    return;
                }
            }
            record(tag, "repeated_ticks=3 pausedInventoryEqualsActive="
                    + pausedExact.equals(gasInventoryExact(grid, gasCells)));
            field.put(fieldPos, ContentCell.EMPTY);
            LiquidCellArchive.remove(level, fieldPos);
            LiquidCellIndex.remove(level, fieldPos);
            removeGasAt(grid, gasLeftPos, gasLeft);
            removeGasAt(grid, gasRightPos, gasRight);
            for (BlockPos wall : cleanup) {
                level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
            }
            level.setBlockAndUpdate(fieldPos, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(gasLeftPos, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(gasRightPos, Blocks.AIR.defaultBlockState());
            helper.succeed();
        });
    }
}
