package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.materialize.liquid.ContentCapacity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class NaturalWaterlogged {
    private static final int RADIUS = 16;
    private static final int LIMIT = 512;
    private static volatile List<BlockPos> positions = List.of();
    private static int ticks;

    private NaturalWaterlogged() {
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        ticks++;
        if (ticks % 20 != 0) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null) {
            positions = List.of();
            return;
        }
        BlockPos center = minecraft.player.blockPosition();
        List<BlockPos> found = new ArrayList<>();
        for (int x = -RADIUS; x <= RADIUS && found.size() < LIMIT; x++) {
            for (int y = -RADIUS; y <= RADIUS && found.size() < LIMIT; y++) {
                for (int z = -RADIUS; z <= RADIUS && found.size() < LIMIT; z++) {
                    BlockPos pos = center.offset(x, y, z);
                    if (LiquidFieldState.has(pos)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(pos);
                    if (ContentCapacity.containedVoid(state, level, pos)) {
                        found.add(pos.immutable());
                    }
                }
            }
        }
        positions = List.copyOf(found);
    }

    public static List<BlockPos> positions() {
        return positions;
    }

    public static boolean has(BlockPos pos) {
        for (BlockPos candidate : positions) {
            if (candidate.equals(pos)) {
                return true;
            }
        }
        return false;
    }

    public static void clear() {
        positions = List.of();
    }
}
