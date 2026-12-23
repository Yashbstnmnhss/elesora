package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.platform.network.ClientPayloadBridge;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class ClientPayloads {
    private ClientPayloads() {
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        ClientPayloadBridge.bind(GasFog::accept, GasVolumeState::accept, BindingTooltip::accept,
                ElementTableState::accept, LiquidFieldState::accept, LiquidFieldState::accept,
                FireworkView::accept);
    }
}
