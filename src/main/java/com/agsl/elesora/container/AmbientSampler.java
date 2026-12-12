package com.agsl.elesora.container;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;

import com.agsl.elesora.substance.element.ElementTableHolder;

public final class AmbientSampler {
    private static final double STANDARD_TEMPERATURE = 293.0;
    private static final double TEMPERATURE_SLOPE = 40.0;
    private static final double REFERENCE_BIOME_TEMPERATURE = 0.46;

    private AmbientSampler() {
    }

    public static double temperatureFor(double biomeTemperature, boolean precipitating, boolean solid) {
        double temperature = STANDARD_TEMPERATURE
                + TEMPERATURE_SLOPE * (biomeTemperature - REFERENCE_BIOME_TEMPERATURE);
        if (precipitating) {
            temperature -= 6.0;
        }
        if (solid) {
            temperature -= 2.0;
        }
        return temperature;
    }

    public static Ambient sample(ServerLevel level, BlockPos pos) {
        var biomeHolder = level.getBiome(pos);
        Biome biome = biomeHolder.value();
        BlockState state = level.getBlockState(pos);

        double biomeTemperature = biome.getBaseTemperature();
        boolean precipitating = biome.hasPrecipitation()
                && level.isRainingAt(pos.above())
                && level.getBlockState(pos.above()).isAir();

        double temperature = STANDARD_TEMPERATURE
                + TEMPERATURE_SLOPE * (biomeTemperature - REFERENCE_BIOME_TEMPERATURE);
        if (precipitating) {
            temperature -= biome.coldEnoughToSnow(pos) ? 12.0 : 6.0;
        }
        if (state.isSolid()) {
            temperature -= 2.0;
        }

        SolventModel solvent = SolventModel.of(ElementTableHolder.get());
        double localSolvent = biome.hasPrecipitation() ? 0.35 : 0.05;
        double humidity = SolventModel.humidity(solvent.activity(temperature), localSolvent, precipitating);

        double pressure = pressureFor(level, pos);
        String atmosphere = atmosphereFor(level);

        float light = Math.max(
                level.getBrightness(LightLayer.SKY, pos),
                level.getBrightness(LightLayer.BLOCK, pos));

        return new Ambient(round(temperature), round(pressure), round(humidity), atmosphere, light);
    }

    public static double pressureFor(ServerLevel level, BlockPos pos) {
        AmbientProfile profile = AmbientProfileHolder.get();
        AmbientProfile.DimensionAmbient ambient = profile.of(level.dimension().location());
        double altitude = pos.getY() / 320.0;
        return round(Math.max(profile.minPressure(),
                ambient.pressure() * (1.0 - altitude * profile.altitudeFactor())));
    }

    public static String atmosphereFor(ServerLevel level) {
        return AmbientProfileHolder.get().of(level.dimension().location()).atmosphere();
    }

    public static double temperatureOfBiome(float baseTemperature) {
        return round(STANDARD_TEMPERATURE + TEMPERATURE_SLOPE * (baseTemperature - REFERENCE_BIOME_TEMPERATURE));
    }

    public static double humidityOfBiome(Boolean precipitation, Boolean jungle, Boolean dry) {
        double humidity = Boolean.TRUE.equals(precipitation) ? 0.60 : 0.15;
        if (Boolean.TRUE.equals(jungle)) {
            humidity += 0.25;
        }
        if (Boolean.TRUE.equals(dry)) {
            humidity -= 0.30;
        }
        return round(Math.max(0.0, Math.min(1.0, humidity)));
    }
    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
