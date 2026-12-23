package com.agsl.elesora.materialize.liquid.compat;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.materialize.gas.engine.GasParcel;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.liquid.world.LiquidAnchorReaction;
import com.agsl.elesora.materialize.liquid.world.FluidWorldMetadata;
import com.agsl.elesora.materialize.liquid.world.FluidWorldSavedData;
import com.agsl.elesora.materialize.liquid.world.LiquidGeometry;
import com.agsl.elesora.materialize.liquid.world.LiquidWorld;
import com.agsl.elesora.materialize.liquid.world.WaterSpecies;
import com.agsl.elesora.materialize.liquid.world.WorldgenWaterBaseline;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class FluidV1ReactionGameTests {
    private FluidV1ReactionGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 80, batch = "serial_fluidV1Reaction")
    public static void adjacentHotLiquidReactionVaporizesVolatileSide(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        CompositionData lava = WaterSpecies.fromItem(
                ResourceLocation.parse("minecraft:lava_bucket"), table);
        if (table == null || water.empty() || lava.empty()) {
            helper.fail("reaction species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos waterPos = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos lavaPos = waterPos.east();
        BlockPos gasPos = waterPos.above();
        List<BlockPos> touched = new ArrayList<>();
        for (int dx = -1; dx <= 2; dx++) {
            for (int dy = -1; dy <= 2; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    touched.add(waterPos.offset(dx, dy, dz));
                }
            }
        }
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos pos : touched) {
            originals.add(level.getBlockState(pos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(111L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos pos : touched) {
                level.setBlock(pos, Blocks.BARRIER.defaultBlockState(), 2);
            }
            level.setBlock(waterPos.below(), Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(lavaPos.below(), Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(waterPos, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(lavaPos, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(gasPos, Blocks.AIR.defaultBlockState(), 2);
            double volume = LiquidGeometry.fullVolume();
            FluidContent waterCell = WorldgenWaterBaseline.sourceCell(table, water, 300.0, volume);
            FluidContent lavaCell = WorldgenWaterBaseline.sourceCell(table, lava, 1300.0, volume);
            if (waterCell.empty() || lavaCell.empty()) {
                helper.fail("reaction source cell empty waterCell=" + waterCell
                        + " lavaCell=" + lavaCell + " lavaMolar="
                        + VolumeModel.molarVolume(table, lava));
                return;
            }
            data.commit(Map.of(waterPos, waterCell, lavaPos, lavaCell));
            FluidContent committedWater = FluidServerRuntime.cell(level, waterPos);
            FluidContent committedLava = FluidServerRuntime.cell(level, lavaPos);
            Double waterBeforeValue = committedWater.amounts().get(water);
            Double lavaBeforeValue = committedLava.amounts().get(lava);
            if (waterBeforeValue == null || lavaBeforeValue == null) {
                helper.fail("reaction cells missing after commit water=" + committedWater
                        + " lava=" + committedLava);
                return;
            }
            double waterBefore = waterBeforeValue;
            double lavaBefore = lavaBeforeValue;
            List<Double> reactant = new ArrayList<>();
            List<Double> productGas = new ArrayList<>();
            reactant.add(totalAmount(level, water));
            productGas.add(gasMoles(level, gasPos));
            for (int tick = 0; tick < 20; tick++) {
                LiquidAnchorReaction.tick(level, table, data);
                reactant.add(totalAmount(level, water));
                productGas.add(gasMoles(level, gasPos));
            }
            for (int index = 1; index < reactant.size(); index++) {
                if (!(reactant.get(index) < reactant.get(index - 1) - 1.0e-9)) {
                    helper.fail("reactant did not decrease at step " + index + ": " + reactant);
                    return;
                }
                if (!(productGas.get(index) > productGas.get(index - 1) + 1.0e-9)) {
                    helper.fail("product gas did not increase at step " + index + ": " + productGas);
                    return;
                }
            }
            if (!noStallThenJump(reactant)) {
                helper.fail("reactant stalled then jumped: " + reactant);
                return;
            }
            if (!noStallThenJump(productGas)) {
                helper.fail("product gas stalled then jumped: " + productGas);
                return;
            }
            double waterRemaining = reactant.getLast();
            double lavaRemaining = totalAmount(level, lava);
            boolean waterVapor = false;
            GasGrid.Node node = FieldManager.state(level).gasGrid()
                    .nodeAt(gasPos.getX(), gasPos.getY(), gasPos.getZ());
            double gasMoles = 0.0;
            if (node != null) {
                for (Map.Entry<GasSubstance, GasParcel> part : node.parts().entrySet()) {
                    gasMoles += part.getValue().moles();
                    if (part.getKey().identity().equals(
                            GasSubstance.of(table, water.identity()).identity())) {
                        waterVapor = true;
                    }
                }
            }
            double vaporized = waterBefore - waterRemaining;
            if (!(vaporized > 0.0) || !waterVapor
                    || Math.abs(gasMoles - vaporized) > 1.0e-9
                    || Math.abs(lavaRemaining - lavaBefore) > 1.0e-9) {
                helper.fail("anchor reaction mismatch waterBefore=" + waterBefore
                        + " waterRemaining=" + waterRemaining + " gas=" + gasMoles
                        + " waterVapor=" + waterVapor + " lavaBefore=" + lavaBefore
                        + " lavaRemaining=" + lavaRemaining);
                return;
            }
            String gasFormula = GasSubstance.of(table, water.identity()).formula();
            FieldManager.absorbGas(level, gasPos, 4.0, gasFormula, gasMoles);
            double gasAfterAbsorb = gasMoles(level, gasPos);
            double waterBeforeResume = totalAmount(level, water);
            for (int tick = 0; tick < 5; tick++) {
                FluidServerRuntime.tick(level);
            }
            double waterAfterResume = totalAmount(level, water);
            double gasAfterResume = gasMoles(level, gasPos);
            if (!(waterAfterResume < waterBeforeResume - 1.0e-12)
                    || !(gasAfterResume > gasAfterAbsorb + 1.0e-12)) {
                helper.fail("reaction did not resume after product gas removal: water "
                        + waterBeforeResume + " -> " + waterAfterResume + " gas "
                        + gasAfterAbsorb + " -> " + gasAfterResume);
                return;
            }
            helper.succeed();
        } finally {
            FluidServerRuntime.clear(level);
            FluidServerRuntime.disable(level);
            for (int index = 0; index < touched.size(); index++) {
                level.setBlock(touched.get(index), originals.get(index), 2);
            }
        }
    }

    @GameTest(template = "empty", timeoutTicks = 80, batch = "serial_fluidV1Reaction")
    public static void mixedCellAnchorReactionVaporizesVolatileSideOnly(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        CompositionData lava = WaterSpecies.fromItem(
                ResourceLocation.parse("minecraft:lava_bucket"), table);
        if (table == null || water.empty() || lava.empty()) {
            helper.fail("reaction species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos gasPos = pos.above();
        List<BlockPos> touched = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    touched.add(pos.offset(dx, dy, dz));
                }
            }
        }
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos blockPos : touched) {
            originals.add(level.getBlockState(blockPos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(112L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : touched) {
                level.setBlock(blockPos, Blocks.BARRIER.defaultBlockState(), 2);
            }
            level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(gasPos, Blocks.AIR.defaultBlockState(), 2);
            FluidContent waterPart = WorldgenWaterBaseline.sourceCell(table, water, 300.0, 0.5);
            FluidContent lavaPart = WorldgenWaterBaseline.sourceCell(table, lava, 1300.0, 0.5);
            double waterBefore = waterPart.amounts().get(water);
            double lavaBefore = lavaPart.amounts().get(lava);
            FluidContent mixed = new FluidContent(Map.of(
                    water, waterBefore, lava, lavaBefore), 300.0);
            data.commit(Map.of(pos, mixed));
            for (int tick = 0; tick < 20; tick++) {
                LiquidAnchorReaction.tick(level, table, data);
            }
            FluidContent after = FluidServerRuntime.cell(level, pos);
            double waterRemaining = after.amounts().getOrDefault(water, 0.0);
            double lavaRemaining = after.amounts().getOrDefault(lava, 0.0);
            GasGrid.Node node = FieldManager.state(level).gasGrid()
                    .nodeAt(gasPos.getX(), gasPos.getY(), gasPos.getZ());
            double gasMoles = node == null ? 0.0
                    : node.parts().values().stream().mapToDouble(GasParcel::moles).sum();
            double vaporized = waterBefore - waterRemaining;
            if (!(vaporized > 0.0) || Math.abs(gasMoles - vaporized) > 1.0e-9
                    || Math.abs(lavaRemaining - lavaBefore) > 1.0e-9) {
                helper.fail("mixed cell anchor reaction mismatch waterBefore=" + waterBefore
                        + " waterRemaining=" + waterRemaining + " lavaBefore=" + lavaBefore
                        + " lavaRemaining=" + lavaRemaining + " gas=" + gasMoles);
                return;
            }
            helper.succeed();
        } finally {
            FluidServerRuntime.clear(level);
            FluidServerRuntime.disable(level);
            for (int index = 0; index < touched.size(); index++) {
                level.setBlock(touched.get(index), originals.get(index), 2);
            }
        }
    }

    private static double totalAmount(ServerLevel level, CompositionData species) {
        double total = 0.0;
        for (FluidContent cell : FluidServerRuntime.snapshot(level).values()) {
            total += cell.amounts().getOrDefault(species, 0.0);
        }
        return total;
    }

    private static double gasMoles(ServerLevel level, BlockPos pos) {
        GasGrid.Node node = FieldManager.state(level).gasGrid()
                .nodeAt(pos.getX(), pos.getY(), pos.getZ());
        if (node == null) {
            return 0.0;
        }
        double total = 0.0;
        for (GasParcel parcel : node.parts().values()) {
            total += parcel.moles();
        }
        return total;
    }

    private static boolean noStallThenJump(List<Double> series) {
        for (int index = 0; index + 3 < series.size(); index++) {
            double first = series.get(index);
            double second = series.get(index + 1);
            double third = series.get(index + 2);
            double fourth = series.get(index + 3);
            boolean stalled = Math.abs(second - first) <= 1.0e-9
                    && Math.abs(third - second) <= 1.0e-9;
            boolean jumped = Math.abs(fourth - third) > 1.0e-9;
            if (stalled && jumped) {
                return false;
            }
        }
        return true;
    }
}
