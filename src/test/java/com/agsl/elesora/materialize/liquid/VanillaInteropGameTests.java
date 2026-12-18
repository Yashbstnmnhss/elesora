package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.Config;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.materialize.gas.engine.GasParcel;
import com.agsl.elesora.materialize.gas.engine.GasRules;
import com.agsl.elesora.materialize.gas.engine.GasRulesHolder;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.agsl.elesora.thermo.FreeEnergy;
import com.agsl.elesora.thermo.ThermoHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class VanillaInteropGameTests {
    private static final BlockPos CENTER = new BlockPos(2, 2, 2);
    private static final AtomicInteger CASE_SLOT = new AtomicInteger();

    private VanillaInteropGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void waterloggedViewNeverQuenchesNeighbouringLava(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        CompositionData water = species(ResourceLocation.parse("minecraft:water_bucket"), table);
        if (water == null) {
            helper.fail("water anchor composition missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        BlockPos lava = pos.east();
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState());
        level.setBlockAndUpdate(lava, Blocks.LAVA.defaultBlockState());
        LiquidFieldManager.add(level, pos, water, 4.0, ContentCapacity.of(level, pos) * 0.5);
        if (level.getBlockState(pos).getValue(BlockStateProperties.WATERLOGGED)) {
            helper.fail("our liquid injected the vanilla water view");
            return;
        }
        level.updateNeighborsAt(pos, Blocks.OAK_STAIRS);
        helper.runAfterDelay(3, () -> {
            BlockState state = level.getBlockState(lava);
            if (state.is(Blocks.OBSIDIAN) || state.is(Blocks.COBBLESTONE)
                    || !state.getFluidState().is(FluidTags.LAVA)) {
                helper.fail("the WATERLOGGED view quenched natural lava: " + state);
                return;
            }
            Elesora.LOGGER.info("vanilla interop: waterlogged view stayed false, lava {}", state);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void naturalLavaReactsThroughTheDataDrivenAnchor(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        CompositionData water = species(ResourceLocation.parse("minecraft:water_bucket"), table);
        if (water == null) {
            helper.fail("water anchor composition missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        BlockPos lava = pos.east();
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState());
        level.setBlockAndUpdate(lava, Blocks.LAVA.defaultBlockState());
        if (Reservoir.entryAt(level, lava) == null) {
            helper.fail("natural lava is not a reservoir boundary");
            return;
        }
        LiquidFieldManager.add(level, pos, water, 4.0, ContentCapacity.of(level, pos) * 0.5);
        double before = LiquidFieldManager.cell(level, pos).totalMoles();
        double gasBefore = gasMoles(level, pos);
        LiquidFieldTicker.tick(level);
        ContentCell after = LiquidFieldManager.cell(level, pos);
        double gasAfter = gasMoles(level, pos);
        if (before - after.totalMoles() <= 1.0e-6) {
            helper.fail("the finite side was not consumed: " + before + " -> "
                    + after.totalMoles());
            return;
        }
        if (gasAfter - gasBefore <= 1.0e-6) {
            helper.fail("the vapour was not injected: " + gasBefore + " -> " + gasAfter);
            return;
        }
        if (Math.abs((before - after.totalMoles()) - (gasAfter - gasBefore)) > 0.05) {
            helper.fail("the anchor reaction broke conservation: liquid "
                    + (before - after.totalMoles()) + " gas " + (gasAfter - gasBefore));
            return;
        }
        if (!level.getBlockState(lava).getFluidState().is(FluidTags.LAVA)) {
            helper.fail("the vanilla view owned the reaction");
            return;
        }
        Elesora.LOGGER.info("vanilla interop: lava boundary consumed {} moles, injected {} gas",
                before - after.totalMoles(), gasAfter - gasBefore);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void naturalWaterReactsThroughTheHotAnchor(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        CompositionData lava = species(ResourceLocation.parse("minecraft:lava_bucket"), table);
        if (lava == null) {
            helper.fail("lava anchor composition missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        BlockPos water = pos.east();
        level.setBlockAndUpdate(pos, Blocks.OAK_STAIRS.defaultBlockState());
        level.setBlockAndUpdate(water, Blocks.WATER.defaultBlockState());
        if (Reservoir.entryAt(level, water) == null) {
            helper.fail("natural water is not a reservoir boundary");
            return;
        }
        LiquidFieldManager.add(level, pos, lava, 4.0, ContentCapacity.of(level, pos) * 0.5);
        double before = LiquidFieldManager.cell(level, pos).totalMoles();
        double gasBefore = gasMoles(level, pos);
        LiquidFieldTicker.tick(level);
        ContentCell after = LiquidFieldManager.cell(level, pos);
        double gasAfter = gasMoles(level, pos);
        if (before - after.totalMoles() <= 1.0e-6 || gasAfter - gasBefore <= 1.0e-6) {
            helper.fail("hot anchor did not react: liquid " + before + " -> "
                    + after.totalMoles() + " gas " + gasBefore + " -> " + gasAfter);
            return;
        }
        Elesora.LOGGER.info("vanilla interop: water boundary consumed {} moles, injected {} gas",
                before - after.totalMoles(), gasAfter - gasBefore);
        helper.succeed();
    }

    private static CompositionData species(ResourceLocation id, ElementTable table) {
        List<ElementCount> counts = CompositionStore.get(id);
        if (counts.isEmpty()) {
            return null;
        }
        return new CompositionData(GasSubstance.of(table, counts).formula(), counts);
    }

    private static double gasMoles(ServerLevel level, BlockPos pos) {
        double total = 0.0;
        for (double amount : FieldManager.gasSpeciesAt(level, pos, 4.0).values()) {
            total += amount;
        }
        return total;
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void rotatedStairsWettedAreaMatchesReaction(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = table == null ? null
                : species(ResourceLocation.parse("minecraft:water_bucket"), table);
        if (table == null || table.elements().isEmpty() || water == null) {
            helper.fail("element/composition setup missing");
            return;
        }
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            BlockState holder = Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
            CaseResult result = runCase(helper, "rotated_stairs_" + facing, freshPos(helper), holder,
                    1.0, Map.of(water, 4.0), List.of(new Neighbor(facing.getClockWise(),
                            Blocks.LAVA.defaultBlockState())), true);
            if (result == null) {
                return;
            }
            requirePositive(helper, result, water, "rotated_stairs_" + facing);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void topAndBottomSlabsWettedAreaMatchReaction(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = table == null ? null
                : species(ResourceLocation.parse("minecraft:water_bucket"), table);
        if (table == null || table.elements().isEmpty() || water == null) {
            helper.fail("element/composition setup missing");
            return;
        }
        for (SlabType type : List.of(SlabType.TOP, SlabType.BOTTOM)) {
            BlockState holder = Blocks.OAK_SLAB.defaultBlockState()
                    .setValue(SlabBlock.TYPE, type);
            CaseResult result = runCase(helper, "slab_" + type, freshPos(helper), holder, 1.0,
                    Map.of(water, 4.0), List.of(new Neighbor(Direction.EAST,
                            Blocks.LAVA.defaultBlockState())), true);
            if (result == null) {
                return;
            }
            requirePositive(helper, result, water, "slab_" + type);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void twoSidesDifferentWaterLevelsAccumulateByArea(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = table == null ? null
                : species(ResourceLocation.parse("minecraft:water_bucket"), table);
        CompositionData lava = table == null ? null
                : species(ResourceLocation.parse("minecraft:lava_bucket"), table);
        if (table == null || table.elements().isEmpty() || water == null || lava == null) {
            helper.fail("element/composition setup missing");
            return;
        }
        BlockState deepWater = Blocks.WATER.defaultBlockState();
        BlockState shallowWater = Blocks.WATER.defaultBlockState()
                .setValue(LiquidBlock.LEVEL, 6);
        BlockState holder = Blocks.OAK_SLAB.defaultBlockState()
                .setValue(SlabBlock.TYPE, SlabType.TOP);
        CaseResult result = runCase(helper, "different_water_levels", freshPos(helper), holder,
                1.0, Map.of(lava, 4.0), List.of(
                        new Neighbor(Direction.WEST, deepWater),
                        new Neighbor(Direction.EAST, shallowWater)), true);
        if (result == null) {
            return;
        }
        requirePositive(helper, result, lava, "different_water_levels");
        double west = rawArea(result.geometry(), Direction.WEST, 0);
        double east = rawArea(result.geometry(), Direction.EAST, 0);
        if (Math.abs(west - east) <= 1.0e-6) {
            helper.fail("different water levels produced equal face areas: west=" + west
                    + " east=" + east);
            return;
        }
        double combined = combinedArea(result.geometry(), water, 0);
        if (!close(combined, west + east)) {
            helper.fail("different water levels were not summed by area: west=" + west
                    + " east=" + east + " combined=" + combined);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void twoPartiallyOccludedFacesUseCombinedArea(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = table == null ? null
                : species(ResourceLocation.parse("minecraft:water_bucket"), table);
        CompositionData lava = table == null ? null
                : species(ResourceLocation.parse("minecraft:lava_bucket"), table);
        if (table == null || table.elements().isEmpty() || water == null || lava == null) {
            helper.fail("element/composition setup missing");
            return;
        }
        BlockState holder = Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
        CaseResult result = runCase(helper, "partial_two_faces", freshPos(helper), holder, 1.0,
                Map.of(water, 4.0), List.of(
                        new Neighbor(Direction.EAST, Blocks.LAVA.defaultBlockState()),
                        new Neighbor(Direction.SOUTH, Blocks.LAVA.defaultBlockState())), true);
        if (result == null) {
            return;
        }
        requirePositive(helper, result, water, "partial_two_faces");
        double east = rawArea(result.geometry(), Direction.EAST, 0);
        double south = rawArea(result.geometry(), Direction.SOUTH, 0);
        if (!(east > 0.0 && south > 0.0 && east < 1.0 && south < 1.0)) {
            helper.fail("chosen stair faces are not both partially occluded: east=" + east
                    + " south=" + south);
            return;
        }
        double combined = combinedArea(result.geometry(), lava, 0);
        if (!close(combined, east + south) || close(combined, east) || close(combined, south)) {
            helper.fail("two partial same-species faces collapsed to one face: east=" + east
                    + " south=" + south + " combined=" + combined);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void dryUpperSurfaceContributesNoWettedArea(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = table == null ? null
                : species(ResourceLocation.parse("minecraft:water_bucket"), table);
        CompositionData lava = table == null ? null
                : species(ResourceLocation.parse("minecraft:lava_bucket"), table);
        if (table == null || table.elements().isEmpty() || water == null || lava == null) {
            helper.fail("element/composition setup missing");
            return;
        }
        BlockState holder = Blocks.OAK_SLAB.defaultBlockState()
                .setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        CaseResult result = runCase(helper, "dry_upper_surface", freshPos(helper), holder, 0.25,
                Map.of(water, 4.0), List.of(
                        new Neighbor(Direction.UP, Blocks.LAVA.defaultBlockState()),
                        new Neighbor(Direction.EAST, Blocks.LAVA.defaultBlockState())), true);
        if (result == null) {
            return;
        }
        requirePositive(helper, result, water, "dry_upper_surface");
        double up = rawArea(result.geometry(), Direction.UP, 0);
        double east = rawArea(result.geometry(), Direction.EAST, 0);
        if (Math.abs(up) > 1.0e-9) {
            helper.fail("dry upper surface received wetted area: up=" + up + " east=" + east);
            return;
        }
        if (!(east > 0.0)) {
            helper.fail("dry upper surface side face has no area: east=" + east);
            return;
        }
        double combined = combinedArea(result.geometry(), lava, 0);
        if (!close(combined, east)) {
            helper.fail("dry upper surface changed combined area: east=" + east
                    + " combined=" + combined);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void sameSpeciesDoubleFaceIsCappedNotDoubled(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = table == null ? null
                : species(ResourceLocation.parse("minecraft:water_bucket"), table);
        CompositionData lava = table == null ? null
                : species(ResourceLocation.parse("minecraft:lava_bucket"), table);
        if (table == null || table.elements().isEmpty() || water == null || lava == null) {
            helper.fail("element/composition setup missing");
            return;
        }
        BlockState holder = Blocks.OAK_FENCE.defaultBlockState();
        CaseResult result = runCase(helper, "same_species_double_face", freshPos(helper), holder,
                1.0, Map.of(water, 4.0), List.of(
                        new Neighbor(Direction.EAST, Blocks.LAVA.defaultBlockState()),
                        new Neighbor(Direction.WEST, Blocks.LAVA.defaultBlockState())), true);
        if (result == null) {
            return;
        }
        requirePositive(helper, result, water, "same_species_double_face");
        double east = rawArea(result.geometry(), Direction.EAST, 0);
        double west = rawArea(result.geometry(), Direction.WEST, 0);
        double combined = combinedArea(result.geometry(), lava, 0);
        if (!(east > 0.5 && west > 0.5)) {
            helper.fail("same-species double faces are not full enough to test the cap: east="
                    + east + " west=" + west);
            return;
        }
        if (!close(combined, 1.0) || combined >= east + west - 1.0e-6) {
            helper.fail("same-species double faces were not capped by area: east=" + east
                    + " west=" + west + " combined=" + combined);
            return;
        }
        if (!close(result.expectedLoss().getOrDefault(water.identity(), 0.0),
                result.actualLoss().getOrDefault(water.identity(), 0.0))) {
            helper.fail("same-species double face loss does not match capped area");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void differentSpeciesDoubleFaceBothParticipate(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = table == null ? null
                : species(ResourceLocation.parse("minecraft:water_bucket"), table);
        CompositionData lava = table == null ? null
                : species(ResourceLocation.parse("minecraft:lava_bucket"), table);
        if (table == null || table.elements().isEmpty() || water == null || lava == null) {
            helper.fail("element/composition setup missing");
            return;
        }
        Map<CompositionData, Double> mixed = new LinkedHashMap<>();
        mixed.put(water, 4.0);
        mixed.put(lava, 4.0);
        BlockState holder = Blocks.OAK_SLAB.defaultBlockState()
                .setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        CaseResult result = runCase(helper, "different_species_double_face", freshPos(helper),
                holder, 1.0, mixed, List.of(
                        new Neighbor(Direction.EAST, Blocks.LAVA.defaultBlockState()),
                        new Neighbor(Direction.WEST, Blocks.WATER.defaultBlockState())), false);
        if (result == null) {
            return;
        }
        requirePositive(helper, result, water, "different_species_double_face_water");
        requirePositive(helper, result, lava, "different_species_double_face_lava");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void flippedStairDirectionMatchesOriginal(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = table == null ? null
                : species(ResourceLocation.parse("minecraft:water_bucket"), table);
        if (table == null || table.elements().isEmpty() || water == null) {
            helper.fail("element/composition setup missing");
            return;
        }
        BlockState original = Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
        CaseResult first = runCase(helper, "flipped_direction_original", freshPos(helper), original,
                1.0, Map.of(water, 4.0), List.of(new Neighbor(Direction.EAST,
                        Blocks.LAVA.defaultBlockState())), true);
        if (first == null) {
            return;
        }
        requirePositive(helper, first, water, "flipped_direction_original");
        BlockState flipped = Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
        CaseResult second = runCase(helper, "flipped_direction_mirrored", freshPos(helper), flipped,
                1.0, Map.of(water, 4.0), List.of(new Neighbor(Direction.WEST,
                        Blocks.LAVA.defaultBlockState())), true);
        if (second == null) {
            return;
        }
        requirePositive(helper, second, water, "flipped_direction_mirrored");
        double firstLoss = first.actualLoss().getOrDefault(water.identity(), 0.0);
        double secondLoss = second.actualLoss().getOrDefault(water.identity(), 0.0);
        double firstGas = first.gasDelta().getOrDefault(water.identity(), 0.0);
        double secondGas = second.gasDelta().getOrDefault(water.identity(), 0.0);
        if (!close(firstLoss, secondLoss) || !close(firstGas, secondGas)) {
            helper.fail("flipped stair direction changed result: loss " + firstLoss + " vs "
                    + secondLoss + ", gas " + firstGas + " vs " + secondGas);
            return;
        }
        helper.succeed();
    }

    private record Neighbor(Direction direction, BlockState state) {
    }

    private static BlockPos freshPos(GameTestHelper helper) {
        return helper.absolutePos(CENTER).offset(0, 32 + 8 * CASE_SLOT.getAndIncrement(), 0);
    }

    private record Geometry(List<LiquidLayers.Layer> layers,
                            Map<CompositionData, double[]> combinedAreas,
                            Map<Direction, double[]> rawAreas, List<String> faces,
                            String shapes) {
    }

    private record CaseResult(String label, Geometry geometry,
                              Map<SpeciesIdentity, Double> expectedLoss,
                              Map<SpeciesIdentity, Double> actualLoss,
                              Map<SpeciesIdentity, Double> gasDelta,
                              Map<String, Double> fractions, double temperature) {
    }

    private static CaseResult runCase(GameTestHelper helper, String label, BlockPos pos,
                                      BlockState holder, double fillFraction,
                                      Map<CompositionData, Double> speciesMoles,
                                      List<Neighbor> neighbors, boolean checkArea) {
        ServerLevel level = helper.getLevel();
        ElementTable table = ElementTableHolder.get();
        for (Direction direction : Direction.values()) {
            level.setBlockAndUpdate(pos.relative(direction), Blocks.AIR.defaultBlockState());
        }
        level.setBlockAndUpdate(pos, holder);
        for (Neighbor neighbor : neighbors) {
            level.setBlockAndUpdate(pos.relative(neighbor.direction()), neighbor.state());
        }
        double capacity = ContentCapacity.of(level, pos);
        if (!(capacity > 0.0) || !(fillFraction > 0.0)) {
            helper.fail(label + " has no capacity for " + holder + " capacity=" + capacity);
            return null;
        }
        ContentField field = ContentField.get(level);
        field.put(pos, new ContentCell(capacity * fillFraction, speciesMoles, 300.0));
        ContentCell before = field.cell(pos);
        Map<SpeciesIdentity, Double> gasBefore = gasAtNode(level, pos.above());
        List<BlockState> neighborBefore = new ArrayList<>();
        for (Neighbor neighbor : neighbors) {
            neighborBefore.add(level.getBlockState(pos.relative(neighbor.direction())));
        }
        Geometry geometry = geometry(level, pos, before, table);
        FluidRules originalFluid = FluidRules.get();
        GasRules originalGas = GasRulesHolder.get();
        double originalDecay = Config.GAS_MASS_DECAY.get();
        int originalBudget = Config.GAS_NODE_BUDGET.get();
        ContentCell after;
        Map<SpeciesIdentity, Double> gasAfter;
        try {
            FluidRules.set(noEvaporation(originalFluid));
            GasRulesHolder.set(quietGas(originalGas));
            Config.GAS_MASS_DECAY.set(0.0);
            Config.GAS_NODE_BUDGET.set(8192);
            FieldManager.applyConfig();
            LiquidFieldTicker.tick(level);
            after = field.cell(pos);
            gasAfter = gasAtNode(level, pos.above());
        } finally {
            FluidRules.set(originalFluid);
            GasRulesHolder.set(originalGas);
            Config.GAS_MASS_DECAY.set(originalDecay);
            Config.GAS_NODE_BUDGET.set(originalBudget);
            FieldManager.applyConfig();
        }
        boolean neighborsStable = true;
        String changedNeighbor = "";
        for (int index = 0; index < neighbors.size(); index++) {
            BlockState now = level.getBlockState(pos.relative(neighbors.get(index).direction()));
            if (!now.equals(neighborBefore.get(index))) {
                neighborsStable = false;
                changedNeighbor = neighbors.get(index).direction() + " " + neighborBefore.get(index)
                        + " -> " + now;
                break;
            }
        }
        field.put(pos, ContentCell.EMPTY);
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        for (Direction direction : Direction.values()) {
            level.setBlockAndUpdate(pos.relative(direction), Blocks.AIR.defaultBlockState());
        }
        Map<SpeciesIdentity, Double> loss = molesDelta(before.moles(), after.moles());
        Map<SpeciesIdentity, Double> gasDelta = gasDelta(gasBefore, gasAfter);
        Map<String, Double> fractions = new LinkedHashMap<>();
        Map<SpeciesIdentity, Double> expected = expectedLoss(table, geometry, after.temperature(),
                fractions);
        Elesora.LOGGER.info("vanilla interop geo {} holder={} shapes={} layers={} faces={} areas={}"
                        + " temperature={} fractions={} expectedLoss={} actualLoss={} gasDelta={}"
                        + " neighborsStable={}",
                label, holder, geometry.shapes(), layerSummary(geometry.layers()),
                geometry.faces(), areaSummary(geometry.combinedAreas()), after.temperature(),
                fractions, readable(expected), readable(loss), readable(gasDelta), neighborsStable);
        if (!neighborsStable) {
            helper.fail(label + " changed an infinite reservoir block: " + changedNeighbor);
            return null;
        }
        for (SpeciesIdentity identity : union(expected.keySet(), loss.keySet(), gasDelta.keySet())) {
            double expectedAmount = expected.getOrDefault(identity, 0.0);
            double actualAmount = loss.getOrDefault(identity, 0.0);
            if (checkArea && !close(expectedAmount, actualAmount)) {
                helper.fail(label + " phase change does not match wetted area for " + identity.key()
                        + ": expected=" + expectedAmount + " actual=" + actualAmount);
                return null;
            }
            double injected = gasDelta.getOrDefault(identity, 0.0);
            if (!close(actualAmount, injected)) {
                helper.fail(label + " finite loss does not equal gas gain for " + identity.key()
                        + ": loss=" + actualAmount + " gas=" + injected);
                return null;
            }
        }
        return new CaseResult(label, geometry, expected, loss, gasDelta, fractions,
                after.temperature());
    }

    private static Geometry geometry(ServerLevel level, BlockPos pos, ContentCell before,
                                     ElementTable table) {
        List<LiquidLayers.Layer> layers = LiquidLayers.of(table, before);
        BlockState holder = level.getBlockState(pos);
        List<AABB> solids = ContentCapacity.free(holder) ? List.of()
                : holder.getShape(level, pos).toAabbs();
        WettedFaces combinedFaces = new WettedFaces(layers, solids);
        Map<CompositionData, double[]> combinedAreas = new LinkedHashMap<>();
        Map<Direction, double[]> rawAreas = new LinkedHashMap<>();
        List<String> faces = new ArrayList<>();
        StringBuilder shapes = new StringBuilder();
        shapes.append(shapeText(level, pos));
        for (Direction direction : Direction.values()) {
            BlockPos other = pos.relative(direction);
            if (!level.hasChunkAt(other)) {
                continue;
            }
            ReservoirRules.Entry entry = Reservoir.entryAt(level, other);
            if (entry == null) {
                continue;
            }
            CompositionData boundary = new CompositionData("",
                    CompositionStore.get(entry.composition()));
            double height = level.getFluidState(other).getAmount()
                    / (double) LiquidVolume.LEVELS;
            List<AABB> neighborSolids = level.getBlockState(other).getShape(level, other).toAabbs();
            WettedFaces single = new WettedFaces(layers, solids);
            double[] raw = new double[layers.size()];
            single.add(raw, direction, height, neighborSolids);
            rawAreas.put(direction, raw);
            combinedFaces.add(combinedAreas.computeIfAbsent(boundary,
                    ignored -> new double[layers.size()]), direction, height, neighborSolids);
            shapes.append(" | ").append(direction).append(':').append(shapeText(level, other))
                    .append(" fluid=").append(height);
            faces.add(direction + "->" + entry.composition() + " height=" + height
                    + " raw=" + Arrays.toString(raw));
        }
        return new Geometry(List.copyOf(layers), combinedAreas, rawAreas, List.copyOf(faces),
                shapes.toString());
    }

    private static Map<SpeciesIdentity, Double> expectedLoss(ElementTable table, Geometry geometry,
                                                             double temperature,
                                                             Map<String, Double> fractions) {
        Map<SpeciesIdentity, Double> expected = new LinkedHashMap<>();
        for (FluidRules.ReactionAnchor anchor : FluidRules.get().reactions()) {
            if (anchor.retain()) {
                continue;
            }
            List<ElementCount> countsA = CompositionStore.get(ResourceLocation.parse(anchor.a()));
            List<ElementCount> countsB = CompositionStore.get(ResourceLocation.parse(anchor.b()));
            if (countsA.isEmpty() || countsB.isEmpty()) {
                continue;
            }
            CompositionData left = new CompositionData("", countsA);
            CompositionData right = new CompositionData("", countsB);
            double fraction = fraction(anchor, temperature);
            if (!(fraction > 0.0) || !Double.isFinite(fraction)) {
                continue;
            }
            boolean vaporB = "b".equalsIgnoreCase(anchor.vapor());
            CompositionData vaporSpecies = vaporB ? right : left;
            CompositionData boundaryKey = vaporB ? left : right;
            double[] area = geometry.combinedAreas().get(boundaryKey);
            if (area == null) {
                continue;
            }
            double amount = 0.0;
            for (int index = 0; index < geometry.layers().size(); index++) {
                double available = geometry.layers().get(index).amounts()
                        .getOrDefault(vaporSpecies, 0.0);
                amount += available * fraction * area[index];
            }
            fractions.put(anchor.vapor() + "/" + anchor.a() + "->" + anchor.b(), fraction);
            if (amount > 0.0) {
                expected.merge(vaporSpecies.identity(), amount, Double::sum);
            }
        }
        return expected;
    }

    private static double fraction(FluidRules.ReactionAnchor anchor, double temperature) {
        double rate = FreeEnergy.rate(anchor.activationEnergy(), Math.max(1.0, temperature),
                ThermoHolder.get());
        return Math.clamp(rate * anchor.rateScale(), 0.0,
                Math.clamp(anchor.maxFraction(), 0.0, 1.0));
    }

    private static FluidRules noEvaporation(FluidRules original) {
        return new FluidRules(original.axes(), original.flow(), original.motion(),
                original.buoyancy(), original.fall(), original.canSwim(), original.canDrown(),
                original.anchors(), original.sounds(), original.effects(),
                new FluidRules.Evaporation(0.0), original.condensation(), original.phase(),
                original.reactions(), original.mixing(), original.immersion());
    }

    private static GasRules quietGas(GasRules original) {
        return new GasRules(original.ambientPressure(), 0.0, 0.0, 0.0, 0.0,
                original.atmosphereDensity(), original.criticalAmount(), 0.0, 0.0,
                original.minFreeVolume(), false);
    }

    private static Map<SpeciesIdentity, Double> gasAtNode(ServerLevel level, BlockPos pos) {
        GasGrid.Node node = FieldManager.state(level).gasGrid().nodeAt(pos.getX(), pos.getY(),
                pos.getZ());
        Map<SpeciesIdentity, Double> result = new LinkedHashMap<>();
        if (node == null) {
            return result;
        }
        for (Map.Entry<GasSubstance, GasParcel> entry : node.parts().entrySet()) {
            result.merge(entry.getKey().identity(), entry.getValue().moles(), Double::sum);
        }
        return result;
    }

    private static Map<SpeciesIdentity, Double> molesDelta(Map<CompositionData, Double> before,
                                                          Map<CompositionData, Double> after) {
        Map<SpeciesIdentity, Double> delta = new LinkedHashMap<>();
        for (Map.Entry<CompositionData, Double> entry : before.entrySet()) {
            delta.merge(entry.getKey().identity(), entry.getValue(), Double::sum);
        }
        for (Map.Entry<CompositionData, Double> entry : after.entrySet()) {
            delta.merge(entry.getKey().identity(), -entry.getValue(), Double::sum);
        }
        return delta;
    }

    private static Map<SpeciesIdentity, Double> gasDelta(Map<SpeciesIdentity, Double> before,
                                                         Map<SpeciesIdentity, Double> after) {
        Map<SpeciesIdentity, Double> delta = new LinkedHashMap<>();
        for (SpeciesIdentity identity : union(before.keySet(), after.keySet())) {
            double change = after.getOrDefault(identity, 0.0) - before.getOrDefault(identity, 0.0);
            if (Math.abs(change) > 0.0) {
                delta.put(identity, change);
            }
        }
        return delta;
    }

    @SafeVarargs
    private static <T> List<T> union(java.util.Collection<T>... collections) {
        Map<String, T> ordered = new TreeMap<>();
        for (java.util.Collection<T> collection : collections) {
            for (T value : collection) {
                String key = value instanceof SpeciesIdentity identity ? identity.key()
                        : value instanceof CompositionData data ? data.identity().key()
                        : String.valueOf(value);
                ordered.putIfAbsent(key, value);
            }
        }
        return List.copyOf(ordered.values());
    }

    private static boolean close(double first, double second) {
        return Math.abs(first - second) <= 1.0e-7
                + 1.0e-5 * Math.max(Math.abs(first), Math.abs(second));
    }

    private static void requirePositive(GameTestHelper helper, CaseResult result,
                                        CompositionData species, String label) {
        double expected = result.expectedLoss().getOrDefault(species.identity(), 0.0);
        double actual = result.actualLoss().getOrDefault(species.identity(), 0.0);
        double gas = result.gasDelta().getOrDefault(species.identity(), 0.0);
        if (!(expected > 0.0) || !(actual > 0.0) || !(gas > 0.0)) {
            helper.fail(label + " did not react: expected=" + expected + " actual=" + actual
                    + " gas=" + gas);
        }
    }

    private static double rawArea(Geometry geometry, Direction direction, int layer) {
        double[] raw = geometry.rawAreas().get(direction);
        return raw == null || layer >= raw.length ? 0.0 : raw[layer];
    }

    private static double combinedArea(Geometry geometry, CompositionData boundary, int layer) {
        double[] area = geometry.combinedAreas().get(boundary);
        return area == null || layer >= area.length ? 0.0 : area[layer];
    }

    private static String shapeText(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        List<AABB> boxes = state.getShape(level, pos).toAabbs();
        StringBuilder text = new StringBuilder(state.toString()).append(" aabbs=");
        for (int index = 0; index < boxes.size(); index++) {
            if (index > 0) {
                text.append(',');
            }
            AABB box = boxes.get(index);
            text.append(String.format(java.util.Locale.ROOT,
                    "[%.2f,%.2f,%.2f->%.2f,%.2f,%.2f]", box.minX, box.minY, box.minZ,
                    box.maxX, box.maxY, box.maxZ));
        }
        return text.toString();
    }

    private static String layerSummary(List<LiquidLayers.Layer> layers) {
        StringBuilder text = new StringBuilder();
        for (int index = 0; index < layers.size(); index++) {
            LiquidLayers.Layer layer = layers.get(index);
            if (index > 0) {
                text.append(";");
            }
            text.append("layer").append(index).append("{volume=").append(layer.volume())
                    .append(",moles=").append(layer.moles()).append(",amounts=");
            Map<String, Double> amounts = new TreeMap<>();
            layer.amounts().forEach((species, amount) ->
                    amounts.put(species.identity().key(), amount));
            text.append(amounts).append('}');
        }
        return text.toString();
    }

    private static String areaSummary(Map<CompositionData, double[]> areas) {
        Map<String, String> readable = new TreeMap<>();
        areas.forEach((species, values) ->
                readable.put(species.identity().key(), Arrays.toString(values)));
        return readable.toString();
    }

    private static Map<String, Double> readable(Map<SpeciesIdentity, Double> values) {
        Map<String, Double> readable = new TreeMap<>();
        values.forEach((identity, amount) -> readable.put(identity.key(), amount));
        return readable;
    }
}
