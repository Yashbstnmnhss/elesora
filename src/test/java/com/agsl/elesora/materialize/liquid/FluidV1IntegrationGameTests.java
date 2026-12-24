package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.liquid.world.FluidWorldMetadata;
import com.agsl.elesora.materialize.liquid.world.FluidWorldSavedData;
import com.agsl.elesora.materialize.liquid.world.LiquidGeometry;
import com.agsl.elesora.materialize.liquid.world.LiquidWorld;
import com.agsl.elesora.materialize.liquid.world.WorldgenWaterBaseline;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class FluidV1IntegrationGameTests {
    private FluidV1IntegrationGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_fluidV1ServerRuntime")
    public static void serverRuntimeProjectsTicksAndClearsRealLevel(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos center = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos east = center.east();
        BlockPos north = center.north();
        BlockPos south = center.south();
        BlockPos west = center.west();
        BlockPos below = center.below();
        BlockPos eastBelow = east.below();
        List<BlockPos> touched = List.of(center, east, north, south, west, below, eastBelow);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos pos : touched) {
            originals.add(level.getBlockState(pos));
        }
        try {
            for (BlockPos pos : touched) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            }
            level.setBlock(below, Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(eastBelow, Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(north, Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(south, Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(west, Blocks.STONE.defaultBlockState(), 2);
            CompositionData water = new CompositionData("W", List.of(new ElementCount(0, 1)));
            FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                    FluidWorldMetadata.initial(77L), null);
            FluidServerRuntime.activate(level, data, water, Set.of(water));
            FluidServerRuntime.clear(level);
            FluidContent full = WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                    LiquidGeometry.fullVolume());
            if (full.empty()) {
                helper.fail("source cell has no volume");
                return;
            }
            FluidServerRuntime.commit(level, Map.of(center, full));
            BlockState initial = level.getBlockState(center);
            if (!(initial.getBlock() instanceof LiquidBlock)) {
                helper.fail("v1 commit did not project fluid block: " + initial);
                return;
            }
            if (initial.getValue(LiquidBlock.LEVEL) != 0) {
                helper.fail("full source projected at level " + initial.getValue(LiquidBlock.LEVEL));
                return;
            }
            if (!FluidServerRuntime.tick(level)) {
                helper.fail("v1 runtime tick not active");
                return;
            }
            FluidServerRuntime.Status status = FluidServerRuntime.status(level);
            if (!status.active() || status.cells() != 2 || status.managedCells() != 2) {
                helper.fail("unexpected runtime status after flow: " + status);
                return;
            }
            FluidContent centerCell = FluidServerRuntime.cell(level, center);
            FluidContent eastCell = FluidServerRuntime.cell(level, east);
            if (Math.abs(VolumeModel.volume(table, centerCell) - 0.5) > 1.0e-9
                    || Math.abs(VolumeModel.volume(table, eastCell) - 0.5) > 1.0e-9) {
                helper.fail("v1 cells did not split evenly: "
                        + VolumeModel.volume(table, centerCell) + " and "
                        + VolumeModel.volume(table, eastCell));
                return;
            }
            BlockState centerState = level.getBlockState(center);
            BlockState eastState = level.getBlockState(east);
            if (!(centerState.getBlock() instanceof LiquidBlock)
                    || !(eastState.getBlock() instanceof LiquidBlock)) {
                helper.fail("partial flow did not project both cells");
                return;
            }
            if (centerState.getValue(LiquidBlock.LEVEL) != 4
                    || eastState.getValue(LiquidBlock.LEVEL) != 4) {
                helper.fail("expected level 4 on both cells, got "
                        + centerState.getValue(LiquidBlock.LEVEL) + " and "
                        + eastState.getValue(LiquidBlock.LEVEL));
                return;
            }
            if (!level.getBlockState(below).is(Blocks.STONE)
                    || !level.getBlockState(north).is(Blocks.STONE)
                    || !level.getBlockState(south).is(Blocks.STONE)
                    || !level.getBlockState(west).is(Blocks.STONE)) {
                helper.fail("solid neighbors were projected over");
                return;
            }
            if (VolumeModel.volume(table, full) <= 0.0) {
                helper.fail("source volume is not positive");
                return;
            }
            FluidServerRuntime.clear(level);
            if (level.getBlockState(center).getBlock() instanceof LiquidBlock
                    || level.getBlockState(east).getBlock() instanceof LiquidBlock) {
                helper.fail("clear did not remove projected fluid blocks");
                return;
            }
            if (FluidServerRuntime.status(level).cells() != 0) {
                helper.fail("clear did not empty v1 world cells");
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

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_fluidV1ServerRuntime")
    public static void freeWaterFillsAdjacentWaterloggedStairsAndEqualizesByHead(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos source = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos stairs = source.east();
        List<BlockPos> touched = List.of(source, stairs, source.north(), source.south(),
                source.west(), stairs.north(), stairs.south(), stairs.east(),
                source.below(), stairs.below());
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos pos : touched) {
            originals.add(level.getBlockState(pos));
        }
        try {
            level.setBlock(source, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(stairs, Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, false), 2);
            for (BlockPos wall : List.of(source.north(), source.south(), source.west(),
                    stairs.north(), stairs.south(), stairs.east())) {
                level.setBlock(wall, Blocks.STONE.defaultBlockState(), 2);
            }
            level.setBlock(source.below(), Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(stairs.below(), Blocks.STONE.defaultBlockState(), 2);
            CompositionData water = new CompositionData("W", List.of(new ElementCount(0, 1)));
            FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                    FluidWorldMetadata.initial(78L), null);
            FluidServerRuntime.activate(level, data, water, Set.of(water));
            FluidServerRuntime.clear(level);
            double full = LiquidGeometry.fullVolume();
            FluidContent cell = WorldgenWaterBaseline.sourceCell(table, water, 300.0, full);
            FluidServerRuntime.commit(level, Map.of(source, cell));
            for (int tick = 0; tick < 100; tick++) {
                FluidServerRuntime.tick(level);
            }
            double capacity = LiquidGeometry.capacity(level.getBlockState(stairs), level, stairs);
            double sourceVolume = VolumeModel.volume(table, FluidServerRuntime.cell(level, source));
            double stairsVolume = VolumeModel.volume(table, FluidServerRuntime.cell(level, stairs));
            double sourceElevation = sourceVolume / full;
            double stairsElevation = LiquidGeometry.surfaceElevation(level.getBlockState(stairs),
                    level, stairs, stairsVolume, capacity, 1.0);
            if (Math.abs(sourceVolume + stairsVolume - full) > 1.0e-6
                    || Math.abs(sourceElevation - stairsElevation) > 1.0e-6
                    || stairsVolume > capacity + 1.0e-9) {
                helper.fail("contained elevation equalization mismatch source=" + sourceVolume
                        + " stairs=" + stairsVolume + " cap=" + capacity
                        + " sourceElev=" + sourceElevation + " stairsElev=" + stairsElevation);
                return;
            }
            if (!level.getBlockState(stairs).getValue(BlockStateProperties.WATERLOGGED)) {
                helper.fail("filled stairs were not projected waterlogged: "
                        + level.getBlockState(stairs));
                return;
            }
            for (BlockPos side : List.of(stairs.north(), stairs.south(), stairs.east())) {
                if (!FluidServerRuntime.cell(level, side).empty()) {
                    helper.fail("water leaked out of contained stairs to " + side);
                    return;
                }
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

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_fluidV1ServerRuntime")
    public static void brokenWaterloggedStairsReleasesProjectedWater(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = new CompositionData("W", List.of(new ElementCount(0, 1)));
        if (table == null || water.empty()) {
            helper.fail("no element table or water species");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos stairs = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos below = stairs.below();
        List<BlockPos> touched = List.of(stairs, below);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos pos : touched) {
            originals.add(level.getBlockState(pos));
        }
        try {
            level.setBlock(below, Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(stairs, Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, false), 2);
            double capacity = LiquidGeometry.capacity(level.getBlockState(stairs), level, stairs);
            FluidContent cell = WorldgenWaterBaseline.sourceCell(table, water, 300.0, capacity);
            FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                    FluidWorldMetadata.initial(79L), null);
            FluidServerRuntime.activate(level, data, water, Set.of(water));
            FluidServerRuntime.clear(level);
            FluidServerRuntime.commit(level, Map.of(stairs, cell));
            if (!level.getBlockState(stairs).getValue(BlockStateProperties.WATERLOGGED)) {
                helper.fail("stairs initially not waterlogged: " + level.getBlockState(stairs));
                return;
            }
            level.setBlock(stairs, Blocks.AIR.defaultBlockState(), 3);
            FluidServerRuntime.reproject(level, stairs);
            BlockState released = level.getBlockState(stairs);
            if (!(released.getBlock() instanceof LiquidBlock)) {
                helper.fail("broken waterlogged stairs did not project liquid block: " + released);
                return;
            }
            double initial = VolumeModel.volume(table, FluidServerRuntime.cell(level, stairs));
            if (Math.abs(initial - capacity) > 1.0e-9) {
                helper.fail("broken waterlogged stairs changed volume: " + initial
                        + " vs " + capacity);
                return;
            }
            for (int tick = 0; tick < 4; tick++) {
                FluidServerRuntime.tick(level);
            }
            double total = 0.0;
            for (FluidContent content : FluidServerRuntime.snapshot(level).values()) {
                total += VolumeModel.volume(table, content);
            }
            if (Math.abs(total - capacity) > 1.0e-9) {
                helper.fail("broken waterlogged stairs did not conserve volume: " + total);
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
