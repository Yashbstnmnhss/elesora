package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class LiquidSceneProbe {
    private static int ticks;
    private static BlockPos base;
    private static BlockPos target;

    private LiquidSceneProbe() {
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (System.getenv("ELESORA_LIQUID_SCENE") == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            return;
        }
        ticks++;
        if (ticks == 45) {
            base = minecraft.player.blockPosition();
            target = new BlockPos(base.getX(), 100, base.getZ());
            minecraft.player.setPos(target.getX() + 0.5, target.getY(), target.getZ() + 0.5);
            Elesora.LOGGER.info("liquid scene: moved to lit surface {}", target);
        }
        if (ticks == 55) {
            minecraft.player.connection.sendCommand("setblock " + target.getX() + " "
                    + target.getY() + " " + target.getZ() + " minecraft:oak_stairs");
            minecraft.player.connection.sendCommand("elesora liquidcell " + target.getX() + " "
                    + target.getY() + " " + target.getZ());
            Elesora.LOGGER.info("liquid scene: ledger cell at {}", target);
        }
        if (ticks >= 60 && target != null) {
            minecraft.player.setPos(target.getX() + 0.5, target.getY() + 3.0,
                    target.getZ() + 0.5);
            minecraft.player.setXRot(70.0F);
            minecraft.player.setYRot(0.0F);
        }
        if (ticks == 150) {
            Screenshot.grab(minecraft.gameDirectory, "liquid_scene_a.png",
                    minecraft.getMainRenderTarget(), message -> {
                    });
            Elesora.LOGGER.info("liquid scene: screenshot a requested");
        }
        if (ticks == 165) {
            Screenshot.grab(minecraft.gameDirectory, "liquid_scene_b.png",
                    minecraft.getMainRenderTarget(), message -> {
                    });
            Elesora.LOGGER.info("liquid scene: screenshot b requested");
        }
    }
}
