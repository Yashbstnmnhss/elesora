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
            for (int tick = 0; tick < 20; tick++) {
                FluidServerRuntime.tick(level);
            }
            Map<BlockPos, FluidContent> after = FluidServerRuntime.snapshot(level);
            double waterRemaining = 0.0;
            double lavaRemaining = 0.0;
            for (FluidContent cell : after.values()) {
                waterRemaining += cell.amounts().getOrDefault(water, 0.0);
                lavaRemaining += cell.amounts().getOrDefault(lava, 0.0);
            }
            double gasMoles = 0.0;
            boolean waterVapor = false;
            GasGrid.Node node = FieldManager.state(level).gasGrid()
                    .nodeAt(gasPos.getX(), gasPos.getY(), gasPos.getZ());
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
                    water, waterBefore, lava, lavaBefore), 1300.0);
            data.commit(Map.of(pos, mixed));
            for (int tick = 0; tick < 20; tick++) {
                FluidServerRuntime.tick(level);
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
}
