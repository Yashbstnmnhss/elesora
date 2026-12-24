package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.LiquidCalibration;
import com.agsl.elesora.materialize.liquid.LiquidProperties;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.equilibrium.InteractionModel;
import com.agsl.elesora.materialize.liquid.equilibrium.LiquidEquilibrium;
import com.agsl.elesora.materialize.liquid.presentation.LiquidFieldPayload;
import com.agsl.elesora.materialize.liquid.presentation.LiquidView;
import com.agsl.elesora.materialize.liquid.presentation.LiquidViewBuilder;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.liquid.world.LiquidGeometry;
import com.agsl.elesora.materialize.liquid.world.LiquidTransfer;
import com.agsl.elesora.materialize.liquid.world.WaterSpecies;
import com.agsl.elesora.materialize.liquid.world.WorldgenWaterBaseline;
import com.agsl.elesora.materialize.liquid.world.WorldgenWaterInitializer;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class FluidV1SceneProbe {
    private static final int SETUP_TICK = 100;
    private static final int TOP_CAMERA_START = 120;
    private static final int FIRST_CAPTURE_TICK = 170;
    private static final int SIDE_CAMERA_START = 185;
    private static final int SECOND_CAPTURE_TICK = 215;
    private static final int NATURAL_PREPARE_TICK = 225;
    private static final int NATURAL_CAMERA_START = 232;
    private static final int NATURAL_SYNC_TICK = 240;
    private static final int NATURAL_CAPTURE_TICK = 270;
    private static final int OCEAN_PREPARE_TICK = 280;
    private static final int OCEAN_CAMERA_START = 288;
    private static final int OCEAN_SYNC_TICK = 298;
    private static final int OCEAN_CAPTURE_TICK = 326;
    private static final int BUCKET_PREPARE_TICK = 336;
    private static final int BUCKET_CAMERA_START = 338;
    private static final int EXIT_TICK = 386;
    private static final int EXIT_DEADLINE = EXIT_TICK + 500;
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
    private static volatile BlockPos lateralPos;
    private static volatile BlockPos fillSourcePos;
    private static volatile BlockPos fillStairsPos;
    private static volatile BlockPos outflowStairsPos;
    private static volatile BlockPos outflowFreePos;
    private static volatile BlockPos cauldronPos;
    private static volatile BlockPos naturalPos;
    private static volatile BlockPos oceanPos;
    private static volatile BlockPos bucketPos;
    private static volatile BlockPos bucketPickupPos;
    private static volatile boolean bucketReady;
    private static volatile double bucketPlatformBefore;
    private static volatile GameType bucketOriginalMode;
    private static volatile GameType bucketOriginalClientMode;
    private static volatile long bucketPourTime;
    private static volatile long bucketInputTime;
    private static volatile long bucketCaptureTime;
    private static volatile long bucketPickupTime;
    private static boolean bucketPoured;
    private static boolean bucketServerPositioned;
    private static boolean bucketPickupServerPositioned;
    private static boolean bucketInputChecked;
    private static boolean bucketCaptured;
    private static boolean bucketPickupInput;
    private static boolean bucketPicked;
    private static boolean bucketClientRestored;
    private static boolean layersPrepared;
    private static boolean layersReady;
    private static boolean layersCaptured;
    private static volatile long layersTime;
    private static volatile BlockPos layersPos;
    private static FluidRules layersOriginalRules;
    private static boolean layersRulesOverridden;
    private static boolean interactPrepared;
    private static boolean interactReady;
    private static boolean interactPlaced;
    private static boolean interactPlacedChecked;
    private static boolean interactCreative;
    private static boolean interactBroken;
    private static boolean interactBrokenChecked;
    private static boolean interactCaptured;
    private static volatile long interactTime;
    private static volatile BlockPos interactTarget;
    private static volatile BlockPos interactWall;
    private static volatile Vec3 interactEyePos;
    private static volatile Vec3 interactAim;
    private static volatile float interactYaw;
    private static volatile float interactPitch;
    private static boolean riverPrepared;
    private static boolean riverReady;
    private static boolean riverSynced;
    private static boolean riverCaptured;
    private static volatile long riverTime;
    private static volatile BlockPos riverOrigin;
    private static volatile double riverVolumeBefore;
    private static boolean naturalRiverPrepared;
    private static boolean naturalRiverReady;
    private static boolean naturalRiverCaptured;
    private static volatile long naturalRiverTime;
    private static volatile BlockPos naturalRiverPos;
    private static volatile Vec3 naturalRiverCamera;
    private static volatile float naturalRiverPitch;
    private static volatile float naturalRiverYaw;
    private static long lastBucketTickLogged;
    private static volatile int oceanChunkX;
    private static volatile int oceanChunkZ;
    private static volatile boolean oceanReady;
    private static volatile double oceanVolumeBefore;
    private static volatile int oceanCellsBefore;
    private static volatile BlockPos bodyBoundary;
    private static volatile int bodyMinX;
    private static volatile int bodyMaxX;
    private static volatile int bodyMinZ;
    private static volatile int bodyMaxZ;
    private static volatile int bodyMinY;
    private static volatile int bodyMaxY;
    private static volatile boolean naturalReady;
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
            lateralPos = center.offset(0, 0, -3);
            fillSourcePos = center.offset(1, 0, 2);
            fillStairsPos = center.offset(2, 0, 2);
            outflowStairsPos = center.offset(-3, 0, -5);
            outflowFreePos = center.offset(-2, 0, -5);
            cauldronPos = center.offset(-2, 0, 3);
            bucketPos = center.offset(4, 3, 3);
            bucketPickupPos = center.offset(5, 0, 2);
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
                    center.getZ() - 1.5, 90.0F, 0.0F);
        }
        if (setupDone && ticks >= SIDE_CAMERA_START && ticks < NATURAL_CAMERA_START) {
            setCamera(minecraft, center.getX() + 2.5, center.getY() + 2.0,
                    center.getZ() - 6.5, 16.0F, 0.0F);
        }
        if (setupDone && naturalReady && naturalPos != null
                && ticks >= NATURAL_CAMERA_START && ticks < OCEAN_PREPARE_TICK) {
            setCamera(minecraft, naturalPos.getX() + 0.5, naturalPos.getY() + 12.0,
                    naturalPos.getZ() + 0.5, 90.0F, 0.0F);
        }
        if (setupDone && oceanReady && oceanPos != null
                && ticks >= OCEAN_CAMERA_START && ticks < BUCKET_CAMERA_START) {
            setCamera(minecraft, oceanPos.getX() + 0.5, oceanPos.getY() + 15.0,
                    oceanPos.getZ() + 0.5, 90.0F, 0.0F);
        }
        if (setupDone && bucketReady && bucketPos != null && ticks < EXIT_TICK) {
            if (bucketCaptured) {
                setCamera(minecraft, center.getX() + 7.5, center.getY(),
                        center.getZ() - 1.0, 20.0F, 0.0F);
            } else {
                setCamera(minecraft, center.getX() + 5.5, center.getY() + 3.0,
                        center.getZ(), 35.0F, 7.0F);
            }
        }
        if (setupDone && ticks == FIRST_CAPTURE_TICK) {
            if (!flowLogged) {
                flowLogged = true;
                server.execute(() -> {
                    logFlow(server.overworld());
                    logLateral(server.overworld());
                });
            }
            logClientState(minecraft, "top");
            capture(minecraft, "fluid_v1_top.png");
        }
        if (setupDone && ticks == SECOND_CAPTURE_TICK) {
            logClientState(minecraft, "side");
            capture(minecraft, "fluid_v1_side.png");
        }
        if (setupDone && ticks == NATURAL_PREPARE_TICK && !naturalReady) {
            server.execute(() -> prepareWaterbody(server.overworld(), server));
        }
        if (setupDone && ticks == NATURAL_SYNC_TICK && naturalReady && naturalPos != null) {
            server.execute(() -> syncWaterbody(server.overworld(), server));
        }
        if (setupDone && ticks == NATURAL_CAPTURE_TICK && naturalReady && naturalPos != null) {
            logClientState(minecraft, "waterbody");
            capture(minecraft, "fluid_v1_waterbody.png");
        }
        if (setupDone && ticks == OCEAN_PREPARE_TICK && !oceanReady) {
            server.execute(() -> prepareOcean(server.overworld(), server));
        }
        if (setupDone && ticks == OCEAN_SYNC_TICK && oceanReady) {
            server.execute(() -> syncOcean(server.overworld(), server));
        }
        if (setupDone && ticks == OCEAN_CAPTURE_TICK && oceanReady) {
            logClientState(minecraft, "ocean");
            capture(minecraft, "fluid_v1_ocean.png");
        }
        if (setupDone && ticks == BUCKET_PREPARE_TICK && !bucketReady) {
            server.execute(() -> prepareBucket(server.overworld(), server));
        }
        if (setupDone && bucketReady) {
            long gameTime = server.overworld().getGameTime();
            if (gameTime != lastBucketTickLogged && gameTime <= bucketPourTime + 14) {
                lastBucketTickLogged = gameTime;
                int elapsed = (int) (gameTime - bucketPourTime);
                server.execute(() -> logBucketTick(server.overworld(), elapsed));
            }
            if (bucketReady && !bucketServerPositioned && gameTime >= bucketInputTime - 2) {
                bucketServerPositioned = true;
                server.execute(() -> positionBucketPlayer(server.overworld(), server, true));
            }
            if (!bucketPoured && gameTime >= bucketInputTime) {
                bucketPoured = true;
                clientBucketInput(minecraft, true);
            }
            if (bucketPoured && !bucketInputChecked && gameTime >= bucketInputTime + 2) {
                bucketInputChecked = true;
                server.execute(() -> logBucketInputState(server.overworld(), server));
            }
            if (bucketPoured && !bucketCaptured && gameTime >= bucketCaptureTime) {
                bucketCaptured = true;
                server.execute(() -> logBucket(server.overworld(), "bucket pour"));
                logClientState(minecraft, "bucket");
                capture(minecraft, "fluid_v1_bucket.png");
            }
            if (bucketCaptured && !bucketPickupServerPositioned
                    && gameTime >= bucketPickupTime - 2) {
                bucketPickupServerPositioned = true;
                server.execute(() -> positionBucketPlayer(server.overworld(), server, false));
            }
            if (bucketCaptured && !bucketPickupInput && gameTime >= bucketPickupTime) {
                bucketPickupInput = true;
                clientBucketInput(minecraft, false);
            }
            if (bucketPickupInput && !bucketPicked && gameTime >= bucketPickupTime + 2) {
                bucketPicked = true;
                server.execute(() -> inspectBucketPickup(server.overworld(), server));
            }
            if (bucketPicked && !bucketClientRestored && bucketOriginalClientMode != null) {
                bucketClientRestored = true;
                if (minecraft.gameMode != null) {
                    minecraft.gameMode.setLocalMode(bucketOriginalClientMode);
                }
            }
            if (bucketPicked && !layersPrepared && gameTime >= bucketPickupTime + 4) {
                layersPrepared = true;
                layersTime = gameTime;
                server.execute(() -> prepareLayers(server.overworld()));
            }
            if (layersReady && layersPos != null && !layersCaptured
                    && gameTime >= layersTime + 10) {
                layersCaptured = true;
                server.execute(() -> logLayers(server.overworld()));
                logClientState(minecraft, "layers");
                capture(minecraft, "fluid_v1_layers.png");
            }
            if (bucketPicked && !interactPrepared
                    && (layersCaptured || (layersReady && layersPos == null)
                    || gameTime >= layersTime + 30)
                    && gameTime >= bucketPickupTime + 4) {
                interactPrepared = true;
                server.execute(() -> prepareInteract(server.overworld(), server));
            }
            if (interactReady) {
                if (!interactPlaced && gameTime >= interactTime + 8) {
                    interactPlaced = true;
                    clientPlaceInteract(minecraft);
                }
                if (interactPlaced && !interactPlacedChecked && gameTime >= interactTime + 13) {
                    interactPlacedChecked = true;
                    server.execute(() -> checkInteract(server.overworld(), "placed"));
                }
                if (interactPlacedChecked && !interactCreative && gameTime >= interactTime + 15) {
                    interactCreative = true;
                    if (minecraft.gameMode != null) {
                        minecraft.gameMode.setLocalMode(GameType.CREATIVE);
                    }
                    server.execute(() -> {
                        var players = server.getPlayerList().getPlayers();
                        if (!players.isEmpty()) {
                            players.getFirst().setGameMode(GameType.CREATIVE);
                        }
                    });
                }
                if (interactCreative && !interactBroken && gameTime >= interactTime + 18) {
                    interactBroken = true;
                    clientBreakInteract(minecraft);
                }
                if (interactBroken && !interactBrokenChecked && gameTime >= interactTime + 24) {
                    interactBrokenChecked = true;
                    server.execute(() -> checkInteract(server.overworld(), "broken"));
                }
                if (interactBrokenChecked && !interactCaptured && gameTime >= interactTime + 26) {
                    interactCaptured = true;
                    logClientState(minecraft, "gui interact");
                    capture(minecraft, "fluid_v1_gui_interact.png");
                }
            }
            if (bucketPicked && !riverPrepared
                    && (interactCaptured || (interactReady && interactTarget == null)
                    || (interactPrepared && gameTime >= interactTime + 40))
                    && gameTime >= bucketPickupTime + 4) {
                riverPrepared = true;
                riverTime = gameTime;
                server.execute(() -> prepareRiver(server.overworld(), server));
            }
            if (riverReady && !riverSynced && gameTime >= riverTime + 8) {
                riverSynced = true;
                server.execute(() -> syncRiver(server.overworld(), server));
            }
            if (riverReady && !riverCaptured && gameTime >= riverTime + 40) {
                riverCaptured = true;
                server.execute(() -> logRiver(server.overworld(), "river capture"));
                logClientState(minecraft, "river");
                capture(minecraft, "fluid_v1_river.png");
            }
            if (riverCaptured && !naturalRiverPrepared && gameTime >= riverTime + 46) {
                naturalRiverPrepared = true;
                naturalRiverTime = gameTime;
                server.execute(() -> prepareNaturalRiver(server.overworld(), server));
            }
            if (naturalRiverReady && naturalRiverPos != null
                    && !naturalRiverCaptured && gameTime >= naturalRiverTime + 24) {
                naturalRiverCaptured = true;
                server.execute(() -> logNaturalRiver(server.overworld()));
                logClientState(minecraft, "natural river");
                capture(minecraft, "fluid_v1_natural_river.png");
            }
        }
        if (setupDone && naturalRiverReady && naturalRiverPos != null
                && naturalRiverCamera != null && !exited) {
            setCamera(minecraft, naturalRiverCamera.x, naturalRiverCamera.y,
                    naturalRiverCamera.z, naturalRiverPitch, naturalRiverYaw);
        } else if (setupDone && layersReady && layersPos != null && !layersCaptured
                && !exited) {
            setCamera(minecraft, layersPos.getX() + 0.5, layersPos.getY() + 3.2,
                    layersPos.getZ() - 4.2, 28.0F, 0.0F);
        } else if (setupDone && interactReady && interactEyePos != null
                && !interactCaptured && !exited) {
            setCamera(minecraft, interactEyePos.x, interactEyePos.y - 1.62,
                    interactEyePos.z, interactPitch, interactYaw);
        } else if (setupDone && riverReady && riverOrigin != null && !exited) {
            setCamera(minecraft, riverOrigin.getX() + 8.5, riverOrigin.getY() + 12.0,
                    riverOrigin.getZ() - 10.0, 42.0F, 0.0F);
        }
        if (System.getenv("ELESORA_SCENE_EXIT") != null && ticks >= EXIT_TICK
                && (bucketPicked || ticks >= EXIT_DEADLINE)
                && (layersCaptured || (layersReady && layersPos == null)
                || ticks >= EXIT_DEADLINE)
                && (interactCaptured || (interactReady && interactTarget == null)
                || ticks >= EXIT_DEADLINE)
                && (riverCaptured || ticks >= EXIT_DEADLINE)
                && (naturalRiverCaptured || (naturalRiverReady && naturalRiverPos == null)
                || ticks >= EXIT_DEADLINE)
                && (PENDING.get() == 0 || ticks >= EXIT_DEADLINE) && !exited) {
            exited = true;
            Elesora.LOGGER.info("fluid v1 scene: exit requested pending={}", PENDING.get());
            server.execute(() -> cleanup(server.overworld()));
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
                level.setBlock(floor.offset(dx, 0, dz), Blocks.STONE.defaultBlockState(), 2);
            }
        }
        for (int dx = -4; dx <= 8; dx++) {
            level.setBlock(base.offset(dx, 0, -6), Blocks.BARRIER.defaultBlockState(), 2);
            level.setBlock(base.offset(dx, 0, 4), Blocks.BARRIER.defaultBlockState(), 2);
        }
        for (int dz = -6; dz <= 4; dz++) {
            level.setBlock(base.offset(-4, 0, dz), Blocks.BARRIER.defaultBlockState(), 2);
            level.setBlock(base.offset(8, 0, dz), Blocks.BARRIER.defaultBlockState(), 2);
        }
        for (BlockPos cell : new BlockPos[]{fullPos, partialPos}) {
            for (BlockPos wall : new BlockPos[]{cell, cell.north(), cell.south(),
                    cell.east(), cell.west()}) {
                level.setBlock(wall, wall.equals(cell) ? Blocks.AIR.defaultBlockState()
                        : Blocks.BARRIER.defaultBlockState(), 2);
            }
            level.setBlock(cell.below(), Blocks.STONE.defaultBlockState(), 2);
        }
        level.setBlock(stairsPos, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(stairsPos.below(), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(stairsPos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, false), 2);
        for (BlockPos wall : new BlockPos[]{stairsPos.north(), stairsPos.south(),
                stairsPos.east(), stairsPos.west()}) {
            level.setBlock(wall, Blocks.BARRIER.defaultBlockState(), 2);
        }
        for (int dy = 0; dy <= 4; dy++) {
            BlockPos column = fallTop.below(dy);
            level.setBlock(column, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(column.north(), Blocks.BARRIER.defaultBlockState(), 2);
            level.setBlock(column.south(), Blocks.BARRIER.defaultBlockState(), 2);
            level.setBlock(column.east(), Blocks.BARRIER.defaultBlockState(), 2);
            level.setBlock(column.west(), Blocks.BARRIER.defaultBlockState(), 2);
        }
        level.setBlock(fallBottom.below(), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(lateralPos, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(lateralPos.below(), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(fillSourcePos, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(fillStairsPos, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(fillSourcePos.below(), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(fillStairsPos.below(), Blocks.STONE.defaultBlockState(), 2);
        for (BlockPos wall : new BlockPos[]{fillSourcePos.north(), fillSourcePos.south(),
                fillSourcePos.west(), fillStairsPos.north(), fillStairsPos.south(),
                fillStairsPos.east()}) {
            level.setBlock(wall, Blocks.BARRIER.defaultBlockState(), 2);
        }
        level.setBlock(fillStairsPos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, false), 2);
        level.setBlock(outflowStairsPos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, false), 2);
        level.setBlock(outflowFreePos, Blocks.AIR.defaultBlockState(), 2);
        for (BlockPos wall : new BlockPos[]{outflowStairsPos.south(),
                outflowFreePos.south(), outflowFreePos.east()}) {
            level.setBlock(wall, Blocks.BARRIER.defaultBlockState(), 2);
        }
        level.setBlock(cauldronPos, Blocks.CAULDRON.defaultBlockState(), 2);
        for (BlockPos wall : new BlockPos[]{cauldronPos.north(), cauldronPos.south(),
                cauldronPos.east(), cauldronPos.west()}) {
            level.setBlock(wall, Blocks.BARRIER.defaultBlockState(), 2);
        }
        double fullVolume = LiquidGeometry.fullVolume();
        double temperature = FluidRules.get().anchor("neutral").temperature();
        FluidContent full = WorldgenWaterBaseline.sourceCell(table, water, temperature, fullVolume);
        FluidContent partial = LiquidTransfer.split(table, full, fullVolume * 0.5).portion();
        BlockState stairsState = level.getBlockState(stairsPos);
        double voidCapacity = LiquidGeometry.capacity(stairsState, level, stairsPos);
        FluidContent waterlogged = WorldgenWaterBaseline.sourceCell(
                table, water, temperature, voidCapacity);
        double outflowCapacity = LiquidGeometry.capacity(
                level.getBlockState(outflowStairsPos), level, outflowStairsPos);
        FluidContent outflowStairs = WorldgenWaterBaseline.sourceCell(
                table, water, temperature, outflowCapacity);
        FluidServerRuntime.commit(level, Map.of(
                fullPos, full,
                partialPos, partial,
                stairsPos, waterlogged,
                fallTop, full,
                lateralPos, full,
                fillSourcePos, full,
                cauldronPos, full,
                outflowStairsPos, outflowStairs));
        setupDone = true;
        Elesora.LOGGER.info("fluid v1 scene: setup status={} full={} partial={} stairs={} "
                        + "voidCap={} fullState={} partialState={} stairsState={} cauldronState={}",
                FluidServerRuntime.status(level), VolumeModel.volume(table, full),
                VolumeModel.volume(table, partial), VolumeModel.volume(table, waterlogged),
                voidCapacity, level.getBlockState(fullPos), level.getBlockState(partialPos),
                level.getBlockState(stairsPos), level.getBlockState(cauldronPos));
    }

    private static void prepareWaterbody(ServerLevel level, MinecraftServer server) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            naturalReady = true;
            Elesora.LOGGER.error("fluid v1 scene: waterbody missing table or species");
            return;
        }
        ChunkPos chunk = new ChunkPos(center);
        int originX = (chunk.x << 4) + 10;
        int originZ = (chunk.z << 4) + 2;
        int minX = originX;
        int maxX = originX + 11;
        int minZ = originZ;
        int maxZ = originZ + 8;
        int yBase = Math.min(level.getMaxBuildHeight() - 12, center.getY() + 14);
        for (int x = minX - 2; x <= maxX + 2; x++) {
            for (int z = minZ - 2; z <= maxZ + 2; z++) {
                for (int y = yBase - 1; y <= yBase + 14; y++) {
                    level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                }
                level.setBlock(new BlockPos(x, yBase - 1, z), Blocks.STONE.defaultBlockState(), 2);
            }
        }
        for (int x = minX - 1; x <= maxX + 1; x++) {
            for (int y = yBase; y <= yBase + 2; y++) {
                level.setBlock(new BlockPos(x, y, minZ - 1), Blocks.STONE.defaultBlockState(), 2);
                level.setBlock(new BlockPos(x, y, maxZ + 1), Blocks.STONE.defaultBlockState(), 2);
            }
        }
        for (int z = minZ - 1; z <= maxZ + 1; z++) {
            for (int y = yBase; y <= yBase + 2; y++) {
                level.setBlock(new BlockPos(minX - 1, y, z), Blocks.STONE.defaultBlockState(), 2);
                level.setBlock(new BlockPos(maxX + 1, y, z), Blocks.STONE.defaultBlockState(), 2);
            }
        }
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int y = yBase; y <= yBase + 2; y++) {
                    level.setBlock(new BlockPos(x, y, z), Blocks.WATER.defaultBlockState(), 2);
                }
            }
        }
        int chunkMaxX = (chunk.x << 4) + 15;
        Fluid main = WorldgenWaterInitializer.mainFluid();
        double temperature = FluidRules.get().anchor("neutral").temperature();
        Map<BlockPos, FluidContent> cells = convertWaterbody(
                level, table, water, main, temperature, minX, Math.min(maxX, chunkMaxX),
                minZ, maxZ, yBase);
        if (!cells.isEmpty()) {
            FluidServerRuntime.commit(level, cells);
        }
        bodyMinX = minX;
        bodyMaxX = maxX;
        bodyMinZ = minZ;
        bodyMaxZ = maxZ;
        bodyMinY = yBase;
        bodyMaxY = yBase + 2;
        bodyBoundary = new BlockPos(chunkMaxX, yBase + 1, (minZ + maxZ) / 2);
        naturalPos = new BlockPos((minX + maxX) / 2, yBase, (minZ + maxZ) / 2);
        naturalReady = true;
        var players = server.getPlayerList().getPlayers();
        if (!players.isEmpty()) {
            ServerPlayer player = players.getFirst();
            player.teleportTo(level, naturalPos.getX() + 0.5, yBase + 12.0,
                    naturalPos.getZ() + 0.5, 0.0F, 90.0F);
        }
        FluidContent boundaryCell = FluidServerRuntime.cell(level, bodyBoundary);
        Elesora.LOGGER.info("fluid v1 scene: waterbody setup cells={} bounds={}..{} {}..{} y={}..{} "
                        + "boundary={} boundaryVol={} boundaryState={} nextState={}",
                cells.size(), minX, maxX, minZ, maxZ, yBase, yBase + 2,
                bodyBoundary, VolumeModel.volume(table, boundaryCell),
                level.getBlockState(bodyBoundary),
                level.getBlockState(bodyBoundary.east()));
    }

    private static Map<BlockPos, FluidContent> convertWaterbody(ServerLevel level,
                                                                 ElementTable table,
                                                                 CompositionData water,
                                                                 Fluid main, double temperature,
                                                                 int fromX, int toX, int minZ,
                                                                 int maxZ, int yBase) {
        Map<BlockPos, FluidContent> cells = new TreeMap<>();
        for (int x = fromX; x <= toX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int y = yBase; y <= yBase + 2; y++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    FluidContent content = WorldgenWaterInitializer.convert(
                            level, table, water, pos, state, main, temperature);
                    if (!content.empty()) {
                        cells.put(pos, content);
                    }
                }
            }
        }
        return cells;
    }

    private static void syncWaterbody(ServerLevel level, MinecraftServer server) {
        var players = server.getPlayerList().getPlayers();
        ServerPlayer player = players.isEmpty() ? null : players.getFirst();
        if (player != null) {
            FluidServerRuntime.syncViews(level, player);
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        logWaterbody(level, table, "waterbody phase1");
        CompositionData water = WaterSpecies.fromRules();
        Fluid main = WorldgenWaterInitializer.mainFluid();
        if (water.empty() || main == null) {
            return;
        }
        double temperature = FluidRules.get().anchor("neutral").temperature();
        int chunkMaxX = Math.floorDiv(bodyBoundary.getX(), 16) * 16 + 15;
        Map<BlockPos, FluidContent> rest = convertWaterbody(
                level, table, water, main, temperature, chunkMaxX + 1, bodyMaxX,
                bodyMinZ, bodyMaxZ, bodyMinY);
        if (!rest.isEmpty()) {
            FluidServerRuntime.commit(level, rest);
        }
        if (player != null) {
            FluidServerRuntime.syncViews(level, player);
        }
        logWaterbody(level, table, "waterbody phase2");
    }

    private static void logWaterbody(ServerLevel level, ElementTable table, String label) {
        int count = 0;
        double total = 0.0;
        for (Map.Entry<BlockPos, FluidContent> entry : FluidServerRuntime.snapshot(level).entrySet()) {
            BlockPos pos = entry.getKey();
            if (pos.getX() >= bodyMinX && pos.getX() <= bodyMaxX
                    && pos.getZ() >= bodyMinZ && pos.getZ() <= bodyMaxZ
                    && pos.getY() >= bodyMinY && pos.getY() <= bodyMaxY) {
                count++;
                total += VolumeModel.volume(table, entry.getValue());
            }
        }
        double boundary = VolumeModel.volume(table,
                FluidServerRuntime.cell(level, bodyBoundary));
        Elesora.LOGGER.info("fluid v1 scene: {} cells={} totalVol={} boundaryVol={} "
                        + "boundaryState={} nextState={} nextCellEmpty={}",
                label, count, total, boundary,
                level.getBlockState(bodyBoundary),
                level.getBlockState(bodyBoundary.east()),
                FluidServerRuntime.cell(level, bodyBoundary.east()).empty());
    }

    private static void prepareOcean(ServerLevel level, MinecraftServer server) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            oceanReady = true;
            Elesora.LOGGER.error("fluid v1 scene: ocean missing table or species");
            return;
        }
        ChunkPos home = new ChunkPos(center);
        ChunkPos best = null;
        int bestCount = 0;
        for (int cx = home.x - 3; cx <= home.x + 3; cx++) {
            for (int cz = home.z - 3; cz <= home.z + 3; cz++) {
                int count = 0;
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        for (int y = center.getY() - 16; y <= center.getY() + 10; y++) {
                            BlockPos pos = new BlockPos((cx << 4) + x, y, (cz << 4) + z);
                            if (!level.hasChunkAt(pos)) {
                                continue;
                            }
                            BlockState state = level.getBlockState(pos);
                            if (state.is(Blocks.WATER)
                                    && state.getValue(LiquidBlock.LEVEL) == 0
                                    && level.getBlockState(pos.above()).isAir()) {
                                count++;
                            }
                        }
                    }
                }
                if (count > bestCount) {
                    bestCount = count;
                    best = new ChunkPos(cx, cz);
                }
            }
        }
        if (best == null || bestCount < 16) {
            Elesora.LOGGER.warn("fluid v1 scene: natural ocean chunk not found samples={}", bestCount);
            oceanReady = true;
            return;
        }
        Map<BlockPos, FluidContent> cells = WorldgenWaterInitializer.scanChunk(
                level, table, water, best);
        if (cells.isEmpty()) {
            Elesora.LOGGER.warn("fluid v1 scene: natural ocean chunk {} produced no cells", best);
            oceanReady = true;
            return;
        }
        FluidServerRuntime.commit(level, cells);
        oceanChunkX = best.x;
        oceanChunkZ = best.z;
        BlockPos fallback = new BlockPos((best.x << 4) + 8, center.getY(), (best.z << 4) + 8);
        BlockPos camera = fallback;
        for (int y = center.getY() + 10; y >= center.getY() - 24; y--) {
            BlockPos pos = new BlockPos((best.x << 4) + 8, y, (best.z << 4) + 8);
            if (level.getBlockState(pos).is(Blocks.WATER)) {
                camera = pos;
                break;
            }
        }
        oceanPos = camera.immutable();
        oceanVolumeBefore = oceanVolume(level, table, oceanChunkX, oceanChunkZ);
        oceanCellsBefore = oceanCellCount(level, oceanChunkX, oceanChunkZ);
        oceanReady = true;
        var players = server.getPlayerList().getPlayers();
        if (!players.isEmpty()) {
            ServerPlayer player = players.getFirst();
            player.teleportTo(level, camera.getX() + 0.5, camera.getY() + 15.0,
                    camera.getZ() + 0.5, 0.0F, 90.0F);
        }
        Elesora.LOGGER.info("fluid v1 scene: ocean setup chunk={},{} samples={} cells={} "
                        + "totalVol={} pos={} state={} above={}",
                oceanChunkX, oceanChunkZ, bestCount, cells.size(), oceanVolumeBefore,
                camera, level.getBlockState(camera), level.getBlockState(camera.above()));
    }

    private static void syncOcean(ServerLevel level, MinecraftServer server) {
        var players = server.getPlayerList().getPlayers();
        if (!players.isEmpty()) {
            FluidServerRuntime.syncViews(level, players.getFirst());
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        double volume = oceanVolume(level, table, oceanChunkX, oceanChunkZ);
        int count = oceanCellCount(level, oceanChunkX, oceanChunkZ);
        if (oceanPos == null) {
            Elesora.LOGGER.warn("fluid v1 scene: ocean sync missing oceanPos chunk={},{} cells={}",
                    oceanChunkX, oceanChunkZ, count);
            return;
        }
        Elesora.LOGGER.info("fluid v1 scene: ocean sync chunk={},{} cellsBefore={} cells={} "
                        + "volBefore={} vol={} delta={} state={} belowState={}",
                oceanChunkX, oceanChunkZ, oceanCellsBefore, count,
                oceanVolumeBefore, volume, volume - oceanVolumeBefore,
                level.getBlockState(oceanPos), level.getBlockState(oceanPos.below()));
    }

    private static double oceanVolume(ServerLevel level, ElementTable table, int cx, int cz) {
        double total = 0.0;
        for (Map.Entry<BlockPos, FluidContent> entry : FluidServerRuntime.snapshot(level).entrySet()) {
            BlockPos pos = entry.getKey();
            if ((pos.getX() >> 4) == cx && (pos.getZ() >> 4) == cz) {
                total += VolumeModel.volume(table, entry.getValue());
            }
        }
        return total;
    }

    private static int oceanCellCount(ServerLevel level, int cx, int cz) {
        int count = 0;
        for (BlockPos pos : FluidServerRuntime.snapshot(level).keySet()) {
            if ((pos.getX() >> 4) == cx && (pos.getZ() >> 4) == cz) {
                count++;
            }
        }
        return count;
    }

    private static void prepareBucket(ServerLevel level, MinecraftServer server) {
        ElementTable table = ElementTableHolder.get();
        var players = server.getPlayerList().getPlayers();
        if (table == null || players.isEmpty() || bucketPos == null) {
            Elesora.LOGGER.warn("fluid v1 scene: bucket scene unavailable");
            return;
        }
        ServerPlayer player = players.getFirst();
        bucketPlatformBefore = platformVolume(level, table);
        for (int dx = 3; dx <= 6; dx++) {
            level.setBlock(center.offset(dx, 2, 3), Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(center.offset(dx, 3, 4), Blocks.BARRIER.defaultBlockState(), 2);
        }
        for (int dy = 0; dy <= 1; dy++) {
            level.setBlock(center.offset(3, dy, 3), Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(center.offset(6, dy, 3), Blocks.STONE.defaultBlockState(), 2);
        }
        level.setBlock(center.offset(2, 3, 3), Blocks.BARRIER.defaultBlockState(), 2);
        level.setBlock(center.offset(5, 1, -1), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(center.offset(5, 1, 0), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(bucketPos, Blocks.AIR.defaultBlockState(), 2);
        bucketOriginalMode = player.gameMode.getGameModeForPlayer();
        player.setGameMode(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
        bucketPourTime = level.getGameTime();
        bucketInputTime = bucketPourTime + 10;
        bucketCaptureTime = bucketPourTime + 26;
        bucketPickupTime = bucketPourTime + 42;
        Elesora.LOGGER.info("fluid v1 scene: bucket input armed hand={} platformBefore={}",
                player.getItemInHand(InteractionHand.MAIN_HAND).getItem(), bucketPlatformBefore);
        ChunkPos platformChunk = new ChunkPos(center);
        level.getChunk(platformChunk.x, platformChunk.z);
        player.teleportTo(level, center.getX() + 5.5, center.getY() + 3.0,
                center.getZ(), 35.0F, 7.0F);
        Elesora.LOGGER.info("fluid v1 scene: bucket teleport pos={} loaded={}",
                player.blockPosition(), level.hasChunkAt(center));
        bucketReady = true;
    }

    private static Vec3 bucketTarget(boolean pour) {
        if (pour) {
            BlockPos beam = center.offset(4, 2, 3);
            return new Vec3(beam.getX() + 0.5, beam.getY() + 1.0, beam.getZ() + 0.5);
        }
        return new Vec3(bucketPickupPos.getX() + 0.5, bucketPickupPos.getY() + 0.05,
                bucketPickupPos.getZ() + 0.5);
    }

    private static float[] lookAngles(Vec3 eye, Vec3 target) {
        double dx = target.x - eye.x;
        double dy = target.y - eye.y;
        double dz = target.z - eye.z;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, horizontal));
        return new float[]{yaw, pitch};
    }

    private static void positionBucketPlayer(ServerLevel level, MinecraftServer server,
                                             boolean pour) {
        var players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) {
            return;
        }
        ServerPlayer player = players.getFirst();
        ChunkPos platformChunk = new ChunkPos(center);
        level.getChunk(platformChunk.x, platformChunk.z);
        double x = pour ? center.getX() + 5.5 : center.getX() + 7.5;
        double y = pour ? center.getY() + 3.0 : center.getY();
        double z = pour ? center.getZ() : center.getZ() - 1.0;
        Vec3 eye = new Vec3(x, y + player.getEyeHeight(), z);
        float[] angles = lookAngles(eye, bucketTarget(pour));
        player.teleportTo(level, x, y, z, angles[0], angles[1]);
        Elesora.LOGGER.info("fluid v1 scene: bucket reposition pour={} pos={} rot={}/{}",
                pour, player.blockPosition(), angles[1], angles[0]);
    }

    private static void logBucketInputState(ServerLevel level, MinecraftServer server) {
        ElementTable table = ElementTableHolder.get();
        var players = server.getPlayerList().getPlayers();
        if (table == null || players.isEmpty()) {
            return;
        }
        ServerPlayer player = players.getFirst();
        Elesora.LOGGER.info("fluid v1 scene: bucket input server pos={} hand={} "
                        + "sourceVol={} pickupVol={}",
                player.blockPosition(), player.getItemInHand(InteractionHand.MAIN_HAND).getItem(),
                VolumeModel.volume(table, FluidServerRuntime.cell(level, bucketPos)),
                VolumeModel.volume(table, FluidServerRuntime.cell(level, bucketPickupPos)));
    }

    private static void clientBucketInput(Minecraft minecraft, boolean pour) {
        if (minecraft.gameMode == null || minecraft.player == null) {
            return;
        }
        if (bucketOriginalClientMode == null) {
            bucketOriginalClientMode = minecraft.gameMode.getPlayerMode();
        }
        minecraft.gameMode.setLocalMode(GameType.SURVIVAL);
        minecraft.player.setItemInHand(InteractionHand.MAIN_HAND,
                new ItemStack(pour ? Items.WATER_BUCKET : Items.BUCKET));
        double standX = pour ? center.getX() + 5.5 : center.getX() + 7.5;
        double standY = pour ? center.getY() + 3.0 : center.getY();
        double standZ = pour ? center.getZ() : center.getZ() - 1.0;
        minecraft.player.setPos(standX, standY, standZ);
        float[] angles = lookAngles(minecraft.player.getEyePosition(), bucketTarget(pour));
        minecraft.player.setXRot(angles[1]);
        minecraft.player.setYRot(angles[0]);
        minecraft.player.setYHeadRot(angles[0]);
        minecraft.player.xRotO = angles[1];
        minecraft.player.yRotO = angles[0];
        BlockHitResult pov = Item.getPlayerPOVHitResult(minecraft.level, minecraft.player,
                pour ? ClipContext.Fluid.NONE : ClipContext.Fluid.ANY);
        BlockState targetState = minecraft.level.getBlockState(bucketPickupPos);
        LiquidFieldPayload.Cell targetCell = LiquidFieldState.cellAt(bucketPickupPos);
        Elesora.LOGGER.info("fluid v1 scene: bucket client {} pov type={} pos={} face={} "
                        + "eye={} target={} state={} fluid={} cellVol={}",
                pour ? "pour" : "pickup", pov.getType(), pov.getBlockPos(), pov.getDirection(),
                minecraft.player.getEyePosition(), bucketTarget(pour), targetState,
                targetState.getFluidState(),
                targetCell == null ? -1.0 : targetCell.volume());
        InteractionResult result = InteractionResult.PASS;
        if (pov.getType() == HitResult.Type.BLOCK) {
            result = minecraft.gameMode.useItemOn(minecraft.player,
                    InteractionHand.MAIN_HAND, pov);
        }
        Elesora.LOGGER.info("fluid v1 scene: bucket client {} input result={} hand={}",
                pour ? "pour" : "pickup", result,
                minecraft.player.getItemInHand(InteractionHand.MAIN_HAND).getItem());
    }

    private static void logBucketTick(ServerLevel level, int tickLabel) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || bucketPos == null) {
            return;
        }
        double[] byDy = new double[4];
        int[] countDy = new int[4];
        for (Map.Entry<BlockPos, FluidContent> entry : FluidServerRuntime.snapshot(level).entrySet()) {
            BlockPos pos = entry.getKey();
            if (pos.getX() >= center.getX() + 3 && pos.getX() <= center.getX() + 8
                    && pos.getZ() >= center.getZ() + 2 && pos.getZ() <= center.getZ() + 4
                    && pos.getY() >= center.getY() && pos.getY() <= center.getY() + 3) {
                int dy = pos.getY() - center.getY();
                byDy[dy] += VolumeModel.volume(table, entry.getValue());
                countDy[dy]++;
            }
        }
        Elesora.LOGGER.info("fluid v1 scene: bucket tick={} source={} floor={} dy0={}/{} "
                        + "dy1={}/{} dy2={}/{} dy3={}/{}",
                tickLabel, VolumeModel.volume(table, FluidServerRuntime.cell(level, bucketPos)),
                VolumeModel.volume(table, FluidServerRuntime.cell(level, bucketPickupPos)),
                byDy[0], countDy[0], byDy[1], countDy[1], byDy[2], countDy[2],
                byDy[3], countDy[3]);
    }

    private static void logBucket(ServerLevel level, String label) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || bucketPos == null) {
            return;
        }
        double after = platformVolume(level, table);
        FluidContent top = FluidServerRuntime.cell(level, bucketPos);
        double below = 0.0;
        int fallen = 0;
        for (Map.Entry<BlockPos, FluidContent> entry : FluidServerRuntime.snapshot(level).entrySet()) {
            BlockPos pos = entry.getKey();
            if (Math.abs(pos.getX() - bucketPickupPos.getX()) <= 2
                    && Math.abs(pos.getZ() - bucketPickupPos.getZ()) <= 2
                    && pos.getY() == center.getY()) {
                fallen++;
                below += VolumeModel.volume(table, entry.getValue());
            }
        }
        BlockPos pickup = bucketPickupPos;
        FluidContent pickupCell = FluidServerRuntime.cell(level, pickup);
        Elesora.LOGGER.info("fluid v1 scene: {} platformBefore={} platformAfter={} delta={} "
                        + "topVol={} topState={} pickupVol={} pickupState={} "
                        + "floorCells={} floorVol={}",
                label, bucketPlatformBefore, after, after - bucketPlatformBefore,
                VolumeModel.volume(table, top), level.getBlockState(bucketPos),
                VolumeModel.volume(table, pickupCell), level.getBlockState(pickup),
                fallen, below);
    }

    private static void inspectBucketPickup(ServerLevel level, MinecraftServer server) {
        ElementTable table = ElementTableHolder.get();
        var players = server.getPlayerList().getPlayers();
        if (table == null || players.isEmpty() || bucketPos == null) {
            return;
        }
        ServerPlayer player = players.getFirst();
        ItemStack hand = player.getItemInHand(InteractionHand.MAIN_HAND);
        ContentCell stored = hand.get(ElesoraComponents.CONTENT_CELL.get());
        double carried = stored == null || stored.empty() ? 0.0 : VolumeModel.volume(table,
                new FluidContent(stored.moles(), stored.temperature()));
        double remaining = platformVolume(level, table);
        Elesora.LOGGER.info("fluid v1 scene: bucket pickup server hand={} storedVol={} "
                        + "cellEmpty={} state={} platformRemaining={} totalWithBucket={}",
                hand.getItem(), carried,
                FluidServerRuntime.cell(level, bucketPickupPos).empty(),
                level.getBlockState(bucketPickupPos), remaining, remaining + carried);
        if (bucketOriginalMode != null) {
            player.setGameMode(bucketOriginalMode);
        }
    }

    private static double platformVolume(ServerLevel level, ElementTable table) {
        double total = 0.0;
        for (Map.Entry<BlockPos, FluidContent> entry : FluidServerRuntime.snapshot(level).entrySet()) {
            BlockPos pos = entry.getKey();
            if (pos.getX() >= center.getX() - 4 && pos.getX() <= center.getX() + 8
                    && pos.getZ() >= center.getZ() - 6 && pos.getZ() <= center.getZ() + 4
                    && pos.getY() >= center.getY() && pos.getY() <= center.getY() + 3) {
                total += VolumeModel.volume(table, entry.getValue());
            }
        }
        return total;
    }

    private static void prepareInteract(ServerLevel level, MinecraftServer server) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            interactReady = true;
            Elesora.LOGGER.error("fluid v1 scene: interact missing table or species");
            return;
        }
        BlockPos target = center.offset(6, 0, -4);
        BlockPos wall = target.north();
        interactTarget = target;
        interactWall = wall;
        level.setBlock(target.below(), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(target.west(), Blocks.BARRIER.defaultBlockState(), 2);
        level.setBlock(target.east(), Blocks.BARRIER.defaultBlockState(), 2);
        level.setBlock(target.south(), Blocks.BARRIER.defaultBlockState(), 2);
        level.setBlock(target.above(), Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(wall, Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(target, Blocks.AIR.defaultBlockState(), 2);
        double full = LiquidGeometry.fullVolume();
        double temperature = FluidRules.get().anchor("neutral").temperature();
        FluidContent source = WorldgenWaterBaseline.sourceCell(table, water, temperature, full);
        FluidContent quarter = LiquidTransfer.split(table, source, full * 0.25).portion();
        FluidServerRuntime.commit(level, Map.of(target, quarter));
        Vec3 eye = new Vec3(target.getX() + 0.5, target.getY() + 2.5, target.getZ() + 2.2);
        Vec3 aim = new Vec3(wall.getX() + 0.5, wall.getY() + 0.5, wall.getZ() + 1.001);
        float[] angles = lookAngles(eye, aim);
        interactEyePos = eye;
        interactAim = aim;
        interactYaw = angles[0];
        interactPitch = angles[1];
        interactTime = level.getGameTime();
        var players = server.getPlayerList().getPlayers();
        if (!players.isEmpty()) {
            ServerPlayer player = players.getFirst();
            player.setGameMode(GameType.CREATIVE);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.OAK_STAIRS));
            player.teleportTo(level, eye.x, eye.y - 1.62, eye.z, angles[0], angles[1]);
        }
        interactReady = true;
        Elesora.LOGGER.info("fluid v1 scene: interact setup target={} wall={} state={} "
                        + "cellVol={} eye={} aim={} rot={}/{}",
                target, wall, level.getBlockState(target),
                VolumeModel.volume(table, FluidServerRuntime.cell(level, target)),
                eye, aim, angles[1], angles[0]);
    }

    private static void checkInteract(ServerLevel level, String stage) {
        ElementTable table = ElementTableHolder.get();
        BlockPos target = interactTarget;
        if (table == null || target == null) {
            return;
        }
        BlockState state = level.getBlockState(target);
        Elesora.LOGGER.info("fluid v1 scene: interact server {} state={} cellVol={} "
                        + "cellEmpty={} waterlogged={}",
                stage, state,
                VolumeModel.volume(table, FluidServerRuntime.cell(level, target)),
                FluidServerRuntime.cell(level, target).empty(),
                state.hasProperty(BlockStateProperties.WATERLOGGED)
                        ? state.getValue(BlockStateProperties.WATERLOGGED) : "none");
    }

    private static void clientPlaceInteract(Minecraft minecraft) {
        if (minecraft.player == null || interactEyePos == null) {
            return;
        }
        minecraft.player.setPos(interactEyePos.x, interactEyePos.y - 1.62, interactEyePos.z);
        minecraft.player.setXRot(interactPitch);
        minecraft.player.setYRot(interactYaw);
        minecraft.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.OAK_STAIRS));
        BlockHitResult hit = Item.getPlayerPOVHitResult(minecraft.level, minecraft.player,
                ClipContext.Fluid.NONE);
        Elesora.LOGGER.info("fluid v1 scene: interact client place hit type={} pos={} face={} "
                        + "aim={} eye={} rot={}/{}",
                hit.getType(), hit.getBlockPos(), hit.getDirection(), interactAim,
                interactEyePos, interactPitch, interactYaw);
        if (hit.getType() != HitResult.Type.BLOCK || minecraft.gameMode == null) {
            return;
        }
        InteractionResult result = minecraft.gameMode.useItemOn(minecraft.player,
                InteractionHand.MAIN_HAND, hit);
        Elesora.LOGGER.info("fluid v1 scene: interact client place result={} hand={}",
                result, minecraft.player.getItemInHand(InteractionHand.MAIN_HAND).getItem());
    }

    private static void clientBreakInteract(Minecraft minecraft) {
        if (minecraft.player == null || interactTarget == null || minecraft.gameMode == null) {
            return;
        }
        if (interactEyePos != null) {
            minecraft.player.setPos(interactEyePos.x, interactEyePos.y - 1.62, interactEyePos.z);
            minecraft.player.setXRot(interactPitch);
            minecraft.player.setYRot(interactYaw);
        }
        boolean started = minecraft.gameMode.startDestroyBlock(interactTarget, Direction.UP);
        Elesora.LOGGER.info("fluid v1 scene: interact client break target={} started={} mode={}",
                interactTarget, started, minecraft.gameMode.getPlayerMode());
    }

    private static void prepareLayers(ServerLevel level) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            layersPos = null;
            layersReady = true;
            Elesora.LOGGER.error("fluid v1 scene: layers missing table");
            return;
        }
        LiquidCalibration.reset();
        FluidRules.Interaction interaction = FluidRules.get().v1().interaction();
        double critical = interaction.criticalChi();
        CompositionData first = null;
        CompositionData second = null;
        double selectedChi = 0.0;
        double selectedDensityGap = 0.0;
        List<Element> elements = table.elements();
        CompositionData fallbackFirst = null;
        CompositionData fallbackSecond = null;
        double fallbackGap = 0.0;
        for (int i = 0; i < elements.size(); i++) {
            CompositionData a = new CompositionData(elements.get(i).symbol() + "1",
                    List.of(new ElementCount(i, 1)));
            double densityA = LiquidProperties.of(table, a.counts()).density();
            if (!(densityA > 0.0)) {
                continue;
            }
            for (int j = i + 1; j < elements.size(); j++) {
                CompositionData b = new CompositionData(elements.get(j).symbol() + "1",
                        List.of(new ElementCount(j, 1)));
                double densityB = LiquidProperties.of(table, b.counts()).density();
                double gap = Math.abs(densityA - densityB);
                if (!(densityB > 0.0) || gap < 1.0e-4) {
                    continue;
                }
                if (gap > fallbackGap) {
                    fallbackFirst = a;
                    fallbackSecond = b;
                    fallbackGap = gap;
                }
                double chi = InteractionModel.chi(table, a, b, 300.0, interaction);
                if (!Double.isFinite(chi) || chi <= critical * 1.05 || chi <= selectedChi) {
                    continue;
                }
                first = a;
                second = b;
                selectedChi = chi;
                selectedDensityGap = gap;
            }
        }
        if (first == null || second == null) {
            if (fallbackFirst == null || fallbackSecond == null) {
                layersPos = null;
                layersReady = true;
                Elesora.LOGGER.warn("fluid v1 scene: layers no pair critical={}", critical);
                return;
            }
            first = fallbackFirst;
            second = fallbackSecond;
            selectedChi = 5.0;
            selectedDensityGap = fallbackGap;
            List<FluidRules.Interaction.Override> overrides = new ArrayList<>(interaction.overrides());
            overrides.add(new FluidRules.Interaction.Override(first.formula(), second.formula(),
                    selectedChi));
            FluidRules.Interaction forced = new FluidRules.Interaction(interaction.gasConstant(),
                    interaction.molarVolume(), List.copyOf(overrides), interaction.criticalChi());
            FluidRules current = FluidRules.get();
            layersOriginalRules = current;
            layersRulesOverridden = true;
            FluidRules.set(new FluidRules(current.axes(), current.flow(), current.motion(),
                    current.buoyancy(), current.fall(), current.canSwim(), current.canDrown(),
                    current.anchors(), current.sounds(), current.effects(), current.evaporation(),
                    current.condensation(), current.phase(), current.reactions(), current.mixing(),
                    current.immersion(), new FluidRules.V1(current.v1().world(), current.v1().trace(),
                    current.v1().waterRole(), forced, current.v1().aqueous())));
        }
        BlockPos origin = center.offset(4, 0, -3);
        BlockPos next = origin.south();
        for (BlockPos cell : new BlockPos[]{origin, next}) {
            level.setBlock(cell.below(), Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(cell, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(cell.above(), Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(cell.west(), Blocks.BARRIER.defaultBlockState(), 2);
            level.setBlock(cell.east(), Blocks.BARRIER.defaultBlockState(), 2);
        }
        level.setBlock(origin.north(), Blocks.BARRIER.defaultBlockState(), 2);
        level.setBlock(next.south(), Blocks.BARRIER.defaultBlockState(), 2);
        double total = LiquidGeometry.fullVolume();
        double molarFirst = Math.max(1.0e-9, VolumeModel.molarVolume(table, first));
        double molarSecond = Math.max(1.0e-9, VolumeModel.molarVolume(table, second));
        double temperature = FluidRules.get().anchor("neutral").temperature();
        FluidContent mixed = new FluidContent(Map.of(
                first, total * 0.5 / molarFirst,
                second, total * 0.5 / molarSecond), temperature);
        LiquidEquilibrium.Result equilibrium = LiquidEquilibrium.solve(table, mixed,
                FluidRules.get().v1().interaction());
        FluidServerRuntime.commit(level, Map.of(origin, mixed, next, mixed));
        layersPos = origin;
        layersReady = true;
        Elesora.LOGGER.info("fluid v1 scene: layers setup pair={}/{} chi={} densityGap={} "
                        + "override={} phases={} pos={} state={} nextState={}",
                first.formula(), second.formula(), selectedChi, selectedDensityGap,
                layersRulesOverridden, equilibrium.phases().size(), origin,
                level.getBlockState(origin), level.getBlockState(next));
    }

    private static void logLayers(ServerLevel level) {
        ElementTable table = ElementTableHolder.get();
        BlockPos pos = layersPos;
        if (table == null || pos == null) {
            return;
        }
        TreeMap<BlockPos, FluidContent> near = new TreeMap<>();
        for (Map.Entry<BlockPos, FluidContent> entry : FluidServerRuntime.snapshot(level).entrySet()) {
            BlockPos at = entry.getKey();
            if (Math.abs(at.getX() - pos.getX()) <= 6 && Math.abs(at.getZ() - pos.getZ()) <= 6
                    && Math.abs(at.getY() - pos.getY()) <= 6) {
                near.put(at, entry.getValue());
            }
        }
        LiquidView view = LiquidViewBuilder.build(table, near, Set.of(), null,
                LiquidGeometry.forLevel(level));
        for (LiquidView.Cell cell : view.cells()) {
            if (cell.packedPos() != pos.asLong()) {
                continue;
            }
            Elesora.LOGGER.info("fluid v1 scene: layers capture pos={} volume={} phases={} "
                            + "layers={} state={}",
                    pos, cell.volume(), cell.phaseCount(), cell.layers().size(),
                    level.getBlockState(pos));
            for (LiquidView.Layer layer : cell.layers()) {
                Elesora.LOGGER.info("fluid v1 scene: layer volume={} tint=#{}",
                        layer.volume(), Integer.toHexString(layer.tint()));
            }
            return;
        }
        Elesora.LOGGER.warn("fluid v1 scene: layers capture missing cell pos={} cells={}",
                pos, view.cells().size());
    }

    private static int riverBed(int index, int baseY) {
        if (index < 4) {
            return baseY + 3;
        }
        return index < 8 ? baseY + 2 : baseY + 1;
    }

    private static void prepareRiver(ServerLevel level, MinecraftServer server) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        BlockPos origin = new BlockPos(center.getX() - 22, center.getY() + 6, center.getZ() + 10);
        riverOrigin = origin;
        if (table == null || water.empty()) {
            Elesora.LOGGER.error("fluid v1 scene: river missing table or species");
            riverReady = true;
            return;
        }
        int x0 = origin.getX();
        int y0 = origin.getY();
        int z0 = origin.getZ();
        for (int cx = (x0 - 4) >> 4; cx <= (x0 + 20) >> 4; cx++) {
            for (int cz = (z0 - 10) >> 4; cz <= (z0 + 4) >> 4; cz++) {
                level.getChunk(cx, cz);
            }
        }
        for (int ix = -2; ix <= 19; ix++) {
            for (int iz = -3; iz <= 3; iz++) {
                int bed = ix >= 0 && ix <= 11 ? riverBed(ix, y0)
                        : ix >= 12 && ix <= 17 ? y0 : y0 + 1;
                int top;
                if (ix < 0) {
                    top = y0 + 4;
                } else if (ix <= 11) {
                    top = iz == 0 ? bed : bed + 1;
                } else if (ix <= 17) {
                    top = iz >= -2 && iz <= 2 ? y0 : y0 + 1;
                } else {
                    top = y0 + 1;
                }
                for (int iy = y0 - 8; iy <= top; iy++) {
                    BlockState block;
                    if (iy == top) {
                        boolean channel = (ix >= 0 && ix <= 11 && iz == 0)
                                || (ix >= 12 && ix <= 17 && iz >= -2 && iz <= 2);
                        block = channel ? Blocks.GRAVEL.defaultBlockState()
                                : Blocks.GRASS_BLOCK.defaultBlockState();
                    } else if (iy >= top - 2) {
                        block = Blocks.DIRT.defaultBlockState();
                    } else {
                        block = Blocks.STONE.defaultBlockState();
                    }
                    level.setBlock(new BlockPos(x0 + ix, iy, z0 + iz), block, 2);
                }
                for (int iy = top + 1; iy <= y0 + 8; iy++) {
                    level.setBlock(new BlockPos(x0 + ix, iy, z0 + iz),
                            Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        for (int ix = -3; ix <= 19; ix++) {
            for (int iz = -11; iz <= -4; iz++) {
                for (int iy = y0 + 4; iy <= y0 + 14; iy++) {
                    level.setBlock(new BlockPos(x0 + ix, iy, z0 + iz),
                            Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        int camX = x0 + 8;
        int camY = y0 + 12;
        int camZ = z0 - 10;
        for (int cx = camX - 3; cx <= camX + 3; cx++) {
            for (int cz = camZ - 2; cz <= camZ + 2; cz++) {
                for (int cy = camY - 2; cy <= camY + 4; cy++) {
                    level.setBlock(new BlockPos(cx, cy, cz), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        double temperature = FluidRules.get().anchor("neutral").temperature();
        double full = LiquidGeometry.fullVolume();
        FluidContent source = WorldgenWaterBaseline.sourceCell(table, water, temperature, full);
        Map<BlockPos, FluidContent> cells = new TreeMap<>();
        for (int ix = 0; ix <= 3; ix++) {
            cells.put(new BlockPos(x0 + ix, riverBed(ix, y0) + 1, z0), source);
        }
        FluidServerRuntime.commit(level, cells);
        riverVolumeBefore = riverVolume(level, table);
        var players = server.getPlayerList().getPlayers();
        if (!players.isEmpty()) {
            ServerPlayer player = players.getFirst();
            player.teleportTo(level, x0 + 8.5, y0 + 12.0, z0 - 10.0, 0.0F, 42.0F);
            FluidServerRuntime.syncViews(level, player);
        }
        riverReady = true;
        Elesora.LOGGER.info("fluid v1 scene: river setup origin={} sourceCells={} totalVol={} "
                        + "sourceState={}",
                origin, cells.size(), riverVolumeBefore,
                level.getBlockState(new BlockPos(x0, y0 + 4, z0)));
    }

    private static void syncRiver(ServerLevel level, MinecraftServer server) {
        var players = server.getPlayerList().getPlayers();
        if (!players.isEmpty()) {
            FluidServerRuntime.syncViews(level, players.getFirst());
        }
        logRiver(level, "river sync");
    }

    private static double riverVolume(ServerLevel level, ElementTable table) {
        BlockPos origin = riverOrigin;
        if (origin == null) {
            return 0.0;
        }
        double total = 0.0;
        for (Map.Entry<BlockPos, FluidContent> entry : FluidServerRuntime.snapshot(level).entrySet()) {
            BlockPos pos = entry.getKey();
            if (pos.getX() >= origin.getX() - 2 && pos.getX() <= origin.getX() + 19
                    && pos.getZ() >= origin.getZ() - 3 && pos.getZ() <= origin.getZ() + 3
                    && pos.getY() >= origin.getY() - 2 && pos.getY() <= origin.getY() + 8) {
                total += VolumeModel.volume(table, entry.getValue());
            }
        }
        return total;
    }

    private static void logRiver(ServerLevel level, String label) {
        ElementTable table = ElementTableHolder.get();
        BlockPos origin = riverOrigin;
        if (table == null || origin == null) {
            return;
        }
        double[] segments = new double[4];
        int[] counts = new int[4];
        double total = 0.0;
        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        for (Map.Entry<BlockPos, FluidContent> entry : FluidServerRuntime.snapshot(level).entrySet()) {
            BlockPos pos = entry.getKey();
            if (pos.getX() < origin.getX() - 2 || pos.getX() > origin.getX() + 19
                    || pos.getZ() < origin.getZ() - 3 || pos.getZ() > origin.getZ() + 3
                    || pos.getY() < origin.getY() - 2 || pos.getY() > origin.getY() + 8) {
                continue;
            }
            double volume = VolumeModel.volume(table, entry.getValue());
            if (!(volume > 0.0)) {
                continue;
            }
            total += volume;
            minX = Math.min(minX, pos.getX());
            maxX = Math.max(maxX, pos.getX());
            int ix = pos.getX() - origin.getX();
            int segment = ix < 0 ? 0 : Math.min(3, ix / 4);
            segments[segment] += volume;
            counts[segment]++;
        }
        Elesora.LOGGER.info("fluid v1 scene: {} before={} cells={} totalVol={} "
                        + "extentX={}..{} seg0={}/{} seg1={}/{} seg2={}/{} basin={}/{} "
                        + "segmentBase={}",
                label, riverVolumeBefore, counts[0] + counts[1] + counts[2] + counts[3],
                total, minX == Integer.MAX_VALUE ? 0 : minX,
                maxX == Integer.MIN_VALUE ? 0 : maxX,
                segments[0], counts[0], segments[1], counts[1], segments[2], counts[2],
                segments[3], counts[3], origin);
    }

    private static void prepareNaturalRiver(ServerLevel level, MinecraftServer server) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            naturalRiverReady = true;
            Elesora.LOGGER.error("fluid v1 scene: natural river missing table or species");
            return;
        }
        ChunkPos home = new ChunkPos(center);
        ChunkPos bestChunk = null;
        int bestCount = 0;
        BlockPos bestSample = null;
        int scanned = 0;
        int flowingTotal = 0;
        for (int cx = home.x - 8; cx <= home.x + 8; cx++) {
            for (int cz = home.z - 8; cz <= home.z + 8; cz++) {
                if (level.getChunkSource().getChunkNow(cx, cz) == null) {
                    continue;
                }
                scanned++;
                int count = 0;
                BlockPos sample = null;
                BlockPos waterfall = null;
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        for (int y = 40; y <= 115; y++) {
                            BlockPos pos = new BlockPos((cx << 4) + x, y, (cz << 4) + z);
                            BlockState state = level.getBlockState(pos);
                            if (!state.is(Blocks.WATER)) {
                                continue;
                            }
                            FluidState fluid = state.getFluidState();
                            if (fluid.isEmpty() || fluid.isSource()) {
                                continue;
                            }
                            count++;
                            flowingTotal++;
                            if (sample == null) {
                                sample = pos.immutable();
                            }
                            BlockState below = level.getBlockState(pos.below());
                            if (!below.is(Blocks.WATER) && below.isAir() && waterfall == null) {
                                waterfall = pos.immutable();
                            } else if (y > 0 && level.getBlockState(pos.above()).is(Blocks.WATER)
                                    && !below.is(Blocks.WATER) && waterfall == null) {
                                waterfall = pos.immutable();
                            }
                        }
                    }
                }
                if (count > bestCount) {
                    bestCount = count;
                    bestChunk = new ChunkPos(cx, cz);
                    bestSample = waterfall != null ? waterfall : sample;
                }
            }
        }
        if (bestChunk == null || bestSample == null || bestCount <= 0) {
            naturalRiverPos = null;
            naturalRiverReady = true;
            Elesora.LOGGER.warn("fluid v1 scene: natural river none scannedChunks={} flowing={}",
                    scanned, flowingTotal);
            return;
        }
        Map<BlockPos, FluidContent> cells = WorldgenWaterInitializer.scanChunk(
                level, table, water, bestChunk);
        if (!cells.isEmpty()) {
            FluidServerRuntime.commit(level, cells);
        }
        int chunkCells = 0;
        double chunkVolume = 0.0;
        for (Map.Entry<BlockPos, FluidContent> entry : FluidServerRuntime.snapshot(level).entrySet()) {
            BlockPos pos = entry.getKey();
            if ((pos.getX() >> 4) == bestChunk.x && (pos.getZ() >> 4) == bestChunk.z) {
                chunkCells++;
                chunkVolume += VolumeModel.volume(table, entry.getValue());
            }
        }
        double camX = bestSample.getX() + 0.5;
        double camY = bestSample.getY() + 8.0;
        double camZ = bestSample.getZ() - 8.0;
        Vec3 eye = new Vec3(camX, camY + 1.62, camZ);
        float[] angles = lookAngles(eye, Vec3.atCenterOf(bestSample));
        naturalRiverCamera = new Vec3(camX, camY, camZ);
        naturalRiverPitch = angles[1];
        naturalRiverYaw = angles[0];
        naturalRiverPos = bestSample.immutable();
        naturalRiverReady = true;
        var players = server.getPlayerList().getPlayers();
        if (!players.isEmpty()) {
            ServerPlayer player = players.getFirst();
            player.teleportTo(level, camX, camY, camZ, angles[0], angles[1]);
            FluidServerRuntime.syncViews(level, player);
        }
        Elesora.LOGGER.info("fluid v1 scene: natural river setup chunk={},{} scannedChunks={} "
                        + "flowing={} bestCount={} sample={} state={} fluid={} cells={} "
                        + "totalVol={} camera={} rot={}/{}",
                bestChunk.x, bestChunk.z, scanned, flowingTotal, bestCount, bestSample,
                level.getBlockState(bestSample), level.getBlockState(bestSample).getFluidState(),
                chunkCells, chunkVolume, naturalRiverCamera, angles[1], angles[0]);
    }

    private static void logNaturalRiver(ServerLevel level) {
        ElementTable table = ElementTableHolder.get();
        BlockPos pos = naturalRiverPos;
        if (table == null || pos == null) {
            return;
        }
        int cx = pos.getX() >> 4;
        int cz = pos.getZ() >> 4;
        int cells = 0;
        double total = 0.0;
        for (Map.Entry<BlockPos, FluidContent> entry : FluidServerRuntime.snapshot(level).entrySet()) {
            BlockPos at = entry.getKey();
            if ((at.getX() >> 4) == cx && (at.getZ() >> 4) == cz) {
                cells++;
                total += VolumeModel.volume(table, entry.getValue());
            }
        }
        Elesora.LOGGER.info("fluid v1 scene: natural river capture chunk={},{} pos={} "
                        + "state={} fluid={} cells={} totalVol={}",
                cx, cz, pos, level.getBlockState(pos), level.getBlockState(pos).getFluidState(),
                cells, total);
    }

    private static void logClientState(Minecraft minecraft, String label) {
        StringBuilder seen = new StringBuilder();
        for (LiquidFieldPayload.Cell cell : LiquidFieldState.cells()) {
            for (BlockPos pos : new BlockPos[]{fullPos, partialPos, stairsPos,
                    lateralPos, fillSourcePos, fillStairsPos, outflowStairsPos,
                    outflowFreePos, cauldronPos, naturalPos, oceanPos, bucketPos,
                    bucketPickupPos}) {
                if (pos != null && cell.x() == pos.getX() && cell.y() == pos.getY()
                        && cell.z() == pos.getZ()) {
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

    private static void logLateral(ServerLevel level) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        int count = 0;
        double volume = 0.0;
        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (Map.Entry<BlockPos, FluidContent> entry : FluidServerRuntime.snapshot(level).entrySet()) {
            BlockPos pos = entry.getKey();
            if (pos.getY() != center.getY() || Math.abs(pos.getX() - center.getX()) > 12
                    || Math.abs(pos.getZ() - center.getZ()) > 10) {
                continue;
            }
            count++;
            volume += VolumeModel.volume(table, entry.getValue());
            minX = Math.min(minX, pos.getX());
            maxX = Math.max(maxX, pos.getX());
            minZ = Math.min(minZ, pos.getZ());
            maxZ = Math.max(maxZ, pos.getZ());
        }
        FluidContent atSource = FluidServerRuntime.cell(level, lateralPos);
        double leak = 0.0;
        for (BlockPos side : new BlockPos[]{stairsPos.north(), stairsPos.south(),
                stairsPos.east(), stairsPos.west()}) {
            leak += VolumeModel.volume(table, FluidServerRuntime.cell(level, side));
        }
        double fillLeak = 0.0;
        for (BlockPos side : new BlockPos[]{fillStairsPos.north(), fillStairsPos.south(),
                fillStairsPos.east(), fillStairsPos.below()}) {
            fillLeak += VolumeModel.volume(table, FluidServerRuntime.cell(level, side));
        }
        double outflowLeak = 0.0;
        for (BlockPos side : new BlockPos[]{outflowStairsPos.south(),
                outflowFreePos.south(), outflowFreePos.east(), outflowFreePos.below()}) {
            outflowLeak += VolumeModel.volume(table, FluidServerRuntime.cell(level, side));
        }
        Elesora.LOGGER.info("fluid v1 scene: lateral cells={} totalVol={} sourceVol={} "
                        + "extentX={}..{} extentZ={}..{} near={} stairsVol={} stairsLeak={} "
                        + "fillSourceVol={} fillStairsVol={} fillStairsLeak={} "
                        + "fillStairsState={} outflowStairsVol={} outflowFreeVol={} "
                        + "outflowLeak={} outflowFreeState={} worldCells={}",
                count, volume, VolumeModel.volume(table, atSource), minX, maxX, minZ, maxZ,
                level.getBlockState(lateralPos),
                VolumeModel.volume(table, FluidServerRuntime.cell(level, stairsPos)), leak,
                VolumeModel.volume(table, FluidServerRuntime.cell(level, fillSourcePos)),
                VolumeModel.volume(table, FluidServerRuntime.cell(level, fillStairsPos)),
                fillLeak, level.getBlockState(fillStairsPos),
                VolumeModel.volume(table, FluidServerRuntime.cell(level, outflowStairsPos)),
                VolumeModel.volume(table, FluidServerRuntime.cell(level, outflowFreePos)),
                outflowLeak, level.getBlockState(outflowFreePos),
                FluidServerRuntime.snapshot(level).size());
    }

    private static void cleanup(ServerLevel level) {
        FluidServerRuntime.clear(level);
        if (layersRulesOverridden && layersOriginalRules != null) {
            FluidRules.set(layersOriginalRules);
            layersRulesOverridden = false;
        }
        Elesora.LOGGER.info("fluid v1 scene: cleanup status={}",
                FluidServerRuntime.status(level));
    }
}
