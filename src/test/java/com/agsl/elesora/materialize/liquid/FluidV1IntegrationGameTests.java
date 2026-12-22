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
}
