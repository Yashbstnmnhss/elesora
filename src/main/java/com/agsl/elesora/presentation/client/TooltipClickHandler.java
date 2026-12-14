package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.List;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class TooltipClickHandler {
    private TooltipClickHandler() {
    }

    @SubscribeEvent
    public static void onTooltipPre(RenderTooltipEvent.Pre event) {
        List<ClientTooltipComponent> components = event.getComponents();
        int y = event.getY() + 4;
        for (ClientTooltipComponent component : components) {
            if (component instanceof ClientDetailsHint) {
                int width = component.getWidth(event.getFont());
                int height = component.getHeight();
                DetailsSelection.hint(new DetailsSelection.Bounds(event.getX() + 4, y, width,
                        height));
                return;
            }
            y += component.getHeight();
        }
        DetailsSelection.clearHint();
    }

    @SubscribeEvent
    public static void onMousePressed(ScreenEvent.MouseButtonPressed.Pre event) {
        if (event.getButton() == 0
                && DetailsSelection.click((int) event.getMouseX(), (int) event.getMouseY())) {
            event.setCanceled(true);
        }
    }
}
