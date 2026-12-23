package com.agsl.elesora.materialize.liquid.compat;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmBlock;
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
public final class FluidV1FarmlandGameTests {
    private FluidV1FarmlandGameTests() {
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

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_fluidV1Farmland")
    public static void farmlandHydratesFromFiniteWaterCell(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        BlockPos farm = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos source = farm.east(3);
        List<BlockPos> touched = List.of(farm, farm.above(), source);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos pos : touched) {
            originals.add(level.getBlockState(pos));
        }
        if (!activate(helper, level, 96L)) {
            return;
        }
        try {
            level.setWeatherParameters(20000000, 0, false, false);
            level.setBlock(farm, Blocks.FARMLAND.defaultBlockState()
                    .setValue(FarmBlock.MOISTURE, 0), 2);
            level.setBlock(farm.above(), Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(source, Blocks.WATER.defaultBlockState(), 2);
            double full = LiquidGeometry.fullVolume();
            FluidContent cell = WorldgenWaterBaseline.sourceCell(table, water, 300.0, full);
            FluidServerRuntime.commit(level, Map.of(source, cell));
            level.getBlockState(farm).randomTick(level, farm, RandomSource.create(7L));
            int moisture = level.getBlockState(farm).getValue(BlockStateProperties.MOISTURE);
            if (moisture != 7) {
                helper.fail("farmland did not hydrate from finite water cell, moisture="
                        + moisture + " water=" + level.getBlockState(source));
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

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_fluidV1Farmland")
    public static void farmlandHydratesFromWaterloggedStairsCell(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        BlockPos farm = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos stairs = farm.east(2);
        List<BlockPos> touched = List.of(farm, farm.above(), stairs);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos pos : touched) {
            originals.add(level.getBlockState(pos));
        }
        if (!activate(helper, level, 97L)) {
            return;
        }
        try {
            level.setWeatherParameters(20000000, 0, false, false);
            level.setBlock(farm, Blocks.FARMLAND.defaultBlockState()
                    .setValue(FarmBlock.MOISTURE, 0), 2);
            level.setBlock(farm.above(), Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(stairs, Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, false), 2);
            double capacity = LiquidGeometry.capacity(level.getBlockState(stairs), level, stairs);
            FluidContent cell = WorldgenWaterBaseline.sourceCell(table, water, 300.0, capacity);
            FluidServerRuntime.commit(level, Map.of(stairs, cell));
            if (!level.getBlockState(stairs).getValue(BlockStateProperties.WATERLOGGED)) {
                helper.fail("stairs cell did not project waterlogged: " + level.getBlockState(stairs));
                return;
            }
            level.getBlockState(farm).randomTick(level, farm, RandomSource.create(8L));
            int moisture = level.getBlockState(farm).getValue(BlockStateProperties.MOISTURE);
            if (moisture != 7) {
                helper.fail("farmland did not hydrate from waterlogged stairs, moisture="
                        + moisture + " stairs=" + level.getBlockState(stairs));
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
