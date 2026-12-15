package com.agsl.elesora.materialize.liquid;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class LiquidImmersion {
    private LiquidImmersion() {
    }

    public static void tick(LivingEntity entity) {
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        BlockPos eye = BlockPos.containing(entity.getEyePosition());
        ContentCell cell = LiquidFieldManager.cell(level, eye);
        if (cell.empty()) {
            return;
        }
        Vec3 motion = entity.getDeltaMovement();
        FluidRules rules = FluidRules.get();
        LiquidProperties properties = LiquidProbe.properties(level, eye);
        double lift = properties.buoyancy() * 0.1;
        double vertical;
        if (entity.isSwimming() && rules.canSwim()) {
            vertical = lift;
        } else {
            vertical = Math.max(motion.y, -lift * 0.8);
        }
        double drag = rules.immersion().drag();
        entity.setDeltaMovement(motion.x * drag, vertical, motion.z * drag);
        if (rules.canDrown()) {
            entity.setAirSupply(entity.getAirSupply() - 1);
            if (entity.getAirSupply() < rules.immersion().airThreshold()) {
                entity.setAirSupply(0);
                entity.hurt(entity.damageSources().drown(), rules.immersion().drownDamage());
            }
        }
        if (entity.tickCount % 20 == 0) {
            double speed = motion.horizontalDistanceSqr();
            level.playSound(null, eye, speed > 0.003
                            ? SoundEvents.GENERIC_SWIM : SoundEvents.GENERIC_SPLASH,
                    SoundSource.PLAYERS, 0.4F, 1.2F);
            level.sendParticles(ParticleTypes.BUBBLE, entity.getX(), entity.getEyeY() - 0.2,
                    entity.getZ(), 3, 0.3, 0.2, 0.3, 0.0);
        }
    }
}
