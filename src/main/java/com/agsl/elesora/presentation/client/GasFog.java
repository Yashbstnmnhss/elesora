package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.materialize.gas.presentation.GasHazePayload;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.level.material.FogType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class GasFog {
    private static volatile float red;
    private static volatile float green;
    private static volatile float blue;
    private static volatile float alpha;

    private GasFog() {
    }

    public static void accept(GasHazePayload payload) {
        red = payload.red();
        green = payload.green();
        blue = payload.blue();
        alpha = payload.alpha();
    }

    public static void clear() {
        red = 1.0F;
        green = 1.0F;
        blue = 1.0F;
        alpha = 0.0F;
    }

    @SubscribeEvent
    public static void color(ViewportEvent.ComputeFogColor event) {
        float strength = alpha;
        if (strength <= 0.01F) {
            return;
        }
        event.setRed(lerp(event.getRed(), red, strength));
        event.setGreen(lerp(event.getGreen(), green, strength));
        event.setBlue(lerp(event.getBlue(), blue, strength));
    }

    @SubscribeEvent
    public static void fog(ViewportEvent.RenderFog event) {
        float strength = alpha;
        if (strength <= 0.01F || event.getType() != FogType.NONE
                || event.getMode() != FogRenderer.FogMode.FOG_TERRAIN) {
            return;
        }
        float near = Math.min(event.getNearPlaneDistance(), 1.5F);
        float far = Math.min(event.getFarPlaneDistance(),
                Math.max(8.0F, 42.0F * (1.0F - strength * 0.75F)));
        event.setNearPlaneDistance(near);
        event.setFarPlaneDistance(far);
    }

    private static float lerp(float from, float to, float amount) {
        return from + (to - from) * Math.min(1.0F, amount);
    }
}
