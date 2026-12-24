package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class TooltipSceneProbe {
    private static int ticks;
    private static ItemStack stack;

    private TooltipSceneProbe() {
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (System.getenv("ELESORA_TOOLTIP_SCENE") == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            return;
        }
        ticks++;
        if (ticks == 40) {
            stack = new ItemStack(Items.IRON_SWORD);
            BindingTooltip.forceDetails(false);
            Elesora.LOGGER.info("tooltip scene: closed state");
        }
        if (ticks == 60) {
            screenshot(minecraft, "tooltip_closed.png");
        }
        if (ticks == 80) {
            BindingTooltip.forceDetails(true);
            Elesora.LOGGER.info("tooltip scene: open state");
        }
        if (ticks == 100) {
            screenshot(minecraft, "tooltip_open.png");
        }
        if (ticks == 120 && System.getenv("ELESORA_SCENE_EXIT") != null) {
            BindingTooltip.forceDetails(false);
            Elesora.LOGGER.info("tooltip scene: exit requested");
            Thread exitThread = new Thread(() -> {
                try {
                    Thread.sleep(300);
                } catch (InterruptedException ignored) {
                }
                Runtime.getRuntime().halt(0);
            }, "elesora-probe-exit");
            exitThread.setDaemon(true);
            exitThread.start();
        }
    }

    @SubscribeEvent
    public static void render(RenderGuiEvent.Post event) {
        if (stack == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        int x = event.getGuiGraphics().guiWidth() / 2 + 20;
        int y = event.getGuiGraphics().guiHeight() / 2 - 50;
        event.getGuiGraphics().renderTooltip(minecraft.font, stack, x, y);
    }

    private static void screenshot(Minecraft minecraft, String name) {
        Screenshot.grab(minecraft.gameDirectory, name, minecraft.getMainRenderTarget(),
                message -> {
                });
        Elesora.LOGGER.info("tooltip scene: screenshot {}", name);
    }
}
