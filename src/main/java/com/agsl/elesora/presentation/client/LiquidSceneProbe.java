package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.materialize.liquid.presentation.LiquidFieldPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.List;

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
            target = new BlockPos(base.getX(), 150, base.getZ());
            minecraft.player.setPos(target.getX() + 0.5, target.getY(), target.getZ() + 0.5);
            minecraft.player.connection.sendCommand("time set day");
            minecraft.player.connection.sendCommand("weather clear");
            minecraft.player.connection.sendCommand("gamerule doDaylightCycle false");
            minecraft.player.connection.sendCommand("effect give @s night_vision 99999 0 true");
            Elesora.LOGGER.info("liquid scene: moved to lit surface {}", target);
        }
        if (ticks == 55) {
            minecraft.player.connection.sendCommand("elesora debugscene " + target.getX()
                    + " " + target.getY() + " " + target.getZ() + " 6");
            Elesora.LOGGER.info("liquid scene: debug scene at {}", target);
        }
        if (ticks >= 60 && ticks < 165 && target != null) {
            minecraft.player.setPos(target.getX() + 0.5, target.getY() + 1.0,
                    target.getZ() + 0.5);
            minecraft.player.setXRot(90.0F);
            minecraft.player.setYRot(0.0F);
        }
        if (ticks >= 165 && target != null) {
            minecraft.player.setPos(target.getX() + 2.0, target.getY() + 1.5,
                    target.getZ() + 2.0);
            minecraft.player.setXRot(45.0F);
            minecraft.player.setYRot(135.0F);
        }
        if (ticks == 100 && target != null) {
            BlockState state = minecraft.level.getBlockState(target);
            Elesora.LOGGER.info("liquid scene: client waterlogged={}",
                    state.hasProperty(BlockStateProperties.WATERLOGGED)
                            && state.getValue(BlockStateProperties.WATERLOGGED));
            List<LiquidFieldPayload.Cell> cells = LiquidFieldState.cells();
            Elesora.LOGGER.info("liquid scene: client cells={}", cells.size());
            for (LiquidFieldPayload.Cell cell : cells) {
                Elesora.LOGGER.info("liquid scene: cell {} {} {} layers={} tints={}",
                        cell.x(), cell.y(), cell.z(), cell.layers().size(),
                        cell.layers().stream()
                                .map(layer -> Integer.toHexString(layer.tint()))
                                .toList());
            }
        }
        if (ticks == 150) {
            Screenshot.grab(minecraft.gameDirectory, "liquid_scene_a.png",
                    minecraft.getMainRenderTarget(), message -> {
                    });
            Elesora.LOGGER.info("liquid scene: screenshot a requested");
        }
        if (ticks == 170) {
            Screenshot.grab(minecraft.gameDirectory, "liquid_scene_b.png",
                    minecraft.getMainRenderTarget(), message -> {
                    });
            Elesora.LOGGER.info("liquid scene: screenshot b requested");
        }
        if (ticks == 200 && System.getenv("ELESORA_SCENE_EXIT") != null) {
            Elesora.LOGGER.info("liquid scene: exit requested");
            minecraft.stop();
        }
    }
}
