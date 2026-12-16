package com.agsl.elesora.container;

import com.agsl.elesora.Elesora;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Consumer;

public final class ContainerSpace {
    private static volatile Consumer<String> notice = Elesora.LOGGER::warn;

    public enum Scan {
        CREATED,
        RESTORED,
        FAILED
    }

    private ContainerSpace() {
    }

    public static String of(BlockPos pos) {
        return "cell:" + pos.asLong();
    }

    public static BlockPos posOf(String id) {
        if (id == null || !id.startsWith("cell:")) {
            return null;
        }
        try {
            return BlockPos.of(Long.parseLong(id.substring("cell:".length())));
        } catch (NumberFormatException error) {
            return null;
        }
    }

    public static boolean isContainer(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof ContainerBlock) {
            return true;
        }
        return ContainerResolver.resolve(BuiltInRegistries.BLOCK.getKey(state.getBlock())).isPresent();
    }

    public static Scan scan(ServerLevel level, BlockPos pos, String stored) {
        String current = of(pos);
        if (!isContainer(level, pos)) {
            return Scan.FAILED;
        }
        if (stored == null || stored.isEmpty() || stored.equals(current)) {
            return stored == null || stored.isEmpty() ? Scan.CREATED : Scan.RESTORED;
        }
        return Scan.FAILED;
    }

    public static void warn(String message) {
        notice.accept(message);
    }

    public static void setNotice(Consumer<String> value) {
        notice = value == null ? Elesora.LOGGER::warn : value;
    }

    public static void resetNotice() {
        notice = Elesora.LOGGER::warn;
    }
}
