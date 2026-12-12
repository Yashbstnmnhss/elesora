package com.agsl.elesora.presentation.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.content.GasParticles;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class GasParticleClient {
    private GasParticleClient() {
    }

    @SubscribeEvent
    public static void register(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(GasParticles.GAS.get(), GasParticle.Provider::new);
    }
}
