package com.agsl.elesora;

import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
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
        if (!event.getLevel().isClientSide()) {
            return;
        }
        if (!event.getItemStack().is(ModItems.DEBUG_ANALYZER.get())) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> minecraft.setScreen(new PeriodicTableDebugScreen()));
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }
}
