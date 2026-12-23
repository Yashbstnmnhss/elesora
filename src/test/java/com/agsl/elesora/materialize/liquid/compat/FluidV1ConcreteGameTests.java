package com.agsl.elesora.materialize.liquid.compat;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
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
public final class FluidV1ConcreteGameTests {
    private FluidV1ConcreteGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "serial_fluidV1Concrete")
    public static void waterCellHardensAdjacentConcretePowder(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos waterPos = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos powder = waterPos.east();
        BlockPos dry = waterPos.west(2);
        List<BlockPos> touched = List.of(waterPos, powder, dry);
        List<BlockState> originals = new ArrayList<>(touched.size());
        for (BlockPos pos : touched) {
            originals.add(level.getBlockState(pos));
        }
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(106L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            level.setBlock(waterPos, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(powder, Blocks.WHITE_CONCRETE_POWDER.defaultBlockState(), 2);
            level.setBlock(dry, Blocks.WHITE_CONCRETE_POWDER.defaultBlockState(), 2);
            FluidContent cell = WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                    LiquidGeometry.fullVolume());
            FluidServerRuntime.commit(level, Map.of(waterPos, cell));
            if (!level.getBlockState(powder).is(Blocks.WHITE_CONCRETE)) {
                helper.fail("concrete powder next to water cell did not harden: "
                        + level.getBlockState(powder));
                return;
            }
            if (!level.getBlockState(dry).is(Blocks.WHITE_CONCRETE_POWDER)) {
                helper.fail("concrete powder two blocks away hardened: " + level.getBlockState(dry));
                return;
            }
            double volume = VolumeModel.volume(table, FluidServerRuntime.cell(level, waterPos));
            if (Math.abs(volume - LiquidGeometry.fullVolume()) > 1.0e-9) {
                helper.fail("concrete hardening changed water volume: " + volume);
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
