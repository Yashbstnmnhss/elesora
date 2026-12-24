package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.materialize.gas.presentation.GasHazePayload;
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

    private static float lerp(float from, float to, float amount) {
        return from + (to - from) * Math.min(1.0F, amount);
    }
}
