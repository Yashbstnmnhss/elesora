package com.agsl.elesora.materialize.liquid;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.common.SoundAction;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.fluids.FluidType;

public class SubstanceFluidType extends FluidType {
    public SubstanceFluidType() {
        super(Properties.create()
                .descriptionId("fluid_type.elesora.substance")
                .canConvertToSource(false)
                .canSwim(false)
                .supportsBoating(false));
    }

    private static SoundEvent resolve(SoundAction action) {
        String key = action == SoundActions.BUCKET_FILL ? "bucket_fill"
                : action == SoundActions.BUCKET_EMPTY ? "bucket_empty"
                : action == SoundActions.FLUID_VAPORIZE ? "vaporize"
                : action == SoundActions.CAULDRON_DRIP ? "cauldron_drip"
                : "";
        if (key.isEmpty()) {
            return null;
        }
        ResourceLocation id = ResourceLocation.tryParse(FluidRules.get().sound(key));
        if (id == null) {
            return null;
        }
        return BuiltInRegistries.SOUND_EVENT.getOptional(id).orElse(null);
    }

    @Override
    public int getDensity() {
        return FluidRules.get().anchor("neutral").density();
    }

    @Override
    public int getViscosity() {
        return FluidRules.get().anchor("neutral").viscosity();
    }

    @Override
    public int getTemperature() {
        return FluidRules.get().anchor("neutral").temperature();
    }

    @Override
    public int getLightLevel() {
        return FluidRules.get().anchor("neutral").light();
    }

    @Override
    public int getDensity(FluidState state, BlockAndTintGetter level, BlockPos pos) {
        return LiquidProbe.properties(level, pos).density();
    }

    @Override
    public int getViscosity(FluidState state, BlockAndTintGetter level, BlockPos pos) {
        return LiquidProbe.properties(level, pos).viscosity();
    }

    @Override
    public int getTemperature(FluidState state, BlockAndTintGetter level, BlockPos pos) {
        return LiquidProbe.properties(level, pos).temperature();
    }

    @Override
    public int getLightLevel(FluidState state, BlockAndTintGetter level, BlockPos pos) {
        return LiquidProbe.properties(level, pos).light();
    }

    @Override
    public double motionScale(Entity entity) {
        if (entity == null) {
            return FluidRules.get().motionBase();
        }
        return LiquidProbe.properties(entity.level(), entity.blockPosition()).motionScale();
    }

    @Override
    public float getFallDistanceModifier(Entity entity) {
        if (entity == null) {
            return FluidRules.get().fallDamageBase();
        }
        LiquidProperties properties = LiquidProbe.properties(entity.level(), entity.blockPosition());
        return Math.min(1.0F, Math.max(0.0F,
                FluidRules.get().fallDamageBase()
                        + properties.viscosity() * FluidRules.get().fallDamageCohesion() / 1000.0F));
    }

    @Override
    public boolean canSwim(Entity entity) {
        return FluidRules.get().canSwim();
    }

    @Override
    public boolean supportsBoating(Boat boat) {
        return FluidRules.get().canSwim();
    }

    @Override
    public boolean canDrownIn(LivingEntity entity) {
        return FluidRules.get().canDrown();
    }

    @Override
    public SoundEvent getSound(SoundAction action) {
        return resolve(action);
    }

    @Override
    public SoundEvent getSound(Player player, BlockGetter level, BlockPos pos, SoundAction action) {
        return resolve(action);
    }
}
