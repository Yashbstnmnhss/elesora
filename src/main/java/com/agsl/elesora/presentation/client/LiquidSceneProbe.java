package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.ContentField;
import com.agsl.elesora.materialize.liquid.presentation.LiquidFieldPayload;
import com.agsl.elesora.materialize.liquid.SubstanceLiquidBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.List;
import java.util.Map;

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
            target = new BlockPos(base.getX() + 2048, 250, base.getZ() + 2048);
            minecraft.player.setPos(target.getX() + 0.5, target.getY(), target.getZ() + 0.5);
            minecraft.player.connection.sendCommand("time set day");
            minecraft.player.connection.sendCommand("weather clear");
            minecraft.player.connection.sendCommand("gamerule doDaylightCycle false");
            minecraft.player.connection.sendCommand("effect give @s night_vision 99999 0 true");
            Elesora.LOGGER.info("liquid scene: moved to lit surface {} sea={}", target,
                    minecraft.level.getSeaLevel());
        }
        if (ticks == 80) {
            minecraft.player.connection.sendCommand("elesora debugscene " + target.getX()
                    + " " + target.getY() + " " + target.getZ() + " 10 confirm");
            Elesora.LOGGER.info("liquid scene: debug scene at {}", target);
        }
        if (ticks >= 90 && ticks < 160 && target != null) {
            minecraft.player.setPos(target.getX() + 0.5, target.getY() + 1.0,
                    target.getZ() + 0.5);
            minecraft.player.setXRot(90.0F);
            minecraft.player.setYRot(0.0F);
        }
        if (ticks >= 160 && ticks < 170 && target != null) {
            minecraft.player.setPos(target.getX() + 2.0, target.getY() + 1.5,
                    target.getZ() + 2.0);
            minecraft.player.setXRot(45.0F);
            minecraft.player.setYRot(135.0F);
        }
        if (ticks == 150 && target != null) {
            List<LiquidFieldPayload.Cell> cells = LiquidFieldState.cells();
            Elesora.LOGGER.info("liquid scene: client cells={}", cells.size());
        }
        if (ticks == 150) {
            Screenshot.grab(minecraft.gameDirectory, "liquid_scene_a.png",
                    minecraft.getMainRenderTarget(), message -> {
                    });
            Elesora.LOGGER.info("liquid scene: screenshot a requested");
        }
        if (ticks == 168) {
            Screenshot.grab(minecraft.gameDirectory, "liquid_scene_b.png",
                    minecraft.getMainRenderTarget(), message -> {
                    });
            Elesora.LOGGER.info("liquid scene: screenshot b requested");
        }
        if (ticks == 165 && minecraft.player != null) {
            minecraft.player.noPhysics = true;
        }
        if (ticks == 170 && target != null) {
            minecraft.player.setPos(target.getX() + 0.5, target.getY() + 0.7,
                    target.getZ() + 0.5);
            minecraft.player.setXRot(0.0F);
        }
        if (ticks == 185) {
            Screenshot.grab(minecraft.gameDirectory, "liquid_inside.png",
                    minecraft.getMainRenderTarget(), message -> {
                    });
            Elesora.LOGGER.info("liquid scene: screenshot inside requested");
        }
        if (ticks == 190 && target != null) {
            minecraft.player.noPhysics = false;
            minecraft.player.setPos(target.getX() + 3.0, target.getY() + 1.0,
                    target.getZ() + 3.0);
            minecraft.player.setXRot(30.0F);
            minecraft.player.setYRot(135.0F);
        }
        if (ticks == 200 && target != null) {
            minecraft.player.connection.sendCommand("setblock " + target.getX() + " "
                    + target.getY() + " " + target.getZ() + " air");
            Elesora.LOGGER.info("liquid scene: broke ledger waterlogged block at {}", target);
        }
        if (ticks == 205 && target != null) {
            logScene(minecraft, "after ledger break");
        }
        if (ticks == 210) {
            Screenshot.grab(minecraft.gameDirectory, "liquid_break.png",
                    minecraft.getMainRenderTarget(), message -> {
                    });
            Elesora.LOGGER.info("liquid scene: screenshot break requested");
        }
        if (ticks == 220 && target != null) {
            logScene(minecraft, "after flow ticks");
        }
        if (ticks == 230 && target != null) {
            minecraft.player.connection.sendCommand("setblock " + target.getX() + " "
                    + target.getY() + " " + target.getZ() + " air");
            minecraft.player.connection.sendCommand("setblock " + (target.getX() + 1) + " "
                    + target.getY() + " " + target.getZ() + " air");
            Elesora.LOGGER.info("liquid scene: broke natural waterlogged neighbour");
        }
        if (ticks == 240 && target != null) {
            logScene(minecraft, "after natural break");
        }
        if (ticks == 250) {
            Screenshot.grab(minecraft.gameDirectory, "liquid_natural_break.png",
                    minecraft.getMainRenderTarget(), message -> {
                    });
            Elesora.LOGGER.info("liquid scene: screenshot natural break requested");
        }
        if (ticks == 270 && System.getenv("ELESORA_SCENE_EXIT") != null) {
            Elesora.LOGGER.info("liquid scene: exit requested");
            minecraft.stop();
        }
    }

    private static void logScene(Minecraft minecraft, String label) {
        var server = minecraft.getSingleplayerServer();
        if (server == null || target == null) {
            return;
        }
        ServerLevel level = server.overworld();
        ContentField field = ContentField.get(level);
        StringBuilder cells = new StringBuilder();
        for (Map.Entry<BlockPos, ContentCell> entry : field.snapshot().entrySet()) {
            if (entry.getKey().distManhattan(target) <= 4 && !entry.getValue().empty()) {
                cells.append(' ').append(entry.getKey().toShortString())
                        .append('v').append(entry.getValue().volume())
                        .append('m').append(entry.getValue().totalMoles());
            }
        }
        for (BlockPos cursor : BlockPos.betweenClosed(target.offset(-4, -4, -4),
                target.offset(4, 4, 4))) {
            if (level.getBlockEntity(cursor) instanceof SubstanceLiquidBlockEntity holder) {
                ContentCell held = holder.cell();
                cells.append(' ').append(cursor.immutable().toShortString()).append("BEv")
                        .append(held.volume()).append("m").append(held.totalMoles());
            }
        }
        Elesora.LOGGER.info("liquid scene: {} cells=[{}] target={} above={} east={} "
                        + "north={} below={}", label, cells,
                level.getBlockState(target), level.getBlockState(target.above()),
                level.getBlockState(target.east()), level.getBlockState(target.north()),
                level.getBlockState(target.below()));
    }
}
