package com.agsl.elesora.presentation.client.mixin;

import com.agsl.elesora.content.ModFluids;
import com.agsl.elesora.materialize.liquid.LiquidEntitySupport;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.presentation.client.ClientLiquidEntitySupport;
import it.unimi.dsi.fastutil.objects.Object2DoubleMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.Boat;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.fluids.FluidType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class EntityLiquidClientMixin {
    @Shadow
    protected Object2DoubleMap<FluidType> forgeFluidTypeHeight;

    @Shadow
    private FluidType forgeFluidTypeOnEyes;

    @Inject(method = "updateFluidHeightAndDoFluidPushing()V", at = @At("RETURN"))
    private void elesora$includeClientLiquidDepth(CallbackInfo callback) {
        Entity entity = (Entity) (Object) this;
        if (!(entity.level() instanceof ClientLevel level)) {
            return;
        }
        double depth = LiquidEntitySupport.depth(entity.getBoundingBox().deflate(0.001),
                pos -> ClientLiquidEntitySupport.surface(level, pos));
        if (depth > 0.0) {
            FluidType type = ModFluids.SUBSTANCE_TYPE.get();
            forgeFluidTypeHeight.put(type, Math.max(depth, forgeFluidTypeHeight.getDouble(type)));
            double water = LiquidEntitySupport.depth(entity.getBoundingBox().deflate(0.001),
                    pos -> ClientLiquidEntitySupport.waterSurface(level, pos));
            if (water > 0.0) {
                FluidType vanilla = NeoForgeMod.WATER_TYPE.value();
                forgeFluidTypeHeight.put(vanilla, Math.max(water, forgeFluidTypeHeight.getDouble(vanilla)));
            }
        }
    }

    @Inject(method = "updateFluidOnEyes", at = @At("RETURN"))
    private void elesora$includeClientEyeLiquid(CallbackInfo callback) {
        Entity entity = (Entity) (Object) this;
        if (!(entity.level() instanceof ClientLevel level) || !forgeFluidTypeOnEyes.isAir()) {
            return;
        }
        if (entity.getVehicle() instanceof Boat boat && !boat.isUnderWater()
                && boat.getBoundingBox().maxY >= entity.getEyeY()
                && boat.getBoundingBox().minY <= entity.getEyeY()) {
            return;
        }
        if (LiquidEntitySupport.coversEye(entity.getEyePosition(),
                pos -> ClientLiquidEntitySupport.surface(level, pos))) {
            forgeFluidTypeOnEyes = LiquidEntitySupport.coversEye(entity.getEyePosition(),
                    pos -> ClientLiquidEntitySupport.waterSurface(level, pos))
                    ? NeoForgeMod.WATER_TYPE.value() : ModFluids.SUBSTANCE_TYPE.get();
        }
    }

    @Inject(method = "updateSwimming", at = @At("TAIL"))
    private void elesora$startClientFieldSwimming(CallbackInfo callback) {
        Entity entity = (Entity) (Object) this;
        if (!(entity.level() instanceof ClientLevel level) || entity.isSwimming()
                || !entity.isSprinting() || entity.isPassenger() || !FluidRules.get().canSwim()) {
            return;
        }
        FluidType type = ModFluids.SUBSTANCE_TYPE.get();
        if ((forgeFluidTypeOnEyes == type || forgeFluidTypeOnEyes == NeoForgeMod.WATER_TYPE.value())
                && forgeFluidTypeHeight.getDouble(type) > 0.0
                && LiquidEntitySupport.coversEye(entity.getEyePosition(),
                pos -> ClientLiquidEntitySupport.surface(level, pos))) {
            entity.setSwimming(true);
        }
    }
}
