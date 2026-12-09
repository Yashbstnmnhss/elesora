package com.agsl.elesora;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import com.agsl.elesora.client.PeriodicTableDebugScreen;
import com.agsl.elesora.registration.ModItems;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class ElesoraClient {
    private ElesoraClient() {
    }

    @SubscribeEvent
    static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getItemStack().is(ModItems.DEBUG_ANALYZER.get())) {
            event.setCanceled(true);
            Minecraft.getInstance().execute(() ->
                    Minecraft.getInstance().setScreen(new PeriodicTableDebugScreen()));
        }
    }
}
