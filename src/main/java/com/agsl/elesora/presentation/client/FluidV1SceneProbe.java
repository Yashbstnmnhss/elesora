package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.presentation.LiquidFieldPayload;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.liquid.world.LiquidGeometry;
import com.agsl.elesora.materialize.liquid.world.LiquidTransfer;
import com.agsl.elesora.materialize.liquid.world.WaterSpecies;
import com.agsl.elesora.materialize.liquid.world.WorldgenWaterBaseline;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class FluidV1SceneProbe {
    private static final int SETUP_TICK = 100;
    private static final int TOP_CAMERA_START = 120;
    private static final int FIRST_CAPTURE_TICK = 170;
    private static final int SIDE_CAMERA_START = 185;
    private static final int SECOND_CAPTURE_TICK = 225;
    private static final int EXIT_TICK = 265;
    private static final int EXIT_DEADLINE = EXIT_TICK + 80;
    private static final AtomicInteger PENDING = new AtomicInteger();
    private static int ticks;
    private static boolean setupStarted;
    private static volatile boolean setupDone;
    private static volatile BlockPos center;
    private static volatile BlockPos fullPos;
    private static volatile BlockPos partialPos;
    private static volatile BlockPos stairsPos;
    private static volatile BlockPos fallTop;
    private static volatile BlockPos fallBottom;
    private static boolean flowLogged;
    private static boolean exited;

    private FluidV1SceneProbe() {
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (System.getenv("ELESORA_FLUID_V1_SCENE") == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            return;
        }
        var server = minecraft.getSingleplayerServer();
        if (server == null) {
            return;
        }
        ticks++;
        if (!setupStarted && ticks >= SETUP_TICK) {
            setupStarted = true;
            BlockPos base = minecraft.player.blockPosition();
            center = new BlockPos(base.getX(), base.getY() + 2, base.getZ());
            fullPos = center;
            partialPos = center.east(2);
            stairsPos = center.east(4);
            fallTop = center.offset(-2, 4, 0);
            fallBottom = center.offset(-2, 0, 0);
            server.execute(() -> setup(server.overworld(), minecraft));
        }
        if (setupDone) {
            minecraft.options.hideGui = true;
            minecraft.setScreen(null);
            minecraft.gui.getChat().clearMessages(true);
            minecraft.player.noPhysics = true;
        }
        if (setupDone && ticks >= TOP_CAMERA_START && ticks < SIDE_CAMERA_START) {
            setCamera(minecraft, center.getX() + 2.5, center.getY() + 5.2,
                    center.getZ() + 0.5, 90.0F, 0.0F);
        }
        if (setupDone && ticks >= SIDE_CAMERA_START && ticks < EXIT_TICK) {
            setCamera(minecraft, center.getX() + 2.5, center.getY() + 2.0,
                    center.getZ() - 5.5, 16.0F, 0.0F);
        }
        if (setupDone && ticks == FIRST_CAPTURE_TICK) {
            if (!flowLogged) {
                flowLogged = true;
                server.execute(() -> logFlow(server.overworld()));
            }
            logClientState(minecraft, "top");
            capture(minecraft, "fluid_v1_top.png");
        }
        if (setupDone && ticks == SECOND_CAPTURE_TICK) {
            logClientState(minecraft, "side");
            capture(minecraft, "fluid_v1_side.png");
        }
        if (System.getenv("ELESORA_SCENE_EXIT") != null && ticks >= EXIT_TICK
                && (PENDING.get() == 0 || ticks >= EXIT_DEADLINE) && !exited) {
            exited = true;
            Elesora.LOGGER.info("fluid v1 scene: exit requested pending={}", PENDING.get());
            server.execute(() -> cleanup(server.overworld()));
            minecraft.stop();
        }
    }

    private static void setCamera(Minecraft minecraft, double x, double y, double z,
                                  float xRot, float yRot) {
        minecraft.player.setPos(x, y, z);
        minecraft.player.setXRot(xRot);
        minecraft.player.setYRot(yRot);
    }

    private static void setup(ServerLevel level, Minecraft minecraft) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            Elesora.LOGGER.error("fluid v1 scene: missing element table or water species");
            return;
        }
        if (!FluidServerRuntime.active(level)) {
            FluidServerRuntime.enable(level, water, Set.of(water));
        }
        FluidServerRuntime.clear(level);
        level.setDayTime(6000L);
        level.setWeatherParameters(20000000, 0, false, false);
        BlockPos base = center;
        BlockPos floor = base.below();
        for (int dx = -4; dx <= 8; dx++) {
            for (int dz = -6; dz <= 4; dz++) {
                for (int dy = 0; dy <= 7; dy++) {
                    level.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 2);
                }
                if (dz >= -4 && dz <= 4) {
                    level.setBlock(floor.offset(dx, 0, dz), Blocks.STONE.defaultBlockState(), 2);
                }
            }
        }
        for (BlockPos cell : new BlockPos[]{fullPos, partialPos, stairsPos}) {
            level.setBlock(cell, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(cell.north(), Blocks.BARRIER.defaultBlockState(), 2);
            level.setBlock(cell.south(), Blocks.BARRIER.defaultBlockState(), 2);
            level.setBlock(cell.east(), Blocks.BARRIER.defaultBlockState(), 2);
            level.setBlock(cell.west(), Blocks.BARRIER.defaultBlockState(), 2);
            level.setBlock(cell.below(), Blocks.STONE.defaultBlockState(), 2);
        }
        level.setBlock(stairsPos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, false), 2);
        for (int dy = 0; dy <= 4; dy++) {
            BlockPos column = fallTop.below(dy);
            level.setBlock(column, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(column.north(), Blocks.BARRIER.defaultBlockState(), 2);
            level.setBlock(column.south(), Blocks.BARRIER.defaultBlockState(), 2);
            level.setBlock(column.east(), Blocks.BARRIER.defaultBlockState(), 2);
            level.setBlock(column.west(), Blocks.BARRIER.defaultBlockState(), 2);
        }
        level.setBlock(fallBottom.below(), Blocks.STONE.defaultBlockState(), 2);
        double fullVolume = LiquidGeometry.fullVolume();
        double temperature = FluidRules.get().anchor("neutral").temperature();
        FluidContent full = WorldgenWaterBaseline.sourceCell(table, water, temperature, fullVolume);
        FluidContent partial = LiquidTransfer.split(table, full, fullVolume * 0.5).portion();
        BlockState stairsState = level.getBlockState(stairsPos);
        double voidCapacity = LiquidGeometry.capacity(stairsState, level, stairsPos);
        FluidContent waterlogged = WorldgenWaterBaseline.sourceCell(
                table, water, temperature, voidCapacity);
        FluidServerRuntime.commit(level, Map.of(
                fullPos, full,
                partialPos, partial,
                stairsPos, waterlogged,
                fallTop, full));
        setupDone = true;
        Elesora.LOGGER.info("fluid v1 scene: setup status={} full={} partial={} stairs={} "
                        + "voidCap={} fullState={} partialState={} stairsState={}",
                FluidServerRuntime.status(level), VolumeModel.volume(table, full),
                VolumeModel.volume(table, partial), VolumeModel.volume(table, waterlogged),
                voidCapacity, level.getBlockState(fullPos), level.getBlockState(partialPos),
                level.getBlockState(stairsPos));
    }

    private static void logClientState(Minecraft minecraft, String label) {
        StringBuilder seen = new StringBuilder();
        for (LiquidFieldPayload.Cell cell : LiquidFieldState.cells()) {
            for (BlockPos pos : new BlockPos[]{fullPos, partialPos, stairsPos}) {
                if (cell.x() == pos.getX() && cell.y() == pos.getY() && cell.z() == pos.getZ()) {
                    seen.append(' ').append(pos.toShortString())
                            .append("v=").append(cell.volume())
                            .append(" water=").append(cell.water())
                            .append(" tint=#").append(String.format("%06X", cell.tint()))
                            .append(" layers=").append(cell.layers().size());
                }
            }
        }
        Elesora.LOGGER.info("fluid v1 scene: client {} cells={} stateCells={} pos={} rot={}/{} "
                        + "liquidState={} liquidState2={}",
                label, LiquidFieldState.cells().size(), seen,
                minecraft.player.blockPosition(), minecraft.player.getXRot(),
                minecraft.player.getYRot(),
                minecraft.level.getBlockState(fullPos),
                minecraft.level.getBlockState(stairsPos));
    }

    private static void capture(Minecraft minecraft, String name) {
        if (minecraft.getMainRenderTarget().width <= 0
                || minecraft.getMainRenderTarget().height <= 0
                || minecraft.getWindow().getScreenWidth() <= 0
                || minecraft.getWindow().getScreenHeight() <= 0) {
            Elesora.LOGGER.warn("fluid v1 scene: framebuffer not ready for {}", name);
            return;
        }
        PENDING.incrementAndGet();
        Screenshot.grab(minecraft.gameDirectory, name, minecraft.getMainRenderTarget(),
                message -> {
                    PENDING.decrementAndGet();
                    Elesora.LOGGER.info("fluid v1 scene: {} written: {}", name,
                            message.getString());
                });
        Elesora.LOGGER.info("fluid v1 scene: screenshot {} requested pos={} rot={}/{}",
                name, minecraft.player.blockPosition(), minecraft.player.getXRot(),
                minecraft.player.getYRot());
    }

    private static void logFlow(ServerLevel level) {
        ElementTable table = ElementTableHolder.get();
        Elesora.LOGGER.info("fluid v1 scene: flow topEmpty={} topVol={} bottomVol={} "
                        + "bottomState={} topState={} status={}",
                FluidServerRuntime.cell(level, fallTop).empty(),
                table == null ? -1.0 : VolumeModel.volume(table, FluidServerRuntime.cell(level, fallTop)),
                table == null ? -1.0 : VolumeModel.volume(table, FluidServerRuntime.cell(level, fallBottom)),
                level.getBlockState(fallBottom), level.getBlockState(fallTop),
                FluidServerRuntime.status(level));
    }

    private static void cleanup(ServerLevel level) {
        FluidServerRuntime.clear(level);
        Elesora.LOGGER.info("fluid v1 scene: cleanup status={}",
                FluidServerRuntime.status(level));
    }
}
