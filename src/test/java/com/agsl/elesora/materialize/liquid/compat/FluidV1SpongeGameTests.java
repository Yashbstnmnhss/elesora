package com.agsl.elesora.materialize.liquid.compat;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.liquid.world.FluidWorldMetadata;
import com.agsl.elesora.materialize.liquid.world.FluidWorldSavedData;
import com.agsl.elesora.materialize.liquid.world.LiquidGeometry;
import com.agsl.elesora.materialize.liquid.world.LiquidTransfer;
import com.agsl.elesora.materialize.liquid.world.LiquidWorld;
import com.agsl.elesora.materialize.liquid.world.WaterSpecies;
import com.agsl.elesora.materialize.liquid.world.WorldgenWaterBaseline;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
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
public final class FluidV1SpongeGameTests {
    private FluidV1SpongeGameTests() {
    }

    private static boolean activate(GameTestHelper helper, ServerLevel level, long seed) {
        CompositionData water = WaterSpecies.fromRules();
        ElementTable table = ElementTableHolder.get();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return false;
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(seed), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        FluidServerRuntime.clear(level);
        return true;
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_fluidV1Sponge")
    public static void spongeAbsorbsFiniteCellsAndConservesOnBreak(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        BlockPos center = helper.absolutePos(new BlockPos(1, 2, 1));
        BlockPos east = center.east();
        BlockPos up = center.above();
        BlockPos north = center.north();
        BlockPos below = center.below();
        List<BlockPos> touched = List.of(center, east, up, north, below);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos pos : touched) {
            originals.add(level.getBlockState(pos));
        }
        if (!activate(helper, level, 94L)) {
            return;
        }
        try {
            level.setBlock(center, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(east, Blocks.WATER.defaultBlockState(), 2);
            level.setBlock(up, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(north, Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, false), 2);
            level.setBlock(below, Blocks.AIR.defaultBlockState(), 2);
            double unit = LiquidGeometry.fullVolume();
            FluidContent full = WorldgenWaterBaseline.sourceCell(table, water, 300.0, unit);
            FluidContent eastCell = LiquidTransfer.split(table, full, unit * 0.75).portion();
            FluidContent upCell = LiquidTransfer.split(table, full, unit * 0.5).portion();
            FluidContent northCell = LiquidTransfer.split(table, full, unit * 0.25).portion();
            FluidServerRuntime.commit(level, Map.of(east, eastCell, up, upCell, north, northCell));
            level.setBlock(center, Blocks.SPONGE.defaultBlockState(), 3);
            BlockState spongeState = level.getBlockState(center);
            if (!spongeState.is(Blocks.WET_SPONGE)) {
                helper.fail("sponge did not become wet: " + spongeState);
                return;
            }
            double absorbed = VolumeModel.volume(table, FluidServerRuntime.cell(level, center));
            double eastVolume = VolumeModel.volume(table, FluidServerRuntime.cell(level, east));
            double upVolume = VolumeModel.volume(table, FluidServerRuntime.cell(level, up));
            double northVolume = VolumeModel.volume(table, FluidServerRuntime.cell(level, north));
            if (Math.abs(absorbed - unit) > 1.0e-9
                    || Math.abs(eastVolume - unit * 0.5) > 1.0e-9
                    || upVolume > 1.0e-9 || northVolume > 1.0e-9) {
                helper.fail("sponge absorption mismatch absorbed=" + absorbed
                        + " east=" + eastVolume + " up=" + upVolume + " north=" + northVolume);
                return;
            }
            if (level.getBlockState(north).getValue(BlockStateProperties.WATERLOGGED)) {
                helper.fail("absorbed waterlogged stairs still marked waterlogged");
                return;
            }
            double total = absorbed + eastVolume + upVolume + northVolume;
            if (Math.abs(total - unit * 1.5) > 1.0e-9) {
                helper.fail("sponge absorption changed total volume: " + total);
                return;
            }
            level.setBlock(center, Blocks.AIR.defaultBlockState(), 3);
            FluidServerRuntime.tick(level);
            double released = VolumeModel.volume(table, FluidServerRuntime.cell(level, below));
            double after = 0.0;
            for (FluidContent content : FluidServerRuntime.snapshot(level).values()) {
                after += VolumeModel.volume(table, content);
            }
            if (Math.abs(released - unit) > 1.0e-9 || Math.abs(after - unit * 1.5) > 1.0e-9) {
                helper.fail("broken wet sponge release mismatch released=" + released
                        + " total=" + after);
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

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_fluidV1Sponge")
    public static void spongeDoesNotAbsorbAcrossAirGap(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        BlockPos center = helper.absolutePos(new BlockPos(1, 2, 1));
        BlockPos east = center.east();
        BlockPos far = east.east();
        List<BlockPos> touched = List.of(center, east, far);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos pos : touched) {
            originals.add(level.getBlockState(pos));
        }
        if (!activate(helper, level, 95L)) {
            return;
        }
        try {
            level.setBlock(center, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(east, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(far, Blocks.WATER.defaultBlockState(), 2);
            double unit = LiquidGeometry.fullVolume();
            FluidContent full = WorldgenWaterBaseline.sourceCell(table, water, 300.0, unit);
            FluidServerRuntime.commit(level, Map.of(far, full));
            level.setBlock(center, Blocks.SPONGE.defaultBlockState(), 3);
            double kept = VolumeModel.volume(table, FluidServerRuntime.cell(level, far));
            if (!level.getBlockState(center).is(Blocks.SPONGE)
                    || Math.abs(kept - unit) > 1.0e-9
                    || !FluidServerRuntime.cell(level, center).empty()) {
                helper.fail("sponge absorbed across air gap state="
                        + level.getBlockState(center) + " far=" + kept);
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
