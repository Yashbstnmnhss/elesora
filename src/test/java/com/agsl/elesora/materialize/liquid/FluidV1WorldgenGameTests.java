package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.world.LiquidGeometry;
import com.agsl.elesora.materialize.liquid.world.WaterSpecies;
import com.agsl.elesora.materialize.liquid.world.WorldgenWaterInitializer;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class FluidV1WorldgenGameTests {
    private FluidV1WorldgenGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "serial_fluidV1Worldgen")
    public static void worldgenScanCreatesFiniteSourceFlowingAndWaterloggedCells(
            GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            helper.fail("no element table");
            return;
        }
        CompositionData water = WaterSpecies.fromRules();
        if (water.empty()) {
            helper.fail("water species unresolved from rules anchor");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos source = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos flowing = source.below();
        BlockPos stairs = source.above();
        BlockPos air = source.above().above();
        List<BlockPos> touched = List.of(source, flowing, stairs, air);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos pos : touched) {
            originals.add(level.getBlockState(pos));
        }
        try {
            level.setBlock(source, Blocks.WATER.defaultBlockState(), 2);
            level.setBlock(flowing, Blocks.WATER.defaultBlockState()
                    .setValue(LiquidBlock.LEVEL, 6), 2);
            level.setBlock(stairs, Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, true), 2);
            level.setBlock(air, Blocks.AIR.defaultBlockState(), 2);
            ChunkPos chunk = new ChunkPos(source);
            Map<BlockPos, FluidContent> cells = WorldgenWaterInitializer.scanChunk(
                    level, table, water, chunk);
            FluidContent sourceCell = cells.get(source);
            FluidContent flowCell = cells.get(flowing);
            FluidContent stairCell = cells.get(stairs);
            if (sourceCell == null || flowCell == null || stairCell == null) {
                helper.fail("worldgen scan missed water cells size=" + cells.size()
                        + " hasChunk=" + level.hasChunkAt(source)
                        + " state=" + level.getBlockState(source)
                        + " fluid=" + WorldgenWaterInitializer.mainFluid()
                        + " src=" + sourceCell + " flow=" + flowCell + " stair=" + stairCell);
                return;
            }
            double full = LiquidGeometry.fullVolume();
            double sourceVolume = VolumeModel.volume(table, sourceCell);
            if (Math.abs(sourceVolume - full) > 1.0e-9) {
                helper.fail("source cell volume " + sourceVolume + " expected " + full);
                return;
            }
            double flowVolume = VolumeModel.volume(table, flowCell);
            if (Math.abs(flowVolume - full * 0.25) > 1.0e-9) {
                helper.fail("flowing cell volume " + flowVolume + " expected " + full * 0.25);
                return;
            }
            double stairVolume = VolumeModel.volume(table, stairCell);
            if (!(stairVolume > 0.0) || !(stairVolume < full)) {
                helper.fail("waterlogged cell volume not partial void: " + stairVolume);
                return;
            }
            if (cells.containsKey(air)) {
                helper.fail("air produced a liquid cell");
                return;
            }
            helper.succeed();
        } finally {
            for (int index = 0; index < touched.size(); index++) {
                level.setBlock(touched.get(index), originals.get(index), 2);
            }
        }
    }
}
