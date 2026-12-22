package com.agsl.elesora.materialize.liquid.mixin;

import com.agsl.elesora.materialize.liquid.LiquidBoatSupport;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.vehicle.Boat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Boat.class)
public abstract class BoatLiquidMixin {
    @Shadow
    private double waterLevel;

    @Inject(method = "checkInWater", at = @At("RETURN"), cancellable = true)
    private void elesora$includeLiquidField(CallbackInfoReturnable<Boolean> result) {
        Boat boat = (Boat) (Object) this;
        if (!(boat.level() instanceof ServerLevel level)) {
            return;
        }
        double surface = LiquidBoatSupport.surface(level, boat.getBoundingBox());
        if (surface > boat.getBoundingBox().minY) {
            waterLevel = Math.max(waterLevel, surface);
            result.setReturnValue(true);
        }
    }

    @Inject(method = "getWaterLevelAbove", at = @At("RETURN"), cancellable = true)
    private void elesora$fieldSurfaceAbove(CallbackInfoReturnable<Float> result) {
        Boat boat = (Boat) (Object) this;
        if (boat.level() instanceof ServerLevel level) {
            double surface = LiquidBoatSupport.surface(level, boat.getBoundingBox());
            if (surface > boat.getBoundingBox().minY) {
                result.setReturnValue((float) Math.max(waterLevel, surface));
            }
        }
    }

    @Inject(method = "isUnderwater", at = @At("RETURN"), cancellable = true)
    private void elesora$fieldAboveBoat(CallbackInfoReturnable<Boat.Status> result) {
        Boat boat = (Boat) (Object) this;
        if (result.getReturnValue() == null && boat.level() instanceof ServerLevel level) {
            double height = boat.getBoundingBox().maxY + 0.001;
            if (LiquidBoatSupport.surfaceAtHeight(level, boat.getBoundingBox(), height) > height) {
                result.setReturnValue(Boat.Status.UNDER_WATER);
            }
        }
    }
}
