package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class ClientConfigScreen {
    private ClientConfigScreen() {
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        ModContainer container = ModList.get().getModContainerById(Elesora.MODID).orElse(null);
        if (container != null) {
            ConfigScreen.register(container);
        }
    }
}
