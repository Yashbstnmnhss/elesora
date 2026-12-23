package com.agsl.elesora.materialize.liquid.compat;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.ContentLedger;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.world.CauldronWater;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.liquid.world.LiquidGeometry;
import com.agsl.elesora.materialize.liquid.world.LiquidTransfer;
import com.agsl.elesora.materialize.liquid.world.WaterSpecies;
import com.agsl.elesora.materialize.liquid.world.WorldgenWaterBaseline;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;

public final class CauldronWeatherCompat {
    private static final float RAIN_FILL_CHANCE = 0.05F;

    private CauldronWeatherCompat() {
    }

    public static boolean handleRain(ServerLevel level, BlockPos pos, BlockState state,
                                     Biome.Precipitation precipitation) {
        if (level == null || pos == null || state == null
                || !FluidServerRuntime.active(level)) {
            return false;
        }
        if (precipitation != Biome.Precipitation.RAIN || !CauldronWater.isWaterCauldron(state)) {
            return false;
        }
        if (level.random.nextFloat() >= RAIN_FILL_CHANCE) {
            return true;
        }
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            return true;
        }
        FluidContent current = FluidServerRuntime.cell(level, pos);
        double full = LiquidGeometry.fullVolume();
        double thisUnit = CauldronWater.unit();
        double free = full - VolumeModel.volume(table, current);
        if (free + 1.0e-9 < thisUnit) {
            return true;
        }
        double temperature = FluidRules.get().temperature();
        FluidContent portion = WorldgenWaterBaseline.sourceCell(table, water, temperature, thisUnit);
        if (portion.empty()) {
            return true;
        }
        FluidContent next = LiquidTransfer.credit(table, current, portion, full);
        if (next == null) {
            return true;
        }
        FluidServerRuntime.commit(level, Map.of(pos, next));
        ContentLedger.addEnvironment(level, water, -portion.totalMoles(), -thisUnit);
        return true;
    }
}
