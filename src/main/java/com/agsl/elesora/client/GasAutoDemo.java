package com.agsl.elesora.client;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.field.FieldDebugPayload;

/**
 * Headless-ish verification harness: {@code ELESORA_GASDEMO=1} clears gas, spawns the demo
 * cloud, turns on the field HUD and records screenshots plus the HUD text so the plume can be
 * checked without a human at the keyboard.
 */
@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class GasAutoDemo {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final boolean ENABLED = System.getenv("ELESORA_GASDEMO") != null
            || System.getenv("ELESORA_GAUGEDEMO") != null;
    private static final boolean COMPARE = System.getenv("ELESORA_GASCOMPARE") != null;
    private static final boolean GAUGE = System.getenv("ELESORA_GAUGEDEMO") != null;
    private static int ticks = -1;

    private GasAutoDemo() {
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!ENABLED) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            return;
        }
        ticks++;
        if (GAUGE) {
            gaugeDemo(minecraft);
            return;
        }
        if (ticks == 20) {
            minecraft.player.connection.sendCommand("time set noon");
        }
        if (ticks == 30) {
            minecraft.player.connection.sendCommand("elesora gas clear");
        }
        if (ticks == 40) {
            minecraft.player.connection.sendCommand(COMPARE ? "elesora gas compare"
                    : "elesora gas demo");
        }
        if (ticks == 50) {
            minecraft.player.connection.sendCommand("elesora field debug 8");
        }
        if (ticks == 60 || ticks == 100 || ticks == 160 || ticks == 240 || ticks == 340) {
            StringBuilder text = new StringBuilder();
            for (FieldDebugPayload.Label label : FieldDebugRenderer.labels()) {
                if (text.length() > 0) {
                    text.append(" | ");
                }
                text.append(label.text());
            }
            LOGGER.info("gas demo t={} volumeCells={} labels=[{}]", ticks,
                    GasVolumeState.cells().size(), text);
        }
        if (ticks == 70 || ticks == 150 || ticks == 340) {
            Screenshot.grab(minecraft.gameDirectory, minecraft.getMainRenderTarget(),
                    message -> LOGGER.info("gas demo screenshot: {}", message.getString()));
        }
        if (ticks == 420) {
            LOGGER.info("gas demo finished, stopping client");
            minecraft.stop();
        }
    }

    /** UV/placement check: one row of every tier on a wall, plus the held item. */
    private static void gaugeDemo(Minecraft minecraft) {
        if (ticks == 15) {
            minecraft.player.connection.sendCommand("gamerule sendCommandFeedback false");
        }
        if (ticks == 20) {
            minecraft.player.connection.sendCommand("tp @s ~ ~ ~ 0 -20");
        }
        if (ticks == 25) {
            minecraft.player.connection.sendCommand("time set noon");
        }
        if (ticks >= 30 && ticks < 40) {
            int tier = (ticks - 30) % 5;
            int x = tier - 2;
            if (ticks < 35) {
                minecraft.player.connection.sendCommand("setblock ~" + x + " ~1 ~4 minecraft:stone");
                minecraft.player.connection.sendCommand("setblock ~" + x
                        + " ~1 ~3 elesora:thermometer[facing=north,tier=" + tier + "]");
            } else {
                minecraft.player.connection.sendCommand("setblock ~" + x + " ~2 ~4 minecraft:stone");
                minecraft.player.connection.sendCommand("setblock ~" + x
                        + " ~2 ~3 elesora:pressure_gauge[facing=north,tier=" + tier + "]");
            }
        }
        if (ticks == 40) {
            minecraft.player.connection.sendCommand("setblock ~3 ~-1 ~3 minecraft:stone");
            minecraft.player.connection.sendCommand(
                    "setblock ~3 ~ ~3 elesora:thermometer[facing=up,rotation=1,tier=2]");
            minecraft.player.connection.sendCommand("setblock ~-3 ~3 ~3 minecraft:stone");
            minecraft.player.connection.sendCommand(
                    "setblock ~-3 ~2 ~3 elesora:pressure_gauge[facing=down,rotation=1,tier=2]");
        }
        if (ticks == 44) {
            minecraft.player.connection.sendCommand(
                    "execute positioned ~ ~2 ~2 run elesora gas red 32");
        }
        if (ticks == 50) {
            minecraft.player.connection.sendCommand("give @s elesora:thermometer");
            minecraft.player.getInventory().selected = 0;
        }
        if (ticks == 60 || ticks == 100) {
            Screenshot.grab(minecraft.gameDirectory, minecraft.getMainRenderTarget(),
                    message -> LOGGER.info("gauge demo screenshot: {}", message.getString()));
        }
        if (ticks == 420) {
            LOGGER.info("gauge demo finished, stopping client");
            minecraft.stop();
        }
    }
}
