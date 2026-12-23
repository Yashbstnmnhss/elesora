package com.agsl.elesora.materialize.liquid.compat;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.LiquidEntitySupport;
import com.agsl.elesora.materialize.liquid.LiquidVolume;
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
public final class FluidV1EntitySupportGameTests {
    private FluidV1EntitySupportGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "serial_fluidV1Entity")
    public static void entitySurfaceReadsV1CellDepth(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            helper.fail("water species or element table missing");
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        List<BlockState> originals = new ArrayList<>(List.of(level.getBlockState(pos)));
        FluidWorldSavedData data = new FluidWorldSavedData(new LiquidWorld(),
                FluidWorldMetadata.initial(107L), null);
        FluidServerRuntime.activate(level, data, water, Set.of(water));
        try {
            FluidServerRuntime.clear(level);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            double full = LiquidGeometry.fullVolume();
            FluidContent cell = WorldgenWaterBaseline.sourceCell(table, water, 300.0, full);
            FluidServerRuntime.commit(level, Map.of(pos, cell));
            double expected = pos.getY() + LiquidVolume.renderSurfaceHeight(full);
            double surface = LiquidEntitySupport.surface(level, pos);
            double waterSurface = LiquidEntitySupport.waterSurface(level, pos);
            if (Math.abs(surface - expected) > 1.0e-9
                    || Math.abs(waterSurface - expected) > 1.0e-9) {
                helper.fail("v1 entity surface mismatch surface=" + surface
                        + " water=" + waterSurface + " expected=" + expected);
                return;
            }
            FluidServerRuntime.commit(level, Map.of(pos, FluidContent.EMPTY));
            if (Double.isFinite(LiquidEntitySupport.surface(level, pos))) {
                helper.fail("empty v1 cell still reports entity surface");
                return;
            }
            helper.succeed();
        } finally {
            FluidServerRuntime.clear(level);
            FluidServerRuntime.disable(level);
            level.setBlock(pos, originals.getFirst(), 2);
        }
    }
}
