package com.agsl.elesora.presentation.client.mixin;

import com.agsl.elesora.presentation.client.ClientLiquidBoatSupport;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.vehicle.Boat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Boat.class)
public abstract class BoatLiquidClientMixin {
    @Shadow
    private double waterLevel;

    @Inject(method = "checkInWater", at = @At("RETURN"), cancellable = true)
    private void elesora$includeClientLiquidField(CallbackInfoReturnable<Boolean> result) {
        Boat boat = (Boat) (Object) this;
        if (!(boat.level() instanceof ClientLevel level)) {
            return;
        }
        double surface = ClientLiquidBoatSupport.surface(level, boat.getBoundingBox());
        if (surface > boat.getBoundingBox().minY) {
            waterLevel = Math.max(waterLevel, surface);
            result.setReturnValue(true);
        }
    }

    @Inject(method = "getWaterLevelAbove", at = @At("RETURN"), cancellable = true)
    private void elesora$clientFieldSurfaceAbove(CallbackInfoReturnable<Float> result) {
        Boat boat = (Boat) (Object) this;
        if (boat.level() instanceof ClientLevel level) {
            double surface = ClientLiquidBoatSupport.surface(level, boat.getBoundingBox());
            if (surface > boat.getBoundingBox().minY) {
                result.setReturnValue((float) Math.max(waterLevel, surface));
            }
        }
    }

    @Inject(method = "isUnderwater", at = @At("RETURN"), cancellable = true)
    private void elesora$clientFieldAboveBoat(CallbackInfoReturnable<Boat.Status> result) {
        Boat boat = (Boat) (Object) this;
        if (result.getReturnValue() == null && boat.level() instanceof ClientLevel level) {
            double height = boat.getBoundingBox().maxY + 0.001;
            if (ClientLiquidBoatSupport.surfaceAtHeight(level, boat.getBoundingBox(), height) > height) {
                result.setReturnValue(Boat.Status.UNDER_WATER);
            }
        }
    }
}
