package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.content.ModFluids;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.agsl.elesora.substance.element.isotope.IsotopeParameters;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class LiquidJointSettlementGameTests {
    private static final BlockPos CENTER = new BlockPos(1, 1, 1);
    private static final double EPSILON = 1.0e-9;

    private LiquidJointSettlementGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_liquid_jointSettlementFromEachSide")
    public static void jointReservoirSettlementFromEachSideMatchesPerCell(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        var s0 = species(0, 0, 2, "left");
        var s1 = species(1, 3, 1, "middle");
        var s2 = species(0, 7, 3, "right");
        List<ContentCell> initial = List.of(
                new ContentCell(1.0, Map.of(s0, 2.0), 310.0),
                new ContentCell(0.25, Map.of(s1, 0.5), 365.0),
                new ContentCell(0.75, Map.of(s2, 1.5), 420.0));
        TreeSet<BlockPos> cleanup = new TreeSet<>();
        List<List<SubstanceLiquidBlockEntity>> rows = new ArrayList<>();
        List<int[]> starts = List.of(new int[]{0}, new int[]{1}, new int[]{2});
        try {
            for (int row = 0; row < starts.size(); row++) {
                BlockPos origin = helper.absolutePos(CENTER).offset(0, 0, (row - 1) * 4);
                List<SubstanceLiquidBlockEntity> holders = new ArrayList<>();
                for (int column = -1; column <= 1; column++) {
                    BlockPos pos = origin.offset(column, 0, 0);
                    cleanup.add(pos);
                    cleanup.add(pos.below());
                    holders.add(placeCell(level, pos, initial.get(column + 1)));
                }
                int start = starts.get(row)[0];
                double heatBefore = totalHeat(table, holders);
                Map<CompositionData, Double> molesBefore = totalMoles(holders);
                double volumeBefore = totalVolume(holders);
                boolean settled = holders.get(start).levelNetwork(level);
                boolean repeated = holders.get((start + 1) % 3).levelNetwork(level)
                        || holders.get((start + 2) % 3).levelNetwork(level);
                if (!settled || repeated) {
                    helper.fail("start=" + start + " settled=" + settled + " repeated=" + repeated);
                    return;
                }
                String error = conservationError("start=" + start, table, holders,
                        volumeBefore, molesBefore, heatBefore);
                if (error != null) {
                    helper.fail(error);
                    return;
                }
                for (int index = 0; index < holders.size(); index++) {
                    evidence("start=" + start, index, initial.get(index), holders.get(index).cell());
                }
                rows.add(holders);
            }
            for (int index = 0; index < 3; index++) {
                ContentCell baseline = rows.getFirst().get(index).cell();
                for (int row = 1; row < rows.size(); row++) {
                    ContentCell candidate = rows.get(row).get(index).cell();
                    String error = cellDifference("row=" + row + " cell=" + index, baseline, candidate);
                    if (error != null) {
                        helper.fail(error);
                        return;
                    }
                }
            }
            double baselineHeat = totalHeat(table, rows.getFirst());
            ContentCell center = rows.getFirst().get(1).cell();
            if (Math.abs(center.volume() - 0.25) < EPSILON || center.moles().size() < 2) {
                helper.fail("center did not mix neighbours: " + center);
                return;
            }
            for (int row = 1; row < rows.size(); row++) {
                double heat = totalHeat(table, rows.get(row));
                if (Math.abs(heat - baselineHeat) > 1.0e-7) {
                    helper.fail("start-dependent heat at row=" + row + ": " + baselineHeat + " vs " + heat);
                    return;
                }
            }
            System.out.println("[H1-P0-1] starts rows=" + rows.size() + " perCellMatch=true baselineHeat="
                    + baselineHeat);
        } finally {
            cleanup(level, cleanup);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_liquid_crossConfluence")
    public static void crossConfluenceConservesVolumeSpeciesAndHeat(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos center = helper.absolutePos(CENTER);
        var centerSpecies = species(1, 2, 2, "center");
        var eastSpecies = species(0, 0, 2, "east");
        var westSpecies = species(1, 5, 3, "west");
        var northSpecies = species(0, 1, 2, "north");
        var southSpecies = species(0, 0, 2, "south");
        List<BlockPos> positions = List.of(center, center.east(), center.west(),
                center.north(), center.south());
        List<ContentCell> cells = List.of(
                new ContentCell(0.25, Map.of(centerSpecies, 0.5), 360.0),
                new ContentCell(1.0, Map.of(eastSpecies, 2.0), 300.0),
                new ContentCell(0.75, Map.of(westSpecies, 1.5), 420.0),
                new ContentCell(0.5, Map.of(northSpecies, 1.0), 480.0),
                new ContentCell(0.375, Map.of(southSpecies, 0.75), 330.0));
        TreeSet<BlockPos> cleanup = new TreeSet<>();
        try {
            List<SubstanceLiquidBlockEntity> holders = new ArrayList<>();
            for (int index = 0; index < positions.size(); index++) {
                cleanup.add(positions.get(index));
                cleanup.add(positions.get(index).below());
                holders.add(placeCell(level, positions.get(index), cells.get(index)));
            }
            double heatBefore = totalHeat(table, holders);
            Map<CompositionData, Double> molesBefore = totalMoles(holders);
            double volumeBefore = totalVolume(holders);
            if (!holders.getFirst().levelNetwork(level)) {
                helper.fail("cross confluence did not settle");
                return;
            }
            String error = conservationError("cross", table, holders, volumeBefore, molesBefore, heatBefore);
            if (error != null) {
                helper.fail(error);
                return;
            }
            SubstanceLiquidBlockEntity centerHolder = holders.getFirst();
            ContentCell afterCenter = centerHolder.cell();
            for (int index = 1; index < holders.size(); index++) {
                if (!(holders.get(index).cell().volume() < cells.get(index).volume() - EPSILON)) {
                    helper.fail("arm " + index + " did not donate: " + holders.get(index).cell());
                    return;
                }
            }
            if (!(afterCenter.volume() > cells.getFirst().volume() + EPSILON)
                    || afterCenter.moles().size() < 4) {
                helper.fail("center did not collect all arms: " + afterCenter);
                return;
            }
            for (int index = 0; index < positions.size(); index++) {
                evidence("cross", index, cells.get(index), holders.get(index).cell());
            }
            System.out.println("[H1-P0-1] cross center=" + describe(afterCenter) + " totalHeatBefore="
                    + heatBefore + " totalHeatAfter=" + totalHeat(table, holders)
                    + " volume=" + totalVolume(holders) + " moles=" + totalMoles(holders));
        } finally {
            cleanup(level, cleanup);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_liquid_slopeWithFullCell")
    public static void asymmetricSlopeWithFullCellConservesPerCell(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos start = helper.absolutePos(CENTER);
        var s0 = species(0, 0, 2, "slope0");
        var s1 = species(1, 3, 1, "slope1");
        var s2 = species(0, 5, 2, "slope2");
        List<ContentCell> initial = List.of(
                new ContentCell(1.0, Map.of(s0, 2.0), 300.0),
                new ContentCell(0.7, Map.of(s1, 1.4), 410.0),
                new ContentCell(0.3, Map.of(s2, 0.9), 520.0),
                ContentCell.EMPTY);
        List<BlockPos> positions = List.of(start, start.east(1), start.east(2), start.east(3));
        TreeSet<BlockPos> cleanup = new TreeSet<>();
        try {
            List<SubstanceLiquidBlockEntity> holders = new ArrayList<>();
            for (int index = 0; index < positions.size(); index++) {
                cleanup.add(positions.get(index));
                cleanup.add(positions.get(index).below());
                holders.add(placeCell(level, positions.get(index), initial.get(index)));
            }
            double heatBefore = totalHeat(table, holders);
            Map<CompositionData, Double> molesBefore = totalMoles(holders);
            double volumeBefore = totalVolume(holders);
            if (!holders.get(1).levelNetwork(level)) {
                helper.fail("slope did not settle from middle");
                return;
            }
            if (holders.get(2).levelNetwork(level) || holders.getFirst().levelNetwork(level)) {
                helper.fail("repeated settlement ran again in the same tick");
                return;
            }
            if (initial.getFirst().volume() != LiquidVolume.FULL) {
                helper.fail("slope setup lost the exactly full cell");
                return;
            }
            String error = conservationError("slope", table, holders, volumeBefore, molesBefore, heatBefore);
            if (error != null) {
                helper.fail(error);
                return;
            }
            double[] expected = {0.85, 0.65, 0.35, 0.15};
            for (int index = 0; index < expected.length; index++) {
                if (holders.get(index).cell().volume() > LiquidVolume.FULL + EPSILON) {
                    helper.fail("slope cell exceeded full capacity: " + holders.get(index).cell());
                    return;
                }
                if (Math.abs(holders.get(index).cell().volume() - expected[index]) > 1.0e-12) {
                    helper.fail("slope volume " + index + " expected=" + expected[index]
                            + " actual=" + holders.get(index).cell());
                    return;
                }
                evidence("slope", index, initial.get(index), holders.get(index).cell());
            }
            ContentCell end = holders.get(3).cell();
            if (end.moles().size() != 1 || !end.moles().containsKey(s2)
                    || end.moles().getOrDefault(s0, 0.0) != 0.0
                    || end.moles().getOrDefault(s1, 0.0) != 0.0
                    || Math.abs(end.temperature() - 520.0) > 1.0e-9) {
                helper.fail("slope tail received forwarded species or wrong temperature: " + end);
                return;
            }
            System.out.println("[H1-P0-1] slope heatBefore=" + heatBefore + " heatAfter="
                    + totalHeat(table, holders) + " volume=" + totalVolume(holders)
                    + " moles=" + totalMoles(holders));
        } finally {
            cleanup(level, cleanup);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_liquid_openBelowSameTick")
    public static void openingBelowAfterSettlementFallsSameTick(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(CENTER);
        var s0 = species(0, 0, 2, "fall0");
        var s1 = species(1, 3, 1, "fall1");
        var s2 = species(0, 6, 2, "fall2");
        List<ContentCell> initial = List.of(
                new ContentCell(1.0, Map.of(s0, 2.0), 320.0),
                new ContentCell(0.25, Map.of(s1, 0.5), 380.0),
                new ContentCell(0.75, Map.of(s2, 1.5), 440.0));
        List<BlockPos> positions = List.of(origin.west(), origin, origin.east());
        TreeSet<BlockPos> cleanup = new TreeSet<>();
        try {
            List<SubstanceLiquidBlockEntity> holders = new ArrayList<>();
            for (int index = 0; index < positions.size(); index++) {
                cleanup.add(positions.get(index));
                cleanup.add(positions.get(index).below());
                holders.add(placeCell(level, positions.get(index), initial.get(index)));
            }
            if (!holders.get(1).levelNetwork(level)) {
                helper.fail("joint settlement before opening failed");
                return;
            }
            SubstanceLiquidBlockEntity opened = holders.getFirst();
            BlockPos openedPos = opened.getBlockPos();
            ContentCell entering = opened.cell();
            double heatBeforeFall = totalHeat(table, holders);
            Map<CompositionData, Double> molesBeforeFall = totalMoles(holders);
            double volumeBeforeFall = totalVolume(holders);
            level.setBlockAndUpdate(openedPos.below(), Blocks.AIR.defaultBlockState());
            level.getFluidState(openedPos).tick(level, openedPos);
            if (!level.getBlockState(openedPos).isAir()) {
                helper.fail("opened cell did not leave its old block: " + level.getBlockState(openedPos));
                return;
            }
            if (!(level.getBlockEntity(openedPos.below()) instanceof SubstanceLiquidBlockEntity fallen)) {
                helper.fail("opened cell did not fall in the same tick");
                return;
            }
            if (Math.abs(fallen.cell().volume() - entering.volume()) > EPSILON
                    || Math.abs(fallen.cell().temperature() - entering.temperature()) > EPSILON
                    || !sameMoles(entering.moles(), fallen.cell().moles())) {
                helper.fail("fallen cell changed contents: before=" + describe(entering)
                        + " after=" + describe(fallen.cell()));
                return;
            }
            List<SubstanceLiquidBlockEntity> afterFall = List.of(fallen, holders.get(1), holders.get(2));
            double heatAfter = HeatCapacity.of(table, fallen.cell()) * fallen.cell().temperature()
                    + HeatCapacity.of(table, holders.get(1).cell()) * holders.get(1).cell().temperature()
                    + HeatCapacity.of(table, holders.get(2).cell()) * holders.get(2).cell().temperature();
            if (Math.abs(totalVolume(afterFall) - volumeBeforeFall) > EPSILON
                    || Math.abs(heatAfter - heatBeforeFall) > 1.0e-6
                    || molesDiffer(molesBeforeFall, totalMoles(afterFall))) {
                helper.fail("fall changed global conservation: volume=" + volumeBeforeFall + "->"
                        + totalVolume(afterFall) + " heat=" + heatBeforeFall + "->" + heatAfter);
                return;
            }
            System.out.println("[H1-P0-1] openBelow opened=" + describe(entering) + " fallen="
                    + describe(fallen.cell()) + " sameTick=true heatBefore=" + heatBeforeFall
                    + " heatAfter=" + heatAfter);
        } finally {
            cleanup(level, cleanup);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_liquid_sameTickArrival")
    public static void sameTickArrivalIsNotForwardedAgain(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos first = helper.absolutePos(CENTER);
        var upstream = species(0, 0, 2, "upstream");
        var middle = species(1, 4, 1, "middle");
        List<BlockPos> positions = List.of(first, first.east(), first.east(2));
        List<ContentCell> initial = List.of(
                new ContentCell(1.0, Map.of(upstream, 2.0), 300.0),
                new ContentCell(0.5, Map.of(middle, 1.0), 500.0),
                ContentCell.EMPTY);
        TreeSet<BlockPos> cleanup = new TreeSet<>();
        try {
            List<SubstanceLiquidBlockEntity> holders = new ArrayList<>();
            for (int index = 0; index < positions.size(); index++) {
                cleanup.add(positions.get(index));
                cleanup.add(positions.get(index).below());
                holders.add(placeCell(level, positions.get(index), initial.get(index)));
            }
            double heatBefore = totalHeat(table, holders);
            Map<CompositionData, Double> molesBefore = totalMoles(holders);
            double volumeBefore = totalVolume(holders);
            if (!holders.getFirst().levelNetwork(level)) {
                helper.fail("same-tick network did not settle");
                return;
            }
            List<SubstanceLiquidBlockEntity> live = holders;
            String error = conservationError("sameTick", table, live, volumeBefore, molesBefore, heatBefore);
            if (error != null) {
                helper.fail(error);
                return;
            }
            ContentCell tail = holders.get(2).cell();
            if (tail.moles().containsKey(upstream) || !tail.moles().containsKey(middle)
                    || Math.abs(tail.temperature() - 500.0) > EPSILON) {
                helper.fail("same-tick arrival was forwarded into tail: " + describe(tail));
                return;
            }
            ContentCell tailBeforeRepeat = holders.get(2).cell();
            ContentCell middleBeforeRepeat = holders.get(1).cell();
            boolean repeated = holders.get(1).levelNetwork(level) || holders.get(2).levelNetwork(level);
            if (repeated || !holders.get(1).cell().equals(middleBeforeRepeat)
                    || !holders.get(2).cell().equals(tailBeforeRepeat)) {
                helper.fail("same tick repeated settlement changed cells");
                return;
            }
            for (int index = 0; index < positions.size(); index++) {
                evidence("sameTick", index, initial.get(index), holders.get(index).cell());
            }
            System.out.println("[H1-P0-2] sameTick tailOnlyMiddleSpecies=true repeated=false");
        } finally {
            cleanup(level, cleanup);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "serial_liquid_rejectedComponentIsolation")
    public static void rejectedComponentDoesNotAffectDistantComponent(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().size() < 2) {
            helper.fail("element table too small");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos rejectedLeft = helper.absolutePos(CENTER);
        BlockPos rejectedRight = rejectedLeft.east();
        BlockPos distantLeft = rejectedLeft.south(4);
        BlockPos distantRight = distantLeft.east();
        var a = species(0, 0, 2, "reject");
        var b = species(1, 3, 1, "distantA");
        var c = species(0, 6, 2, "distantB");
        TreeSet<BlockPos> cleanup = new TreeSet<>();
        try {
            cleanup.add(rejectedLeft);
            cleanup.add(rejectedRight);
            cleanup.add(rejectedLeft.below());
            cleanup.add(rejectedRight.below());
            cleanup.add(distantLeft);
            cleanup.add(distantRight);
            cleanup.add(distantLeft.below());
            cleanup.add(distantRight.below());
            var rejectedDonor = placeCell(level, rejectedLeft,
                    new ContentCell(1.0, Map.of(a, 2.0), 300.0));
            var rejectedTarget = placeCell(level, rejectedRight,
                    new ContentCell(0.5, Map.of(a, 1.0e30), 300.0));
            var distantDonor = placeCell(level, distantLeft,
                    new ContentCell(1.0, Map.of(b, 1.5), 350.0));
            var distantTarget = placeCell(level, distantRight,
                    new ContentCell(0.25, Map.of(c, 0.5), 450.0));
            ContentCell rejectedDonorBefore = rejectedDonor.cell();
            ContentCell rejectedTargetBefore = rejectedTarget.cell();
            double distantHeatBefore = HeatCapacity.of(table, distantDonor.cell()) * distantDonor.cell().temperature()
                    + HeatCapacity.of(table, distantTarget.cell()) * distantTarget.cell().temperature();
            Map<CompositionData, Double> distantMolesBefore = totalMoles(
                    List.of(distantDonor, distantTarget));
            double distantVolumeBefore = distantDonor.cell().volume() + distantTarget.cell().volume();
            if (rejectedDonor.levelNetwork(level)) {
                helper.fail("huge target inventory was not rejected");
                return;
            }
            if (!rejectedDonor.cell().equals(rejectedDonorBefore)
                    || !rejectedTarget.cell().equals(rejectedTargetBefore)) {
                helper.fail("rejected component mutated inventories: donor=" + describe(rejectedDonor.cell())
                        + " target=" + describe(rejectedTarget.cell()));
                return;
            }
            if (!distantDonor.levelNetwork(level)) {
                helper.fail("distant component failed to settle after rejected component");
                return;
            }
            String error = conservationError("distant", table,
                    List.of(distantDonor, distantTarget), distantVolumeBefore, distantMolesBefore,
                    distantHeatBefore);
            if (error != null) {
                helper.fail(error);
                return;
            }
            if (!(distantTarget.cell().volume() > 0.25 + EPSILON)
                    || !distantTarget.cell().moles().containsKey(b)) {
                helper.fail("distant component did not receive: " + describe(distantTarget.cell()));
                return;
            }
            evidence("rejected", 0, rejectedDonorBefore, rejectedDonor.cell());
            evidence("rejected", 1, rejectedTargetBefore, rejectedTarget.cell());
            evidence("distant", 0, new ContentCell(1.0, Map.of(b, 1.5), 350.0), distantDonor.cell());
            evidence("distant", 1, new ContentCell(0.25, Map.of(c, 0.5), 450.0), distantTarget.cell());
            System.out.println("[H1-P0-2] rejectedIsolated=true distantSettled=true distantHeatBefore="
                    + distantHeatBefore);
        } finally {
            cleanup(level, cleanup);
        }
        helper.succeed();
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

    private static void cleanup(ServerLevel level, TreeSet<BlockPos> positions) {
        for (BlockPos pos : positions) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        }
    }

    private static CompositionData species(int element, int variant, int count, String label) {
        int validVariant = Math.floorMod(variant, Math.max(1, IsotopeParameters.get().maxVariants()));
        return new CompositionData("S" + element + "v" + variant + "c" + count + "_" + label,
                List.of(new ElementCount(element, validVariant, count)));
    }

    private static String describe(ContentCell cell) {
        StringBuilder builder = new StringBuilder();
        builder.append("V=").append(cell.volume()).append(" T=").append(cell.temperature()).append(" [");
        boolean first = true;
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            if (!first) {
                builder.append(',');
            }
            first = false;
            builder.append(entry.getKey().formula()).append('#')
                    .append(entry.getKey().canonicalKey()).append('=').append(entry.getValue());
        }
        return builder.append(']').toString();
    }

    private static void evidence(String label, int index, ContentCell before, ContentCell after) {
        System.out.println("[H1-P0-1] " + label + " cell=" + index + " before={" + describe(before)
                + "} after={" + describe(after) + "}");
    }

    private static double totalHeat(ElementTable table, List<SubstanceLiquidBlockEntity> holders) {
        double total = 0.0;
        for (SubstanceLiquidBlockEntity holder : holders) {
            ContentCell cell = holder.cell();
            if (!cell.empty()) {
                total += HeatCapacity.of(table, cell) * cell.temperature();
            }
        }
        return total;
    }

    private static double totalVolume(List<SubstanceLiquidBlockEntity> holders) {
        double total = 0.0;
        for (SubstanceLiquidBlockEntity holder : holders) {
            total += holder.cell().volume();
        }
        return total;
    }

    private static Map<CompositionData, Double> totalMoles(List<SubstanceLiquidBlockEntity> holders) {
        Map<CompositionData, Double> totals = new LinkedHashMap<>();
        for (SubstanceLiquidBlockEntity holder : holders) {
            for (Map.Entry<CompositionData, Double> entry : holder.cell().moles().entrySet()) {
                totals.merge(entry.getKey(), entry.getValue(), Double::sum);
            }
        }
        return totals;
    }

    private static String conservationError(String label, ElementTable table,
                                            List<SubstanceLiquidBlockEntity> holders,
                                            double volumeBefore, Map<CompositionData, Double> molesBefore,
                                            double heatBefore) {
        double volumeAfter = totalVolume(holders);
        if (Math.abs(volumeAfter - volumeBefore) > EPSILON) {
            return label + " volume changed: " + volumeBefore + " -> " + volumeAfter;
        }
        Map<CompositionData, Double> molesAfter = totalMoles(holders);
        if (molesDiffer(molesBefore, molesAfter)) {
            return label + " species moles changed: " + molesBefore + " -> " + molesAfter;
        }
        double heatAfter = totalHeat(table, holders);
        double tolerance = Math.max(1.0e-7, Math.abs(heatBefore) * 1.0e-9);
        if (Math.abs(heatAfter - heatBefore) > tolerance) {
            return label + " heat changed: " + heatBefore + " -> " + heatAfter;
        }
        return null;
    }

    private static boolean molesDiffer(Map<CompositionData, Double> first, Map<CompositionData, Double> second) {
        TreeSet<CompositionData> keys = new TreeSet<>(
                (left, right) -> left.canonicalKey().compareTo(right.canonicalKey()));
        keys.addAll(first.keySet());
        keys.addAll(second.keySet());
        for (CompositionData key : keys) {
            double a = first.getOrDefault(key, 0.0);
            double b = second.getOrDefault(key, 0.0);
            if (Math.abs(a - b) > Math.max(1.0e-12, Math.max(Math.abs(a), Math.abs(b)) * 1.0e-9)) {
                return true;
            }
        }
        return false;
    }

    private static boolean sameMoles(Map<CompositionData, Double> first, Map<CompositionData, Double> second) {
        return !molesDiffer(first, second);
    }

    private static String cellDifference(String label, ContentCell first, ContentCell second) {
        if (Math.abs(first.volume() - second.volume()) > EPSILON) {
            return label + " volume differs: " + first.volume() + " vs " + second.volume();
        }
        if (Math.abs(first.temperature() - second.temperature()) > EPSILON) {
            return label + " temperature differs: " + first.temperature() + " vs " + second.temperature();
        }
        if (molesDiffer(first.moles(), second.moles())) {
            return label + " moles differ: " + describe(first) + " vs " + describe(second);
        }
        return null;
    }
}
