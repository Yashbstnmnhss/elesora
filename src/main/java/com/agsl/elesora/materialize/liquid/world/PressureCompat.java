package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.ContainerRulesHolder;
import com.agsl.elesora.container.ContainerSpec;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.LiquidVapour;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Map;

public final class PressureCompat {
    private PressureCompat() {
    }

    public static int tick(ServerLevel level, ElementTable table, FluidWorldSavedData data) {
        if (level == null || table == null || data == null) {
            return 0;
        }
        int bursts = 0;
        for (Map.Entry<BlockPos, FluidContent> entry : data.world().snapshot().entrySet()) {
            BlockPos pos = entry.getKey();
            if (!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (!LiquidGeometry.sealed(state)) {
                continue;
            }
            ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            ContainerSpec spec = ContainerRulesHolder.get().specOf(blockId).orElse(null);
            if (spec == null) {
                continue;
            }
            FluidContent content = data.world().cell(pos);
            if (content.empty()) {
                continue;
            }
            double temperature = content.temperature();
            if (!(temperature > 0.0) || !Double.isFinite(temperature)) {
                continue;
            }
            double saturation = saturationPressure(table, content, temperature);
            if (!(saturation > 0.0) || !Double.isFinite(saturation)) {
                continue;
            }
            double strength = PressureModel.effectiveStrength(spec, List.of());
            double full = LiquidGeometry.fullVolume();
            double freeVolume = full > 0.0 ? full : 1.0;
            double gasConstant = Math.max(1.0e-6,
                    FluidRules.get().v1().interaction().gasConstant());
            double gasMoles = saturation * freeVolume / (gasConstant * temperature);
            double volume = VolumeModel.volume(table, content);
            PressureModel.BurstPlan plan = PressureModel.assess(table, content, strength,
                    gasMoles, temperature, freeVolume, gasConstant, volume);
            if (!plan.burst()) {
                continue;
            }
            FluidContent released = plan.released();
            if (released.empty()) {
                continue;
            }
            if (FluidServerRuntime.spill(level, pos, released)) {
                bursts++;
            }
            if (!plan.pending().empty()) {
                data.commit(Map.of(pos, plan.pending()));
            }
        }
        return bursts;
    }

    private static double saturationPressure(ElementTable table, FluidContent content,
                                             double temperature) {
        double pressure = 0.0;
        for (CompositionData species : content.amounts().keySet()) {
            Compound compound = CompoundGenerator.create(table, species.counts());
            if (compound == null) {
                continue;
            }
            double value = LiquidVapour.saturationPressure(compound, temperature);
            if (Double.isFinite(value) && value > pressure) {
                pressure = value;
            }
        }
        return pressure;
    }
}
