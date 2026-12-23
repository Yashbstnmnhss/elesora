package com.agsl.elesora.materialize.liquid.compat;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.ContentLedger;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.liquid.world.FluidWorldMetadata;
import com.agsl.elesora.materialize.liquid.world.FluidWorldSavedData;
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
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class FluidV1SpillGameTests {
    private FluidV1SpillGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "serial_fluidV1Spill")
    public static void unrecoverableLossEntersContentLedger(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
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
                FluidWorldMetadata.initial(122L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            for (BlockPos blockPos : touched) {
                level.setBlock(blockPos, Blocks.BARRIER.defaultBlockState(), 2);
            }
            level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            FluidContent cell = WorldgenWaterBaseline.sourceCell(table, water, 300.0, 0.5);
            double expectedVolume = VolumeModel.volume(table, cell);
            double expectedMoles = cell.totalMoles();
            FluidServerRuntime.commit(level, Map.of(pos, cell));
            double beforeVolume = ContentLedger.environmentVolume(level);
            double beforeMoles = ContentLedger.environmentMoles(level);
            boolean spilled = FluidServerRuntime.spill(level, pos, cell);
            double lostVolume = ContentLedger.environmentVolume(level) - beforeVolume;
            double lostMoles = ContentLedger.environmentMoles(level) - beforeMoles;
            if (!spilled || !FluidServerRuntime.cell(level, pos).empty()
                    || Math.abs(lostVolume - expectedVolume) > 1.0e-9
                    || Math.abs(lostMoles - expectedMoles) > 1.0e-9) {
                helper.fail("v1 spill loss mismatch spilled=" + spilled
                        + " source=" + FluidServerRuntime.cell(level, pos)
                        + " volume=" + lostVolume + " expected=" + expectedVolume
                        + " moles=" + lostMoles + " expected=" + expectedMoles);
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
