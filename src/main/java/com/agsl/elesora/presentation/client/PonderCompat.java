package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class PonderCompat {
    private static final String PONDER = "ponder";

    private PonderCompat() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        if (!ModList.get().isLoaded(PONDER)) {
            return;
        }
        event.enqueueWork(() -> {
            PonderBootstrap.register();
            Elesora.LOGGER.info("ponder: plugin registered");
        });
    }
}
