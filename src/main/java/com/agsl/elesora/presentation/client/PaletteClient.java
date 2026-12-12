package com.agsl.elesora.presentation.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

import com.agsl.elesora.Elesora;

@EventBusSubscriber(modid = Elesora.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class PaletteClient {
    private PaletteClient() {
    }

    @SubscribeEvent
    public static void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new PaletteReloadListener());
    }
}
