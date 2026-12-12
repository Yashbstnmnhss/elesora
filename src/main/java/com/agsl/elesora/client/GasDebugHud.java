package com.agsl.elesora.client;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.field.FieldDebugPayload;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class GasDebugHud {
    private GasDebugHud() {
    }

    @SubscribeEvent
    public static void onRender(RenderGuiEvent.Post event) {
        List<FieldDebugPayload.Label> labels = FieldDebugRenderer.labels();
        int volume = GasVolumeState.visibleCount();
        if (labels.isEmpty() && volume == 0) {
            return;
        }
        GuiGraphics graphics = event.getGuiGraphics();
        Minecraft minecraft = Minecraft.getInstance();
        int y = 8;
        graphics.drawString(minecraft.font, "gas volume: " + volume + " cells", 8, y,
                0xFF9BD7FF, true);
        y += 12;
        for (int i = 0; i < Math.min(7, labels.size()); i++) {
            FieldDebugPayload.Label label = labels.get(i);
            graphics.drawString(minecraft.font, label.text(), 8, y,
                    0xFF000000 | label.color(), true);
            y += 10;
        }
    }
}
