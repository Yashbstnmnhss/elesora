package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.LiquidAccess;
import com.agsl.elesora.materialize.liquid.compat.FluidBucketCompat;
import com.agsl.elesora.materialize.liquid.LiquidDemoSamples;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.presentation.LiquidFieldPayload;
import com.agsl.elesora.materialize.liquid.presentation.LiquidView;
import com.agsl.elesora.materialize.liquid.presentation.LiquidViewBuilder;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.liquid.world.LiquidGeometry;
import com.agsl.elesora.materialize.liquid.world.WaterSpecies;
import com.agsl.elesora.materialize.liquid.world.WorldgenWaterBaseline;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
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
public final class FluidPlaytestSceneProbe {
    private static final int SETUP_TICK = 60;
    private static final int EXIT_TICK = 220;
    private static final AtomicInteger PENDING = new AtomicInteger();
    private static int ticks;
    private static boolean setupStarted;
    private static volatile boolean setupDone;
    private static volatile boolean exited;
    private static volatile boolean exitWaitingLogged;
    private static volatile boolean chunkCheckPending;
    private static volatile int chunkUnready = -1;
    private static volatile BlockPos center;
    private static volatile BlockPos layersPos;
    private static volatile BlockPos stairsPos;
    private static volatile BlockPos holePos;
    private static volatile BlockPos holeSource;
    private static volatile BlockPos fencePos;
    private static volatile BlockPos fenceWaterPos;
    private static volatile BlockPos slabPos;
    private static volatile BlockPos milkPos;
    private static volatile BlockPos lavaPos;
    private static volatile BlockPos lavaWaterPos;
    private static volatile BlockPos lavaWaterHot;
    private static volatile BlockPos gasPos;
    private static volatile BlockPos farPos;
    private static volatile BlockPos fencePoolPos;
    private static volatile BlockPos outflowFencePos;
    private static volatile BlockPos outflowStairsPos;
    private static volatile BlockPos outflowSlabPos;
    private static volatile BlockPos columnTopPos;
    private static volatile BlockPos paneTankPos;
    private static volatile BlockPos lavaRingPos;
    private static volatile BlockPos lavaStairTopPos;
    private static volatile BlockPos lavaCoolPos;
    private static volatile BlockPos lavaSidePos;
    private static volatile BlockPos lavaFallPos;
    private static volatile BlockPos seamPos;
    private static volatile BlockPos lavaSlowPos;
    private static volatile BlockPos trenchPos;
    private static volatile BlockPos stairClickPos;
    private static volatile BlockPos stairTrenchPos;
    private static volatile BlockPos groundPourPos;
    private static volatile BlockPos highFallPos;
    private static int lastLogged = -100;
    private static int readyAt = -1;
    private static boolean bucketPoured;
    private static boolean bucketPicked;
    private static final List<MatrixFixture> MATRIX = new ArrayList<>();

    private record MatrixFixture(String name, BlockPos blockPos, BlockPos cellPos) {
    }

    private FluidPlaytestSceneProbe() {
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (System.getenv("ELESORA_PLAYTEST_SCENE") == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            return;
        }
        MinecraftServer server = minecraft.getSingleplayerServer();
        if (server == null) {
            return;
        }
        ticks++;
        if (!setupStarted && ticks >= SETUP_TICK) {
            setupStarted = true;
            BlockPos base = minecraft.player.blockPosition();
            int y = Math.max(base.getY() + 30, 80);
            center = new BlockPos(base.getX(), y, base.getZ());
            layersPos = center.offset(-10, 0, 0);
            stairsPos = center.offset(-6, 0, 0);
            holePos = center.offset(-2, 0, 0);
            holeSource = center.offset(0, 0, 0);
            fencePos = center.offset(4, 0, 0);
            fenceWaterPos = fencePos.east();
            slabPos = center.offset(8, 0, 0);
            milkPos = center.offset(-10, 0, 11);
            lavaPos = center.offset(-6, 0, 11);
            lavaWaterPos = center.offset(-2, 0, 11);
            lavaWaterHot = lavaWaterPos.east();
            gasPos = center.offset(3, 0, 11);
            farPos = center.offset(60, 60, 0);
            fencePoolPos = center.offset(7, 0, 8);
            outflowFencePos = center.offset(-8, 8, 0);
            outflowStairsPos = center.offset(-2, 8, 0);
            outflowSlabPos = center.offset(4, 8, 0);
            columnTopPos = center.offset(8, 16, -8);
            paneTankPos = center.offset(-9, 8, -10);
            lavaRingPos = center.offset(-8, 8, 8);
            lavaStairTopPos = center.offset(-2, 8, 8);
            lavaCoolPos = center.offset(4, 8, 8);
            lavaSidePos = center.offset(-8, 8, 12);
            lavaFallPos = center.offset(4, 16, 12);
            seamPos = center.offset(-8, 12, -2);
            lavaSlowPos = center.offset(0, 12, -3);
            trenchPos = center.offset(-4, 12, 4);
            stairClickPos = center.offset(5, 12, 4);
            stairTrenchPos = center.offset(0, 24, 0);
            groundPourPos = center.offset(10, 12, 10);
            highFallPos = center.offset(-8, 24, 10);
            server.execute(() -> setup(server.overworld(), minecraft));
        }
        if (!setupDone) {
            return;
        }
        if (readyAt < 0) {
            readyAt = ticks;
        }
        minecraft.options.hideGui = true;
        minecraft.setScreen(null);
        minecraft.gui.getChat().clearMessages(true);
        minecraft.player.noPhysics = true;
        int stage = ticks - readyAt;
        if (stage < 20) {
            setCamera(minecraft, layersPos.getX() + 0.5, layersPos.getY() + 0.55,
                    layersPos.getZ() - 3.5, 10.0F, 0.0F);
        } else if (stage < 40) {
            setCamera(minecraft, layersPos.getX() + 0.5, layersPos.getY() + 4.5,
                    layersPos.getZ() + 0.5, 75.0F, 0.0F);
        } else if (stage < 60) {
            setCamera(minecraft, stairsPos.getX() + 0.5, stairsPos.getY() + 2.2,
                    stairsPos.getZ() - 3.5, 25.0F, 0.0F);
        } else if (stage < 80) {
            setCamera(minecraft, holeSource.getX() + 0.5, center.getY() + 5.0,
                    holeSource.getZ() + 0.5, 65.0F, 0.0F);
        } else if (stage < 100) {
            setCamera(minecraft, fencePos.getX() + 0.5, fencePos.getY() + 2.2,
                    fencePos.getZ() - 3.5, 25.0F, 0.0F);
        } else if (stage < 120) {
            setCamera(minecraft, slabPos.getX() + 0.5, slabPos.getY() + 2.2,
                    slabPos.getZ() - 3.5, 25.0F, 0.0F);
        } else if (stage < 140) {
            setCamera(minecraft, center.getX() + 0.5, center.getY() + 8.0,
                    center.getZ() + 4.5, 80.0F, 0.0F);
        } else if (stage < 160) {
            setCamera(minecraft, center.getX() + 0.5, center.getY() + 2.5,
                    center.getZ() + 8.5, 20.0F, 180.0F);
        } else if (stage < 180) {
            setCamera(minecraft, center.getX() + 0.5, center.getY() + 8.0,
                    center.getZ() + 7.5, 80.0F, 0.0F);
        } else if (stage < 200) {
            setCamera(minecraft, center.getX() + 0.5, center.getY() + 2.5,
                    center.getZ() + 11.5, 20.0F, 180.0F);
        } else if (stage < 215) {
            setCamera(minecraft, milkPos.getX() + 0.5, milkPos.getY() + 3.0,
                    milkPos.getZ() + 4.5, 35.0F, 180.0F);
        } else if (stage < 224) {
            setCamera(minecraft, lavaPos.getX() + 0.5, lavaPos.getY() + 3.0,
                    lavaPos.getZ() + 4.5, 35.0F, 180.0F);
        } else if (stage < 236) {
            setCamera(minecraft, lavaPos.getX() + 0.5, lavaPos.getY() + 0.8,
                    lavaPos.getZ() + 4.0, 5.0F, 180.0F);
        } else if (stage < 248) {
            setCamera(minecraft, lavaWaterPos.getX() + 0.5, lavaWaterPos.getY() + 2.2,
                    lavaWaterPos.getZ() + 4.5, 25.0F, 180.0F);
        } else if (stage < 262) {
            setCamera(minecraft, center.getX() - 10.0, center.getY() + 60.5,
                    center.getZ() + 0.5, 0.0F, -90.0F);
        } else if (stage < 282) {
            setCamera(minecraft, gasPos.getX() + 0.5, gasPos.getY() + 1.5,
                    gasPos.getZ() + 4.0, -6.0F, 180.0F);
        } else if (stage < 294) {
            setCamera(minecraft, fencePoolPos.getX() + 0.5, fencePoolPos.getY() + 3.2,
                    fencePoolPos.getZ() + 0.5, 80.0F, 0.0F);
        } else if (stage < 306) {
            setCamera(minecraft, fencePoolPos.getX() + 0.5, fencePoolPos.getY() + 1.0,
                    fencePoolPos.getZ() + 3.5, 8.0F, 180.0F);
        } else if (stage < 338) {
            setCamera(minecraft, center.getX() - 2.0, center.getY() + 16.0,
                    center.getZ() + 11.0, 36.0F, 180.0F);
        } else if (stage < 350) {
            setCamera(minecraft, columnTopPos.getX() + 8.5, columnTopPos.getY() - 6.0,
                    columnTopPos.getZ() + 0.5, 0.0F, 90.0F);
        } else if (stage < 360) {
            int elapsed = stage - 338;
            double bottomY = columnTopPos.getY() - 4.0 - elapsed;
            setCamera(minecraft, columnTopPos.getX() + 2.5, bottomY - 2.5,
                    columnTopPos.getZ() + 0.5, -55.0F, 90.0F);
        } else if (stage < 375) {
            setCamera(minecraft, paneTankPos.getX() + 0.5, paneTankPos.getY() + 1.5,
                    paneTankPos.getZ() + 4.5, 10.0F, 180.0F);
        } else if (stage < 390) {
            setCamera(minecraft, paneTankPos.getX() + 0.5, paneTankPos.getY() + 3.6,
                    paneTankPos.getZ() + 2.5, 45.0F, 180.0F);
        } else if (stage < 430) {
            setCamera(minecraft, center.getX() - 2.0, center.getY() + 12.5,
                    center.getZ() + 14.5, 32.0F, 180.0F);
        } else if (stage < 446) {
            setCamera(minecraft, lavaSidePos.getX() + 0.5, lavaSidePos.getY() + 2.0,
                    lavaSidePos.getZ() + 4.5, 18.0F, 180.0F);
        } else if (stage < 460) {
            setCamera(minecraft, lavaFallPos.getX() + 5.5, lavaFallPos.getY() - 1.0,
                    lavaFallPos.getZ() + 0.5, 12.0F, 90.0F);
        } else if (stage < 464) {
            setCamera(minecraft, seamPos.getX() + 1.5, seamPos.getY() + 2.2,
                    seamPos.getZ() + 5.5, 22.0F, 180.0F);
        } else if (stage < 468) {
            setCamera(minecraft, seamPos.getX() + 6.0, seamPos.getY() + 3.0,
                    seamPos.getZ() + 1.0, 24.0F, 90.0F);
        } else if (stage < 475) {
            setCamera(minecraft, seamPos.getX() + 1.5, seamPos.getY() + 4.5,
                    seamPos.getZ() + 4.5, 58.0F, 180.0F);
        } else if (stage < 496) {
            setCamera(minecraft, lavaSlowPos.getX() + 3.0, lavaSlowPos.getY() + 4.0,
                    lavaSlowPos.getZ() + 4.5, 32.0F, 180.0F);
        } else if (stage < 543) {
            setCamera(minecraft, trenchPos.getX() + 0.5, trenchPos.getY() + 5.0,
                    trenchPos.getZ() + 6.5, 38.0F, 180.0F);
        } else if (stage < 594) {
            setCamera(minecraft, stairClickPos.getX() + 0.5, stairClickPos.getY() + 4.5,
                    stairClickPos.getZ() + 5.5, 35.0F, 180.0F);
        } else if (stage < 641) {
            setCamera(minecraft, stairTrenchPos.getX() + 0.5, stairTrenchPos.getY() + 5.0,
                    stairTrenchPos.getZ() + 6.5, 38.0F, 180.0F);
        } else if (stage < 691) {
            setCamera(minecraft, groundPourPos.getX() + 0.5, groundPourPos.getY() + 4.5,
                    groundPourPos.getZ() + 6.5, 35.0F, 180.0F);
        } else if (stage < 860) {
            setCamera(minecraft, highFallPos.getX() + 5.5, highFallPos.getY() + 2.0,
                    highFallPos.getZ() + 8.5, 22.0F, 145.0F);
        }
        if (stage == 460) {
            server.execute(() -> setupSeam(server.overworld()));
        }
        if (stage == 463) {
            server.execute(() -> logSeam(server.overworld(), "stage463"));
            capture(minecraft, "fluid_playtest_seam_front.png");
        }
        if (stage == 467) {
            server.execute(() -> logSeam(server.overworld(), "stage467"));
            capture(minecraft, "fluid_playtest_seam_side.png");
        }
        if (stage == 468) {
            server.execute(() -> setupLavaSlow(server.overworld()));
        }
        if (stage == 471) {
            server.execute(() -> logSeam(server.overworld(), "stage471"));
            capture(minecraft, "fluid_playtest_seam_top.png");
        }
        if (stage == 472 || stage == 480 || stage == 488 || stage == 494) {
            int at = stage - 468;
            server.execute(() -> logLavaSlow(server.overworld(), at));
        }
        if (stage == 478) {
            capture(minecraft, "fluid_playtest_lava_slow_early.png");
        }
        if (stage == 488) {
            capture(minecraft, "fluid_playtest_lava_slow_late.png");
        }
        if (stage == 494) {
            capture(minecraft, "fluid_playtest_lava_slow_end.png");
        }
        if (stage == 496) {
            server.execute(() -> setupTrench(server.overworld()));
        }
        if (stage == 499) {
            server.execute(() -> pourTrench(server.overworld(), server));
        }
        if (stage == 499 || stage == 503 || stage == 507 || stage == 513
                || stage == 521 || stage == 531 || stage == 541) {
            int at = stage - 499;
            server.execute(() -> logTrench(server.overworld(), at));
        }
        if (stage == 500) {
            capture(minecraft, "fluid_playtest_trench_01.png");
        } else if (stage == 502) {
            capture(minecraft, "fluid_playtest_trench_03.png");
        } else if (stage == 504) {
            capture(minecraft, "fluid_playtest_trench_05.png");
        } else if (stage == 506) {
            capture(minecraft, "fluid_playtest_trench_07.png");
        } else if (stage == 510) {
            capture(minecraft, "fluid_playtest_trench_11.png");
        } else if (stage == 516) {
            capture(minecraft, "fluid_playtest_trench_17.png");
        } else if (stage == 526) {
            capture(minecraft, "fluid_playtest_trench_27.png");
        } else if (stage == 540) {
            capture(minecraft, "fluid_playtest_trench_41.png");
        }
        if (stage == 543) {
            server.execute(() -> setupStairClick(server.overworld()));
        }
        if (stage == 546) {
            capture(minecraft, "fluid_playtest_stair_click_before.png");
        }
        if (stage == 547) {
            server.execute(() -> pourStairClick(server.overworld(), server));
        }
        if (stage >= 548 && stage <= 590 && (stage - 548) % 3 == 0) {
            int at = stage - 548;
            server.execute(() -> logStairClick(server.overworld(), at));
        }
        if (stage == 549) {
            capture(minecraft, "fluid_playtest_stair_click_02.png");
        } else if (stage == 551) {
            capture(minecraft, "fluid_playtest_stair_click_04.png");
        } else if (stage == 555) {
            capture(minecraft, "fluid_playtest_stair_click_08.png");
        } else if (stage == 561) {
            capture(minecraft, "fluid_playtest_stair_click_14.png");
        } else if (stage == 573) {
            capture(minecraft, "fluid_playtest_stair_click_26.png");
        } else if (stage == 590) {
            capture(minecraft, "fluid_playtest_stair_click_43.png");
        }
        if (stage == 594) {
            server.execute(() -> setupStairTrench(server.overworld()));
        }
        if (stage == 596) {
            server.execute(() -> pourStairTrench(server.overworld(), server));
        }
        if (stage >= 596 && stage <= 640 && (stage - 596) % 2 == 0) {
            int at = stage - 596;
            server.execute(() -> logStairTrench(server.overworld(), at));
        }
        if (stage == 597) {
            capture(minecraft, "fluid_playtest_stair_trench_01.png");
        } else if (stage == 599) {
            capture(minecraft, "fluid_playtest_stair_trench_03.png");
        } else if (stage == 601) {
            capture(minecraft, "fluid_playtest_stair_trench_05.png");
        } else if (stage == 605) {
            capture(minecraft, "fluid_playtest_stair_trench_09.png");
        } else if (stage == 609) {
            capture(minecraft, "fluid_playtest_stair_trench_13.png");
        } else if (stage == 615) {
            capture(minecraft, "fluid_playtest_stair_trench_19.png");
        } else if (stage == 625) {
            capture(minecraft, "fluid_playtest_stair_trench_29.png");
        } else if (stage == 640) {
            capture(minecraft, "fluid_playtest_stair_trench_44.png");
            server.execute(() -> setupGroundPour(server.overworld()));
        }
        if (stage == 642) {
            server.execute(() -> pourGround(server.overworld(), server));
        }
        if (stage >= 642 && stage <= 690 && (stage - 642) % 2 == 0) {
            int at = stage - 642;
            server.execute(() -> logGroundPour(server.overworld(), at));
        }
        if (stage == 643) {
            capture(minecraft, "fluid_playtest_ground_pour_01.png");
        } else if (stage == 645) {
            capture(minecraft, "fluid_playtest_ground_pour_03.png");
        } else if (stage == 647) {
            capture(minecraft, "fluid_playtest_ground_pour_05.png");
        } else if (stage == 651) {
            capture(minecraft, "fluid_playtest_ground_pour_09.png");
        } else if (stage == 655) {
            capture(minecraft, "fluid_playtest_ground_pour_13.png");
        } else if (stage == 661) {
            capture(minecraft, "fluid_playtest_ground_pour_19.png");
        } else if (stage == 671) {
            capture(minecraft, "fluid_playtest_ground_pour_29.png");
        } else if (stage == 690) {
            capture(minecraft, "fluid_playtest_ground_pour_48.png");
            server.execute(() -> setupHighFall(server.overworld()));
        }
        if (stage == 692) {
            server.execute(() -> pourHighFall(server.overworld(), server));
        }
        if (stage >= 692 && stage <= 840 && (stage - 692) % 2 == 0) {
            int at = stage - 692;
            server.execute(() -> logHighFall(server.overworld(), at));
        }
        if (stage == 693) {
            capture(minecraft, "fluid_playtest_high_fall_01.png");
        } else if (stage == 695) {
            capture(minecraft, "fluid_playtest_high_fall_03.png");
        } else if (stage == 697) {
            capture(minecraft, "fluid_playtest_high_fall_05.png");
        } else if (stage == 701) {
            capture(minecraft, "fluid_playtest_high_fall_09.png");
        } else if (stage == 705) {
            capture(minecraft, "fluid_playtest_high_fall_13.png");
        } else if (stage == 711) {
            capture(minecraft, "fluid_playtest_high_fall_19.png");
        } else if (stage == 721) {
            capture(minecraft, "fluid_playtest_high_fall_29.png");
        } else if (stage == 735) {
            capture(minecraft, "fluid_playtest_high_fall_43.png");
        } else if (stage == 750) {
            capture(minecraft, "fluid_playtest_high_fall_58.png");
        } else if (stage == 760) {
            capture(minecraft, "fluid_playtest_high_fall_68.png");
        } else if (stage == 780) {
            capture(minecraft, "fluid_playtest_high_fall_88.png");
        } else if (stage == 810) {
            capture(minecraft, "fluid_playtest_high_fall_118.png");
        } else if (stage == 840) {
            capture(minecraft, "fluid_playtest_high_fall_148.png");
        }
        if (stage >= 0 && stage <= 80) {
            int at = stage;
            server.execute(() -> logFlow(server.overworld(), at));
        }
        if (stage == 5 && !bucketPoured) {
            bucketPoured = true;
            server.execute(() -> pourSlabBucket(server.overworld(), server));
        }
        if (stage == 310) {
            server.execute(() -> setupOutflow(server.overworld()));
        }
        if (stage >= 310 && stage <= 336) {
            int at = stage - 310;
            server.execute(() -> logOutflow(server.overworld(), at));
        }
        if (stage == 338) {
            server.execute(() -> setupColumn(server.overworld()));
        }
        if (stage >= 338 && stage <= 358) {
            int at = stage - 338;
            server.execute(() -> logColumn(server.overworld(), at));
        }
        if (stage == 405) {
            server.execute(() -> setupLavaFixtures(server.overworld()));
        }
        if (stage == 440) {
            server.execute(() -> setupLavaSidePair(server.overworld()));
        }
        if (stage == 446) {
            server.execute(() -> setupLavaFall(server.overworld()));
        }
        if (stage == 360) {
            server.execute(() -> setupPaneTank(server.overworld()));
        }
        if (stage >= 360 && stage <= 390) {
            int at = stage - 360;
            server.execute(() -> logLateClient(server, minecraft, "late" + at));
        }
        if (stage == 264) {
            server.execute(() -> {
                ElementTable table = ElementTableHolder.get();
                if (table != null) {
                    CompositionData water = WaterSpecies.fromRules();
                    GasSubstance vapor = GasSubstance.of(table, water.counts());
                    var grid = FieldManager.state(server.overworld()).gasGrid();
                    for (int dy = 1; dy <= 3; dy++) {
                        grid.tryDeposit(gasPos.getX(), gasPos.getY() + dy, gasPos.getZ(),
                                Map.of(vapor, 1.5), 500.0);
                    }
                }
            });
        }
        if (stage == 85 && !bucketPicked) {
            bucketPicked = true;
            server.execute(() -> pickSlabBucket(server.overworld(), server));
        }
        if (stage >= 5 && stage - lastLogged >= 10) {
            lastLogged = stage;
            int at = stage;
            boolean clientLog = stage == 15;
            server.execute(() -> logAll(server.overworld(), "stage" + at));
            if (clientLog) {
                logClient(minecraft, "stage" + at);
            }
        }
        if (stage == 14) {
            capture(minecraft, "fluid_playtest_layers_front.png");
        } else if (stage == 34) {
            capture(minecraft, "fluid_playtest_layers_top.png");
        } else if (stage == 43) {
            capture(minecraft, "fluid_playtest_stairs_early.png");
        } else if (stage == 56) {
            capture(minecraft, "fluid_playtest_stairs.png");
        } else if (stage == 74) {
            capture(minecraft, "fluid_playtest_hole.png");
        } else if (stage == 88) {
            capture(minecraft, "fluid_playtest_fence_early.png");
        } else if (stage == 98) {
            capture(minecraft, "fluid_playtest_fence.png");
        } else if (stage == 114) {
            capture(minecraft, "fluid_playtest_slab.png");
        } else if (stage == 134) {
            capture(minecraft, "fluid_playtest_matrix_row1_top.png");
        } else if (stage == 154) {
            capture(minecraft, "fluid_playtest_matrix_row1_low.png");
        } else if (stage == 174) {
            capture(minecraft, "fluid_playtest_matrix_row2_top.png");
        } else if (stage == 194) {
            capture(minecraft, "fluid_playtest_matrix_row2_low.png");
        } else if (stage == 209) {
            logClient(minecraft, "stage209");
            capture(minecraft, "fluid_playtest_milk.png");
        } else if (stage == 221) {
            logClient(minecraft, "stage221");
            capture(minecraft, "fluid_playtest_lava.png");
        } else if (stage == 232) {
            logClient(minecraft, "stage232");
            capture(minecraft, "fluid_playtest_lava_side.png");
        } else if (stage == 244) {
            logClient(minecraft, "stage244");
            capture(minecraft, "fluid_playtest_lava_water.png");
        } else if (stage == 258) {
            logClient(minecraft, "stage258");
            capture(minecraft, "fluid_playtest_far.png");
        } else if (stage == 278) {
            logClient(minecraft, "stage278");
            capture(minecraft, "fluid_playtest_gas.png");
        } else if (stage == 290) {
            logClient(minecraft, "stage290");
            capture(minecraft, "fluid_playtest_fence_pool_top.png");
        } else if (stage == 302) {
            logClient(minecraft, "stage302");
            capture(minecraft, "fluid_playtest_fence_pool_side.png");
        } else if (stage == 314) {
            logLateClient(server, minecraft, "stage314");
            capture(minecraft, "fluid_playtest_outflow_early.png");
        } else if (stage == 334) {
            logLateClient(server, minecraft, "stage334");
            capture(minecraft, "fluid_playtest_outflow_late.png");
        } else if (stage == 342) {
            logLateClient(server, minecraft, "stage342");
            capture(minecraft, "fluid_playtest_column_side_early.png");
        } else if (stage == 348) {
            logLateClient(server, minecraft, "stage348");
            capture(minecraft, "fluid_playtest_column_side_late.png");
        } else if (stage == 352) {
            logLateClient(server, minecraft, "stage352");
            capture(minecraft, "fluid_playtest_column_underside.png");
        } else if (stage == 366) {
            logLateClient(server, minecraft, "stage366");
            capture(minecraft, "fluid_playtest_pane_front.png");
        } else if (stage == 381) {
            logLateClient(server, minecraft, "stage381");
            capture(minecraft, "fluid_playtest_pane_top.png");
        } else if (stage == 416) {
            server.execute(() -> logLavaFixtures(server.overworld(), "stage416"));
            capture(minecraft, "fluid_playtest_lava_stairs.png");
        } else if (stage == 442) {
            server.execute(() -> logLavaSide(server.overworld(), "stage442"));
            capture(minecraft, "fluid_playtest_lava_side_pair.png");
        } else if (stage == 449) {
            server.execute(() -> logLavaSide(server.overworld(), "stage449"));
            capture(minecraft, "fluid_playtest_lava_fall.png");
        }
        if (stage >= 842 && System.getenv("ELESORA_SCENE_EXIT") != null
                && PENDING.get() == 0 && !exited && !chunkCheckPending) {
            int unready = chunkUnready;
            if (unready == 0) {
                exited = true;
                Elesora.LOGGER.info("fluid playtest scene: exit requested stage={} chunksReady=true", stage);
                minecraft.stop();
            } else {
                if (unready > 0 && !exitWaitingLogged) {
                    exitWaitingLogged = true;
                    Elesora.LOGGER.info("fluid playtest scene: exit waiting for chunks stage={} unready={}",
                            stage, unready);
                }
                chunkUnready = -1;
                chunkCheckPending = true;
                server.execute(() -> {
                    chunkUnready = unreadyChunks(server);
                    chunkCheckPending = false;
                });
            }
        }
    }

    private static int unreadyChunks(MinecraftServer server) {
        ServerLevel level = server.overworld();
        int radius = Math.max(2, server.getPlayerList().getViewDistance());
        ChunkPos centerChunk = new ChunkPos(center);
        int unready = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                int chunkX = centerChunk.x + dx;
                int chunkZ = centerChunk.z + dz;
                if (level.getChunkSource().getChunkNow(chunkX, chunkZ) == null) {
                    unready++;
                    continue;
                }
                ChunkHolder holder = level.getChunkSource().chunkMap
                        .getVisibleChunkIfPresent(ChunkPos.asLong(chunkX, chunkZ));
                if (holder == null || !holder.isReadyForSaving()) {
                    unready++;
                }
            }
        }
        return unready;
    }

    private static void setCamera(Minecraft minecraft, double x, double y, double z,
                                  float pitch, float yaw) {
        minecraft.player.setPos(x, y, z);
        minecraft.player.setXRot(pitch);
        minecraft.player.setYRot(yaw);
    }

    private static void setup(ServerLevel level, Minecraft minecraft) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            Elesora.LOGGER.error("fluid playtest scene: missing element table or water species");
            setupDone = true;
            return;
        }
        if (!FluidServerRuntime.active(level)) {
            FluidServerRuntime.enable(level, water, Set.of(water));
        }
        FluidServerRuntime.clear(level);
        level.setDayTime(6000L);
        level.setWeatherParameters(20000000, 0, false, false);
        for (int dx = -14; dx <= 14; dx++) {
            for (int dz = -5; dz <= 13; dz++) {
                level.setBlock(center.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), 2);
                for (int dy = 0; dy <= 4; dy++) {
                    level.setBlock(center.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        for (int dx = -14; dx <= 14; dx++) {
            level.setBlock(center.offset(dx, 0, -5), Blocks.BARRIER.defaultBlockState(), 2);
            level.setBlock(center.offset(dx, 0, 13), Blocks.BARRIER.defaultBlockState(), 2);
        }
        for (int dz = -5; dz <= 13; dz++) {
            level.setBlock(center.offset(-14, 0, dz), Blocks.BARRIER.defaultBlockState(), 2);
            level.setBlock(center.offset(14, 0, dz), Blocks.BARRIER.defaultBlockState(), 2);
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    level.setBlock(layersPos.offset(dx, 0, dz), Blocks.GLASS.defaultBlockState(), 2);
                }
            }
        }
        level.setBlock(layersPos, Blocks.AIR.defaultBlockState(), 2);
        var pair = LiquidDemoSamples.immisciblePair(table);
        if (pair.isPresent()) {
            double capacity = LiquidAccess.capacity(level, layersPos);
            double ambient = LiquidAccess.ambient(level, layersPos);
            for (int index = 0; index < 2; index++) {
                List<ElementCount> counts = pair.get().get(index);
                CompositionData species = new CompositionData(
                        GasSubstance.of(table, counts).formula(), counts);
                LiquidAccess.add(level, layersPos, species, 2.0, capacity * 0.051, ambient);
            }
        }
        level.setBlock(stairsPos, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, false), 2);
        double stairCapacity = LiquidGeometry.capacity(level.getBlockState(stairsPos), level, stairsPos);
        FluidServerRuntime.commit(level, Map.of(stairsPos,
                WorldgenWaterBaseline.sourceCell(table, water, 300.0, stairCapacity)));
        level.setBlock(holePos.below(), Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(holePos, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(holeSource, Blocks.AIR.defaultBlockState(), 2);
        FluidServerRuntime.commit(level, Map.of(holeSource,
                WorldgenWaterBaseline.sourceCell(table, water, 300.0, LiquidGeometry.fullVolume())));
        level.setBlock(fencePos, Blocks.OAK_FENCE.defaultBlockState(), 2);
        level.setBlock(fenceWaterPos, Blocks.AIR.defaultBlockState(), 2);
        FluidServerRuntime.commit(level, Map.of(fenceWaterPos,
                WorldgenWaterBaseline.sourceCell(table, water, 300.0, LiquidGeometry.fullVolume())));
        level.setBlock(slabPos, Blocks.OAK_SLAB.defaultBlockState()
                .setValue(SlabBlock.TYPE, SlabType.BOTTOM), 2);
        level.setBlock(slabPos.below(), Blocks.STONE.defaultBlockState(), 2);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    level.setBlock(slabPos.offset(dx, 0, dz), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        MATRIX.clear();
        int row1 = 4;
        placeMatrix(level, table, water, "slab_top", center.offset(-13, 0, row1),
                Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        placeMatrix(level, table, water, "slab_double", center.offset(-10, 0, row1),
                Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.DOUBLE));
        placeMatrix(level, table, water, "stairs_east", center.offset(-7, 0, row1),
                Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
        placeMatrix(level, table, water, "stairs_south", center.offset(-4, 0, row1),
                Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
        placeMatrix(level, table, water, "stairs_west", center.offset(-1, 0, row1),
                Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
        placeMatrix(level, table, water, "stairs_north", center.offset(2, 0, row1),
                Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH));
        placeMatrix(level, table, water, "fence", center.offset(5, 0, row1),
                Blocks.OAK_FENCE.defaultBlockState());
        placeMatrix(level, table, water, "wall", center.offset(8, 0, row1),
                Blocks.COBBLESTONE_WALL.defaultBlockState());
        placeMatrix(level, table, water, "chain", center.offset(11, 0, row1),
                Blocks.CHAIN.defaultBlockState());
        int row2 = 7;
        placeMatrix(level, table, water, "trapdoor_closed", center.offset(-13, 0, row2),
                Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(BlockStateProperties.OPEN, false));
        placeMatrix(level, table, water, "trapdoor_open", center.offset(-10, 0, row2),
                Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(BlockStateProperties.OPEN, true));
        placeMatrix(level, table, water, "fence_gate", center.offset(-7, 0, row2),
                Blocks.OAK_FENCE_GATE.defaultBlockState());
        BlockPos panePos = center.offset(-4, 0, row2);
        level.setBlock(panePos.below(), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(panePos, Blocks.GLASS_PANE.defaultBlockState(), 2);
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            level.setBlock(panePos.relative(direction), Blocks.BARRIER.defaultBlockState(), 2);
        }
        BlockPos paneWater = panePos.east();
        level.setBlock(paneWater.below(), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(paneWater, Blocks.AIR.defaultBlockState(), 2);
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (direction != Direction.WEST) {
                level.setBlock(paneWater.relative(direction), Blocks.BARRIER.defaultBlockState(), 2);
            }
        }
        FluidServerRuntime.commit(level, Map.of(paneWater,
                WorldgenWaterBaseline.sourceCell(table, water, 300.0, LiquidGeometry.fullVolume())));
        MATRIX.add(new MatrixFixture("glass_pane_water", panePos, paneWater));
        CompositionData milk = WaterSpecies.fromItem(ResourceLocation.parse("elesora:milk_bucket"), table);
        CompositionData lava = WaterSpecies.fromItem(ResourceLocation.parse("minecraft:lava_bucket"), table);
        for (BlockPos slot : new BlockPos[]{milkPos, lavaPos}) {
            level.setBlock(slot.below(), Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(slot, Blocks.AIR.defaultBlockState(), 2);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dz != 0) {
                        level.setBlock(slot.offset(dx, 0, dz), Blocks.GLASS.defaultBlockState(), 2);
                    }
                }
            }
        }
        if (!milk.empty()) {
            FluidServerRuntime.commit(level, Map.of(milkPos,
                    WorldgenWaterBaseline.sourceCell(table, milk, 300.0, LiquidGeometry.fullVolume())));
        }
        if (!lava.empty()) {
            FluidServerRuntime.commit(level, Map.of(lavaPos,
                    WorldgenWaterBaseline.sourceCell(table, lava, 1300.0, LiquidGeometry.fullVolume())));
        }
        level.setBlock(lavaWaterPos.below(), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(lavaWaterHot.below(), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(lavaWaterPos, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(lavaWaterHot, Blocks.AIR.defaultBlockState(), 2);
        FluidServerRuntime.commit(level, Map.of(
                lavaWaterPos, WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                        LiquidGeometry.fullVolume()),
                lavaWaterHot, WorldgenWaterBaseline.sourceCell(table, lava, 1300.0,
                        LiquidGeometry.fullVolume())));
        level.setBlock(gasPos.below(), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(gasPos, Blocks.AIR.defaultBlockState(), 2);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    level.setBlock(gasPos.offset(dx, 0, dz), Blocks.GLASS.defaultBlockState(), 2);
                }
            }
        }
        for (int dy = 1; dy <= 3; dy++) {
            level.setBlock(gasPos.above(dy), Blocks.AIR.defaultBlockState(), 2);
        }
        FluidServerRuntime.commit(level, Map.of(gasPos,
                WorldgenWaterBaseline.sourceCell(table, water, 300.0, LiquidGeometry.fullVolume())));
        GasSubstance vapor = GasSubstance.of(table, water.counts());
        FieldManager.state(level).gasGrid().tryDeposit(gasPos.getX(), gasPos.getY() + 2,
                gasPos.getZ(), Map.of(vapor, 2.0), 500.0);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                level.setBlock(farPos.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), 2);
                level.setBlock(farPos.offset(dx, 0, dz), Blocks.AIR.defaultBlockState(), 2);
                if (dx != 0 || dz != 0) {
                    level.setBlock(farPos.offset(dx, 0, dz), Blocks.GLASS.defaultBlockState(), 2);
                }
            }
        }
        FluidServerRuntime.commit(level, Map.of(farPos,
                WorldgenWaterBaseline.sourceCell(table, water, 300.0, LiquidGeometry.fullVolume())));
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                BlockPos pos = fencePoolPos.offset(dx, 0, dz);
                if (Math.abs(dx) == 2 || Math.abs(dz) == 2) {
                    level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 2);
                    level.setBlock(pos, Blocks.GLASS.defaultBlockState(), 2);
                    level.setBlock(pos.above(), Blocks.GLASS.defaultBlockState(), 2);
                } else {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        BlockState poolFence = Blocks.OAK_FENCE.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true);
        level.setBlock(fencePoolPos, poolFence, 2);
        double fenceCapacity = LiquidGeometry.capacity(level.getBlockState(fencePoolPos), level,
                fencePoolPos);
        FluidServerRuntime.commit(level, Map.of(fencePoolPos,
                WorldgenWaterBaseline.sourceCell(table, water, 300.0, fenceCapacity)));
        Map<BlockPos, FluidContent> poolCells = new TreeMap<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                poolCells.put(fencePoolPos.offset(dx, 0, dz),
                        WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                                LiquidGeometry.fullVolume()));
            }
        }
        FluidServerRuntime.commit(level, poolCells);
        setupDone = true;
        Elesora.LOGGER.info("fluid playtest scene: setup center={} layers={} stairs={} hole={} source={} "
                        + "fence={} fenceWater={} slab={}",
                center, layersPos, stairsPos, holePos, holeSource, fencePos, fenceWaterPos, slabPos);
        logAll(level, "setup");
    }

    private static void placeMatrix(ServerLevel level, ElementTable table, CompositionData water,
                                    String name, BlockPos pos, BlockState state) {
        BlockState actual = state.hasProperty(BlockStateProperties.WATERLOGGED)
                ? state.setValue(BlockStateProperties.WATERLOGGED, false) : state;
        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(pos, actual, 2);
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            level.setBlock(pos.relative(direction), Blocks.BARRIER.defaultBlockState(), 2);
        }
        double capacity = LiquidGeometry.capacity(level.getBlockState(pos), level, pos);
        if (capacity > 0.0) {
            FluidServerRuntime.commit(level, Map.of(pos,
                    WorldgenWaterBaseline.sourceCell(table, water, 300.0, capacity)));
        }
        MATRIX.add(new MatrixFixture(name, pos, pos));
    }

    private static void setupOutflow(ServerLevel level) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        CompositionData water = WaterSpecies.fromRules();
        if (water.empty()) {
            return;
        }
        buildOutflow(level, table, water, "fence", outflowFencePos,
                Blocks.OAK_FENCE.defaultBlockState()
                        .setValue(BlockStateProperties.WATERLOGGED, true));
        buildOutflow(level, table, water, "stairs", outflowStairsPos,
                Blocks.OAK_STAIRS.defaultBlockState()
                        .setValue(BlockStateProperties.WATERLOGGED, true));
        buildOutflow(level, table, water, "slab", outflowSlabPos,
                Blocks.OAK_SLAB.defaultBlockState()
                        .setValue(BlockStateProperties.WATERLOGGED, true));
        Elesora.LOGGER.info("fluid playtest scene: outflow setup fence={} stairs={} slab={}",
                outflowFencePos, outflowStairsPos, outflowSlabPos);
    }

    private static void buildOutflow(ServerLevel level, ElementTable table,
                                     CompositionData water, String name, BlockPos pos,
                                     BlockState state) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                BlockPos floor = pos.offset(dx, -1, dz);
                BlockPos cell = pos.offset(dx, 0, dz);
                level.setBlock(floor, Blocks.STONE.defaultBlockState(), 2);
                boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                level.setBlock(cell, edge ? Blocks.BARRIER.defaultBlockState()
                        : Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(cell.above(), Blocks.AIR.defaultBlockState(), 2);
            }
        }
        level.setBlock(pos, state, 2);
        double capacity = LiquidGeometry.capacity(level.getBlockState(pos), level, pos);
        FluidServerRuntime.commit(level, Map.of(pos,
                WorldgenWaterBaseline.sourceCell(table, water, 300.0, capacity)));
        Elesora.LOGGER.info("fluid playtest scene: outflow base {} pos={} capacity={} state={}",
                name, pos, capacity, level.getBlockState(pos));
    }

    private static void logOutflow(ServerLevel level, int tick) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        StringBuilder line = new StringBuilder();
        for (String name : new String[]{"fence", "stairs", "slab"}) {
            BlockPos pos = switch (name) {
                case "fence" -> outflowFencePos;
                case "stairs" -> outflowStairsPos;
                default -> outflowSlabPos;
            };
            double centerVol = VolumeModel.volume(table, FluidServerRuntime.cell(level, pos));
            double neighborVol = 0.0;
            int neighborCells = 0;
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (dx == 0 && dz == 0) {
                        continue;
                    }
                    double vol = VolumeModel.volume(table,
                            FluidServerRuntime.cell(level, pos.offset(dx, 0, dz)));
                    neighborVol += vol;
                    if (vol > 1.0e-9) {
                        neighborCells++;
                    }
                }
            }
            line.append(' ').append(name).append("=center:").append(centerVol)
                    .append(",neighbors:").append(neighborVol)
                    .append(",cells:").append(neighborCells);
        }
        Elesora.LOGGER.info("fluid playtest scene: outflow tick={}{}", tick, line);
    }

    private static void setupColumn(ServerLevel level) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        CompositionData water = WaterSpecies.fromRules();
        if (water.empty()) {
            return;
        }
        Map<BlockPos, FluidContent> cells = new TreeMap<>();
        for (int dy = 0; dy <= 4; dy++) {
            BlockPos pos = columnTopPos.below(dy);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            cells.put(pos, WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                    LiquidGeometry.fullVolume()));
        }
        for (int dy = 5; dy <= 12; dy++) {
            level.setBlock(columnTopPos.below(dy), Blocks.AIR.defaultBlockState(), 2);
        }
        FluidServerRuntime.commit(level, cells);
        Elesora.LOGGER.info("fluid playtest scene: column setup top={} cells={}", columnTopPos,
                cells.size());
    }

    private static void logColumn(ServerLevel level, int tick) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        StringBuilder levels = new StringBuilder();
        int lowest = 99;
        double total = 0.0;
        for (int dy = 0; dy <= 14; dy++) {
            BlockPos pos = columnTopPos.below(dy);
            double vol = VolumeModel.volume(table, FluidServerRuntime.cell(level, pos));
            total += vol;
            if (vol > 1.0e-9) {
                lowest = dy;
            }
            if (dy <= 14) {
                if (dy > 0) {
                    levels.append(',');
                }
                levels.append(String.format("%.3f", vol));
            }
        }
        Elesora.LOGGER.info("fluid playtest scene: column tick={} total={} lowestOffset={} levels=[{}]",
                tick, total, lowest, levels);
    }

    private static void setupLavaFixtures(ServerLevel level) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        CompositionData water = WaterSpecies.fromRules();
        CompositionData lava = WaterSpecies.fromItem(
                ResourceLocation.parse("minecraft:lava_bucket"), table);
        if (water.empty() || lava.empty()) {
            return;
        }
        for (BlockPos center : new BlockPos[]{lavaRingPos, lavaStairTopPos, lavaCoolPos}) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    BlockPos floor = center.offset(dx, -1, dz);
                    BlockPos cell = center.offset(dx, 0, dz);
                    level.setBlock(floor, Blocks.STONE.defaultBlockState(), 2);
                    boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                    level.setBlock(cell, edge ? Blocks.BARRIER.defaultBlockState()
                            : Blocks.AIR.defaultBlockState(), 2);
                    level.setBlock(cell.above(), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            level.setBlock(lavaRingPos.relative(direction),
                    Blocks.QUARTZ_STAIRS.defaultBlockState()
                            .setValue(BlockStateProperties.WATERLOGGED, false), 2);
        }
        FluidContent hot = WorldgenWaterBaseline.sourceCell(table, lava, 1300.0,
                LiquidGeometry.fullVolume());
        FluidContent cool = WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                LiquidGeometry.fullVolume());
        FluidServerRuntime.commit(level, Map.of(lavaRingPos, hot));
        level.setBlock(lavaStairTopPos, Blocks.QUARTZ_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, false), 2);
        FluidServerRuntime.commit(level, Map.of(lavaStairTopPos.above(), hot));
        FluidServerRuntime.commit(level, Map.of(lavaCoolPos, hot,
                lavaCoolPos.east(), cool));
        Elesora.LOGGER.info("fluid playtest scene: lava fixtures ring={} stairTop={} cool={}",
                lavaRingPos, lavaStairTopPos, lavaCoolPos);
        logLavaFixtures(level, "setup");
    }

    private static void setupLavaSidePair(ServerLevel level) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        CompositionData lava = WaterSpecies.fromItem(
                ResourceLocation.parse("minecraft:lava_bucket"), table);
        if (lava.empty()) {
            return;
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                BlockPos floor = lavaSidePos.offset(dx, -1, dz);
                BlockPos cell = lavaSidePos.offset(dx, 0, dz);
                level.setBlock(floor, Blocks.STONE.defaultBlockState(), 2);
                boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                level.setBlock(cell, edge ? Blocks.BARRIER.defaultBlockState()
                        : Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(cell.above(), Blocks.AIR.defaultBlockState(), 2);
            }
        }
        FluidServerRuntime.commit(level, Map.of(
                lavaSidePos, WorldgenWaterBaseline.sourceCell(table, lava, 1300.0, 0.95),
                lavaSidePos.east(), WorldgenWaterBaseline.sourceCell(table, lava, 1300.0, 0.75)));
    }

    private static void setupLavaFall(ServerLevel level) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        CompositionData lava = WaterSpecies.fromItem(
                ResourceLocation.parse("minecraft:lava_bucket"), table);
        if (lava.empty()) {
            return;
        }
        Map<BlockPos, FluidContent> cells = new TreeMap<>();
        for (int dy = 0; dy <= 2; dy++) {
            BlockPos pos = lavaFallPos.below(dy);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            cells.put(pos, WorldgenWaterBaseline.sourceCell(table, lava, 1300.0,
                    LiquidGeometry.fullVolume()));
        }
        for (int dy = 3; dy <= 8; dy++) {
            level.setBlock(lavaFallPos.below(dy), Blocks.AIR.defaultBlockState(), 2);
        }
        FluidServerRuntime.commit(level, cells);
    }

    private static void logLavaSide(ServerLevel level, String stage) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        double pairA = VolumeModel.volume(table, FluidServerRuntime.cell(level, lavaSidePos));
        double pairB = VolumeModel.volume(table, FluidServerRuntime.cell(level, lavaSidePos.east()));
        StringBuilder fall = new StringBuilder();
        for (int dy = 0; dy <= 6; dy++) {
            if (dy > 0) {
                fall.append(',');
            }
            fall.append(String.format("%.3f", VolumeModel.volume(table,
                    FluidServerRuntime.cell(level, lavaFallPos.below(dy)))));
        }
        Elesora.LOGGER.info("fluid playtest scene: lavaSide stage={} pairA={} pairB={} fall=[{}]",
                stage, pairA, pairB, fall);
    }

    private static void logLavaFixtures(ServerLevel level, String stage) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        double ringCenter = VolumeModel.volume(table, FluidServerRuntime.cell(level, lavaRingPos));
        double ringLeak = 0.0;
        boolean ringWaterlogged = false;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos side = lavaRingPos.relative(direction);
            ringLeak += VolumeModel.volume(table, FluidServerRuntime.cell(level, side));
            BlockState state = level.getBlockState(side);
            ringWaterlogged |= state.hasProperty(BlockStateProperties.WATERLOGGED)
                    && state.getValue(BlockStateProperties.WATERLOGGED);
        }
        double stairInside = VolumeModel.volume(table,
                FluidServerRuntime.cell(level, lavaStairTopPos));
        double stairAbove = VolumeModel.volume(table,
                FluidServerRuntime.cell(level, lavaStairTopPos.above()));
        double coolHot = VolumeModel.volume(table, FluidServerRuntime.cell(level, lavaCoolPos));
        double coolWater = VolumeModel.volume(table,
                FluidServerRuntime.cell(level, lavaCoolPos.east()));
        Elesora.LOGGER.info("fluid playtest scene: lavaFixture stage={} ringCenter={} ringLeak={} "
                        + "ringWaterlogged={} stairInside={} stairAbove={} coolHot={} coolWater={} "
                        + "coolState={} stairState={}",
                stage, ringCenter, ringLeak, ringWaterlogged, stairInside, stairAbove,
                coolHot, coolWater, level.getBlockState(lavaCoolPos),
                level.getBlockState(lavaStairTopPos));
    }

    private static void setupPaneTank(ServerLevel level) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        CompositionData water = WaterSpecies.fromRules();
        if (water.empty()) {
            return;
        }
        BlockPos waterRow = paneTankPos;
        BlockPos paneRow = paneTankPos.relative(Direction.SOUTH);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 2; dz++) {
                BlockPos cell = paneTankPos.offset(dx, 0, dz);
                level.setBlock(cell.below(), Blocks.STONE.defaultBlockState(), 2);
                level.setBlock(cell.above(), Blocks.AIR.defaultBlockState(), 2);
            }
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 3; dz++) {
                BlockPos cell = paneTankPos.offset(dx, 0, dz);
                boolean insideWater = dx >= -1 && dx <= 1 && dz >= -1 && dz <= 0;
                boolean pane = dx >= -1 && dx <= 1 && dz == 1;
                boolean rim = !insideWater && !pane;
                if (rim) {
                    level.setBlock(cell.below(), Blocks.STONE.defaultBlockState(), 2);
                    level.setBlock(cell, Blocks.BARRIER.defaultBlockState(), 2);
                    level.setBlock(cell.above(), Blocks.AIR.defaultBlockState(), 2);
                } else {
                    level.setBlock(cell.below(), Blocks.STONE.defaultBlockState(), 2);
                    level.setBlock(cell, Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        for (int dx = -1; dx <= 1; dx++) {
            level.setBlock(paneRow.offset(dx, 0, 0), Blocks.GLASS_PANE.defaultBlockState(), 2);
        }
        Map<BlockPos, FluidContent> cells = new TreeMap<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 0; dz++) {
                BlockPos pos = waterRow.offset(dx, 0, dz);
                cells.put(pos, WorldgenWaterBaseline.sourceCell(table, water, 300.0,
                        LiquidGeometry.fullVolume()));
            }
        }
        FluidServerRuntime.commit(level, cells);
        Elesora.LOGGER.info("fluid playtest scene: pane setup waterRow={} paneRow={} cells={} cellsCount={}",
                waterRow, paneRow, cells.size(), FluidServerRuntime.snapshot(level).size());
    }

    private static void logLateClient(MinecraftServer server, Minecraft minecraft, String stage) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        ServerLevel level = server.overworld();
        String outflow = outflowClient(minecraft, table, outflowFencePos) + " "
                + outflowClient(minecraft, table, outflowStairsPos) + " "
                + outflowClient(minecraft, table, outflowSlabPos);
        StringBuilder column = new StringBuilder();
        for (int dy = 0; dy <= 12; dy++) {
            LiquidFieldPayload.Cell cell = LiquidFieldState.cellAt(columnTopPos.below(dy));
            if (dy > 0) {
                column.append(',');
            }
            column.append(cell == null ? "0" : String.format("%.3f", cell.volume()));
        }
        LiquidFieldPayload.Cell paneWater = LiquidFieldState.cellAt(paneTankPos);
        LiquidFieldPayload.Cell paneFront = LiquidFieldState.cellAt(paneTankPos.south());
        Elesora.LOGGER.info("fluid playtest scene: lateClient {} outflow=[{}] column=[{}] paneWater={} paneFront={} totalCells={}",
                stage, outflow, column, describe(paneWater), describe(paneFront),
                LiquidFieldState.cells().size());
    }

    private static String outflowClient(Minecraft minecraft, ElementTable table, BlockPos pos) {
        LiquidFieldPayload.Cell center = LiquidFieldState.cellAt(pos);
        double neighbors = 0.0;
        int cells = 0;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                LiquidFieldPayload.Cell cell = LiquidFieldState.cellAt(pos.offset(dx, 0, dz));
                if (cell != null) {
                    neighbors += cell.volume();
                    cells++;
                }
            }
        }
        return "center=" + (center == null ? 0.0 : center.volume())
                + ",neighbors=" + neighbors + ",cells=" + cells;
    }

    private static void logFlow(ServerLevel level, int stage) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        double stairs = VolumeModel.volume(table, FluidServerRuntime.cell(level, stairsPos));
        double stairsSpread = 0.0;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            stairsSpread += VolumeModel.volume(table,
                    FluidServerRuntime.cell(level, stairsPos.relative(direction)));
        }
        double hole = VolumeModel.volume(table, FluidServerRuntime.cell(level, holePos));
        double holeBelow = VolumeModel.volume(table,
                FluidServerRuntime.cell(level, holePos.below()));
        double source = VolumeModel.volume(table, FluidServerRuntime.cell(level, holeSource));
        double fence = VolumeModel.volume(table, FluidServerRuntime.cell(level, fenceWaterPos));
        double slab = VolumeModel.volume(table, FluidServerRuntime.cell(level, slabPos));
        Elesora.LOGGER.info("fluid playtest scene: flow stage={} stairs={} spread={} waterlogged={} "
                        + "hole={} holeBelow={} source={} fence={} fenceSpread={} slab={} slabWaterlogged={}",
                stage, stairs, stairsSpread,
                level.getBlockState(stairsPos).getValue(BlockStateProperties.WATERLOGGED),
                hole, holeBelow, source, fence,
                VolumeModel.volume(table, FluidServerRuntime.cell(level, fenceWaterPos.north()))
                        + VolumeModel.volume(table, FluidServerRuntime.cell(level,
                        fenceWaterPos.south()))
                        + VolumeModel.volume(table, FluidServerRuntime.cell(level,
                        fenceWaterPos.east()))
                        + VolumeModel.volume(table, FluidServerRuntime.cell(level,
                        fenceWaterPos.west())),
                slab, level.getBlockState(slabPos).getValue(BlockStateProperties.WATERLOGGED));
    }

    private static void pourSlabBucket(ServerLevel level, MinecraftServer server) {
        if (server.getPlayerList().getPlayers().isEmpty()) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
        player.setGameMode(GameType.SURVIVAL);
        player.setInvulnerable(true);
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
        double beforeRegion = slabRegionVolume(level);
        double beforeBucket = bucketVolume(level, player.getItemInHand(InteractionHand.MAIN_HAND));
        var result = FluidBucketCompat.use(level, slabPos, player, InteractionHand.MAIN_HAND,
                Direction.UP);
        double carried = bucketVolume(level, player.getItemInHand(InteractionHand.MAIN_HAND));
        Elesora.LOGGER.info("fluid playtest scene: bucket pour result={} hand={} carried={} "
                        + "beforeTotal={} afterTotal={} regionBefore={} regionAfter={} slabState={}",
                result, player.getItemInHand(InteractionHand.MAIN_HAND).getItem(), carried,
                beforeRegion + beforeBucket, slabRegionVolume(level) + carried,
                beforeRegion, slabRegionVolume(level), level.getBlockState(slabPos));
    }

    private static void pickSlabBucket(ServerLevel level, MinecraftServer server) {
        if (server.getPlayerList().getPlayers().isEmpty()) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
        double beforeRegion = slabRegionVolume(level);
        double beforeCarried = bucketVolume(level, player.getItemInHand(InteractionHand.MAIN_HAND));
        ItemStack previous = player.getItemInHand(InteractionHand.MAIN_HAND).copy();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
        player.setItemInHand(InteractionHand.OFF_HAND, previous);
        var result = FluidBucketCompat.use(level, slabPos, player, InteractionHand.MAIN_HAND,
                Direction.UP);
        double carried = bucketVolume(level, player.getItemInHand(InteractionHand.MAIN_HAND));
        double stored = bucketVolume(level, player.getItemInHand(InteractionHand.OFF_HAND));
        Elesora.LOGGER.info("fluid playtest scene: bucket pickup result={} hand={} carried={} stored={} "
                        + "beforeTotal={} afterTotal={} regionAfter={} slabEmpty={} slabState={}",
                result, player.getItemInHand(InteractionHand.MAIN_HAND).getItem(), carried, stored,
                beforeRegion + beforeCarried, slabRegionVolume(level) + carried + stored,
                slabRegionVolume(level), FluidServerRuntime.cell(level, slabPos).empty(),
                level.getBlockState(slabPos));
    }

    private static double slabRegionVolume(ServerLevel level) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return 0.0;
        }
        double total = 0.0;
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                for (int dy = -1; dy <= 1; dy++) {
                    total += VolumeModel.volume(table,
                            FluidServerRuntime.cell(level, slabPos.offset(dx, dy, dz)));
                }
            }
        }
        return total;
    }

    private static double bucketVolume(ServerLevel level, ItemStack stack) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return 0.0;
        }
        ContentCell cell = stack.get(ElesoraComponents.CONTENT_CELL.get());
        if (cell == null || cell.empty()) {
            return stack.getItem() == Items.WATER_BUCKET ? LiquidGeometry.fullVolume() : 0.0;
        }
        return VolumeModel.volume(table, new FluidContent(cell.moles(), cell.temperature()));
    }

    private static FluidContent waterSource(ElementTable table, CompositionData water, double volume) {
        return WorldgenWaterBaseline.sourceCell(table, water, 300.0, volume);
    }

    private static void setupSeam(ServerLevel level) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        CompositionData water = WaterSpecies.fromRules();
        if (water.empty()) {
            return;
        }
        BlockPos origin = seamPos;
        for (int x = -1; x <= 4; x++) {
            for (int z = -1; z <= 3; z++) {
                level.setBlock(origin.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
                for (int dy = 0; dy <= 2; dy++) {
                    level.setBlock(origin.offset(x, dy, z), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        for (int x = -1; x <= 4; x++) {
            level.setBlock(origin.offset(x, 0, -1), Blocks.BARRIER.defaultBlockState(), 2);
            level.setBlock(origin.offset(x, 0, 3), Blocks.BARRIER.defaultBlockState(), 2);
        }
        for (int z = -1; z <= 3; z++) {
            level.setBlock(origin.offset(-1, 0, z), Blocks.BARRIER.defaultBlockState(), 2);
            level.setBlock(origin.offset(4, 0, z), Blocks.BARRIER.defaultBlockState(), 2);
        }
        for (int x = 0; x <= 3; x++) {
            level.setBlock(origin.offset(x, 0, 1), Blocks.BARRIER.defaultBlockState(), 2);
        }
        BlockPos a0 = origin;
        BlockPos a1 = origin.east();
        BlockPos a2 = origin.east(2);
        BlockPos a3 = origin.east(3);
        BlockPos b0 = origin.south(2);
        BlockPos b1 = b0.east();
        BlockPos b2 = b0.east(2);
        BlockPos b3 = b0.east(3);
        level.setBlock(a1, Blocks.OAK_SLAB.defaultBlockState()
                .setValue(SlabBlock.TYPE, SlabType.BOTTOM)
                .setValue(BlockStateProperties.WATERLOGGED, true), 2);
        level.setBlock(a2, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(StairBlock.FACING, Direction.EAST)
                .setValue(BlockStateProperties.WATERLOGGED, true), 2);
        level.setBlock(a3, Blocks.OAK_FENCE.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true), 2);
        level.setBlock(b1, Blocks.OAK_SLAB.defaultBlockState()
                .setValue(SlabBlock.TYPE, SlabType.TOP)
                .setValue(BlockStateProperties.WATERLOGGED, true), 2);
        level.setBlock(b2, Blocks.OAK_FENCE.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true), 2);
        level.setBlock(b3, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(StairBlock.FACING, Direction.WEST)
                .setValue(BlockStateProperties.HALF, Half.TOP)
                .setValue(BlockStateProperties.WATERLOGGED, true), 2);
        Map<BlockPos, FluidContent> cells = new TreeMap<>();
        cells.put(a0, waterSource(table, water, 0.70));
        double capA1 = LiquidGeometry.capacity(level.getBlockState(a1), level, a1);
        cells.put(a1, waterSource(table, water, capA1 * 0.40));
        double capA2 = LiquidGeometry.capacity(level.getBlockState(a2), level, a2);
        cells.put(a2, waterSource(table, water, capA2 * 0.40));
        double capA3 = LiquidGeometry.capacity(level.getBlockState(a3), level, a3);
        cells.put(a3, waterSource(table, water, capA3 * 0.70));
        cells.put(b0, waterSource(table, water, 0.35));
        double capB1 = LiquidGeometry.capacity(level.getBlockState(b1), level, b1);
        cells.put(b1, waterSource(table, water, capB1 * 0.70));
        double capB2 = LiquidGeometry.capacity(level.getBlockState(b2), level, b2);
        cells.put(b2, waterSource(table, water, capB2 * 0.35));
        double capB3 = LiquidGeometry.capacity(level.getBlockState(b3), level, b3);
        cells.put(b3, waterSource(table, water, capB3 * 0.70));
        FluidServerRuntime.commit(level, cells);
        Elesora.LOGGER.info("fluid playtest scene: seam setup origin={} caps=[1.000, {}, {}, {}, 1.000, {}, {}, {}]",
                origin, capA1, capA2, capA3, capB1, capB2, capB3);
        logSeam(level, "setup");
    }

    private static void logSeam(ServerLevel level, String stage) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        BlockPos origin = seamPos;
        BlockPos[] positions = {
                origin, origin.east(), origin.east(2), origin.east(3),
                origin.south(2), origin.south(2).east(), origin.south(2).east(2),
                origin.south(2).east(3)
        };
        StringBuilder line = new StringBuilder();
        for (int index = 0; index < positions.length; index++) {
            BlockPos pos = positions[index];
            BlockState state = level.getBlockState(pos);
            double volume = VolumeModel.volume(table, FluidServerRuntime.cell(level, pos));
            double capacity = LiquidGeometry.capacity(state, level, pos);
            double head = LiquidGeometry.surfaceElevation(state, level, pos, volume,
                    Math.max(1.0e-9, capacity), 1.0);
            LiquidFieldPayload.Cell client = LiquidFieldState.cellAt(pos);
            if (index > 0) {
                line.append(" | ");
            }
            line.append(index).append(":vol=").append(String.format("%.3f", volume))
                    .append(",cap=").append(String.format("%.3f", capacity))
                    .append(",head=").append(String.format("%.3f", head))
                    .append(",client=").append(client == null ? "none"
                            : String.format("%.3f", client.volume()))
                    .append(",state=").append(state.getBlock());
        }
        Elesora.LOGGER.info("fluid playtest scene: seam {} cells=[{}]", stage, line);
    }

    private static void setupLavaSlow(ServerLevel level) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        CompositionData lava = WaterSpecies.fromItem(
                ResourceLocation.parse("minecraft:lava_bucket"), table);
        if (lava.empty()) {
            return;
        }
        BlockPos origin = lavaSlowPos;
        for (int x = -1; x <= 7; x++) {
            for (int z = -1; z <= 1; z++) {
                level.setBlock(origin.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
                for (int dy = 0; dy <= 2; dy++) {
                    level.setBlock(origin.offset(x, dy, z), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        for (int x = -1; x <= 7; x++) {
            for (int dy = 0; dy <= 2; dy++) {
                level.setBlock(origin.offset(x, dy, -1), Blocks.BARRIER.defaultBlockState(), 2);
                level.setBlock(origin.offset(x, dy, 1), Blocks.BARRIER.defaultBlockState(), 2);
            }
        }
        for (int z = -1; z <= 1; z++) {
            for (int dy = 0; dy <= 2; dy++) {
                level.setBlock(origin.offset(-1, dy, z), Blocks.BARRIER.defaultBlockState(), 2);
                level.setBlock(origin.offset(7, dy, z), Blocks.BARRIER.defaultBlockState(), 2);
            }
        }
        FluidServerRuntime.commit(level, Map.of(origin,
                WorldgenWaterBaseline.sourceCell(table, lava, 1300.0,
                        LiquidGeometry.fullVolume())));
        logLavaSlow(level, 0);
    }

    private static void logLavaSlow(ServerLevel level, int tick) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        StringBuilder line = new StringBuilder();
        double total = 0.0;
        int front = -1;
        for (int x = 0; x <= 6; x++) {
            double volume = VolumeModel.volume(table,
                    FluidServerRuntime.cell(level, lavaSlowPos.east(x)));
            total += volume;
            if (volume > 1.0e-6) {
                front = x;
            }
            if (x > 0) {
                line.append(',');
            }
            line.append(String.format("%.3f", volume));
        }
        Elesora.LOGGER.info("fluid playtest scene: lavaSlow tick={} front={} total={} cells=[{}]",
                tick, front, total, line);
    }

    private static void setupTrench(ServerLevel level) {
        BlockPos origin = trenchPos;
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                level.setBlock(origin.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
                for (int dy = 0; dy <= 3; dy++) {
                    level.setBlock(origin.offset(x, dy, z), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        for (int dy = 0; dy <= 2; dy++) {
            for (int x = -4; x <= 4; x++) {
                level.setBlock(origin.offset(x, dy, -4), Blocks.BARRIER.defaultBlockState(), 2);
                level.setBlock(origin.offset(x, dy, 4), Blocks.BARRIER.defaultBlockState(), 2);
            }
            for (int z = -4; z <= 4; z++) {
                level.setBlock(origin.offset(-4, dy, z), Blocks.BARRIER.defaultBlockState(), 2);
                level.setBlock(origin.offset(4, dy, z), Blocks.BARRIER.defaultBlockState(), 2);
            }
        }
        for (int dy = 0; dy <= 1; dy++) {
            level.setBlock(origin.offset(-1, dy, -1), Blocks.OAK_PLANKS.defaultBlockState(), 2);
            level.setBlock(origin.offset(0, dy, -1), Blocks.OAK_PLANKS.defaultBlockState(), 2);
            level.setBlock(origin.offset(1, dy, -1), Blocks.OAK_PLANKS.defaultBlockState(), 2);
            for (int z = 0; z <= 1; z++) {
                level.setBlock(origin.offset(-1, dy, z), Blocks.OAK_PLANKS.defaultBlockState(), 2);
                level.setBlock(origin.offset(1, dy, z), Blocks.OAK_PLANKS.defaultBlockState(), 2);
            }
        }
        Elesora.LOGGER.info("fluid playtest scene: trench setup origin={}", origin);
    }

    private static void pourTrench(ServerLevel level, MinecraftServer server) {
        if (server.getPlayerList().getPlayers().isEmpty()) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
        player.setGameMode(GameType.SURVIVAL);
        player.setInvulnerable(true);
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
        var result = FluidBucketCompat.use(level, trenchPos, player, InteractionHand.MAIN_HAND,
                Direction.UP);
        Elesora.LOGGER.info("fluid playtest scene: trench pour result={} held={}",
                result, player.getItemInHand(InteractionHand.MAIN_HAND).getItem());
        logTrench(level, 0);
    }

    private static void logTrench(ServerLevel level, int tick) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        BlockPos origin = trenchPos;
        double center = VolumeModel.volume(table, FluidServerRuntime.cell(level, origin));
        double gap = VolumeModel.volume(table, FluidServerRuntime.cell(level, origin.south()));
        double front = VolumeModel.volume(table,
                FluidServerRuntime.cell(level, origin.south(2)));
        double total = 0.0;
        int cells = 0;
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                double volume = VolumeModel.volume(table,
                        FluidServerRuntime.cell(level, origin.offset(x, 0, z)));
                total += volume;
                if (volume > 1.0e-9) {
                    cells++;
                }
            }
        }
        Elesora.LOGGER.info("fluid playtest scene: trench tick={} center={} gap={} front={} total={} cells={}",
                tick, center, gap, front, total, cells);
    }

    private static void setupStairTrench(ServerLevel level) {
        BlockPos origin = stairTrenchPos;
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                level.setBlock(origin.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
                for (int dy = 0; dy <= 3; dy++) {
                    level.setBlock(origin.offset(x, dy, z), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        for (int dy = 0; dy <= 2; dy++) {
            for (int x = -4; x <= 4; x++) {
                level.setBlock(origin.offset(x, dy, -4), Blocks.BARRIER.defaultBlockState(), 2);
                level.setBlock(origin.offset(x, dy, 4), Blocks.BARRIER.defaultBlockState(), 2);
            }
            for (int z = -4; z <= 4; z++) {
                level.setBlock(origin.offset(-4, dy, z), Blocks.BARRIER.defaultBlockState(), 2);
                level.setBlock(origin.offset(4, dy, z), Blocks.BARRIER.defaultBlockState(), 2);
            }
        }
        for (int x = -1; x <= 1; x++) {
            level.setBlock(origin.offset(x, 0, -1), Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(StairBlock.FACING, Direction.SOUTH), 2);
        }
        for (int z = 0; z <= 1; z++) {
            level.setBlock(origin.offset(-1, 0, z), Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(StairBlock.FACING, Direction.EAST), 2);
            level.setBlock(origin.offset(1, 0, z), Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(StairBlock.FACING, Direction.WEST), 2);
        }
        Elesora.LOGGER.info("fluid playtest scene: stairTrench setup origin={}", origin);
    }

    private static void pourStairTrench(ServerLevel level, MinecraftServer server) {
        if (server.getPlayerList().getPlayers().isEmpty()) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
        player.setGameMode(GameType.SURVIVAL);
        player.setInvulnerable(true);
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
        var result = FluidBucketCompat.use(level, stairTrenchPos, player,
                InteractionHand.MAIN_HAND, Direction.UP);
        Elesora.LOGGER.info("fluid playtest scene: stairTrench pour result={} held={}",
                result, player.getItemInHand(InteractionHand.MAIN_HAND).getItem());
        logStairTrench(level, 0);
    }

    private static void logStairTrench(ServerLevel level, int tick) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        BlockPos origin = stairTrenchPos;
        double center = VolumeModel.volume(table, FluidServerRuntime.cell(level, origin));
        double gap = VolumeModel.volume(table, FluidServerRuntime.cell(level, origin.south()));
        double front = VolumeModel.volume(table, FluidServerRuntime.cell(level, origin.south(2)));
        double wall = 0.0;
        int waterlogged = 0;
        for (int x = -1; x <= 1; x++) {
            BlockPos back = origin.offset(x, 0, -1);
            wall += VolumeModel.volume(table, FluidServerRuntime.cell(level, back));
            BlockState backState = level.getBlockState(back);
            if (backState.hasProperty(BlockStateProperties.WATERLOGGED)
                    && backState.getValue(BlockStateProperties.WATERLOGGED)) {
                waterlogged++;
            }
        }
        for (int z = 0; z <= 1; z++) {
            for (int x : new int[]{-1, 1}) {
                BlockPos side = origin.offset(x, 0, z);
                wall += VolumeModel.volume(table, FluidServerRuntime.cell(level, side));
                BlockState sideState = level.getBlockState(side);
                if (sideState.hasProperty(BlockStateProperties.WATERLOGGED)
                        && sideState.getValue(BlockStateProperties.WATERLOGGED)) {
                    waterlogged++;
                }
            }
        }
        double total = 0.0;
        int cells = 0;
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                for (int dy = 0; dy <= 1; dy++) {
                    double volume = VolumeModel.volume(table,
                            FluidServerRuntime.cell(level, origin.offset(x, dy, z)));
                    total += volume;
                    if (volume > 1.0e-9) {
                        cells++;
                    }
                }
            }
        }
        Elesora.LOGGER.info("fluid playtest scene: stairTrench tick={} center={} gap={} front={} wall={} waterlogged={} total={} cells={}",
                tick, center, gap, front, wall, waterlogged, total, cells);
    }

    private static void setupStairClick(ServerLevel level) {
        BlockPos origin = stairClickPos;
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                level.setBlock(origin.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
                for (int dy = 0; dy <= 3; dy++) {
                    level.setBlock(origin.offset(x, dy, z), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        for (int dy = 0; dy <= 2; dy++) {
            for (int x = -4; x <= 4; x++) {
                level.setBlock(origin.offset(x, dy, -4), Blocks.BARRIER.defaultBlockState(), 2);
                level.setBlock(origin.offset(x, dy, 4), Blocks.BARRIER.defaultBlockState(), 2);
            }
            for (int z = -4; z <= 4; z++) {
                level.setBlock(origin.offset(-4, dy, z), Blocks.BARRIER.defaultBlockState(), 2);
                level.setBlock(origin.offset(4, dy, z), Blocks.BARRIER.defaultBlockState(), 2);
            }
        }
        level.setBlock(origin, Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(StairBlock.FACING, Direction.EAST), 2);
        Elesora.LOGGER.info("fluid playtest scene: stairClick setup origin={}", origin);
    }

    private static void pourStairClick(ServerLevel level, MinecraftServer server) {
        if (server.getPlayerList().getPlayers().isEmpty()) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
        player.setGameMode(GameType.SURVIVAL);
        player.setInvulnerable(true);
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
        var result = FluidBucketCompat.use(level, stairClickPos, player,
                InteractionHand.MAIN_HAND, Direction.UP, stairClickPos.getY() + 0.95);
        Elesora.LOGGER.info("fluid playtest scene: stairClick pour result={} held={}",
                result, player.getItemInHand(InteractionHand.MAIN_HAND).getItem());
        logStairClick(level, 0);
    }

    private static void logStairClick(ServerLevel level, int tick) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        BlockPos origin = stairClickPos;
        double inside = VolumeModel.volume(table, FluidServerRuntime.cell(level, origin));
        double above = VolumeModel.volume(table, FluidServerRuntime.cell(level, origin.above()));
        double total = 0.0;
        int cells = 0;
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                for (int dy = 0; dy <= 2; dy++) {
                    double volume = VolumeModel.volume(table,
                            FluidServerRuntime.cell(level, origin.offset(x, dy, z)));
                    total += volume;
                    if (volume > 1.0e-9) {
                        cells++;
                    }
                }
            }
        }
        LiquidFieldPayload.Cell clientAbove = LiquidFieldState.cellAt(origin.above());
        Elesora.LOGGER.info("fluid playtest scene: stairClick tick={} inside={} above={} total={} cells={} clientAbove={}",
                tick, inside, above, total, cells,
                clientAbove == null ? "none" : clientAbove.volume());
    }

    private static void setupGroundPour(ServerLevel level) {
        BlockPos origin = groundPourPos;
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                level.setBlock(origin.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
                for (int dy = 0; dy <= 3; dy++) {
                    level.setBlock(origin.offset(x, dy, z), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        for (int dy = 0; dy <= 2; dy++) {
            for (int x = -4; x <= 4; x++) {
                level.setBlock(origin.offset(x, dy, -4), Blocks.BARRIER.defaultBlockState(), 2);
                level.setBlock(origin.offset(x, dy, 4), Blocks.BARRIER.defaultBlockState(), 2);
            }
            for (int z = -4; z <= 4; z++) {
                level.setBlock(origin.offset(-4, dy, z), Blocks.BARRIER.defaultBlockState(), 2);
                level.setBlock(origin.offset(4, dy, z), Blocks.BARRIER.defaultBlockState(), 2);
            }
        }
        Elesora.LOGGER.info("fluid playtest scene: groundPour setup origin={}", origin);
    }

    private static void pourGround(ServerLevel level, MinecraftServer server) {
        if (server.getPlayerList().getPlayers().isEmpty()) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
        player.setGameMode(GameType.SURVIVAL);
        player.setInvulnerable(true);
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
        var result = FluidBucketCompat.use(level, groundPourPos.below(), player,
                InteractionHand.MAIN_HAND, Direction.UP);
        Elesora.LOGGER.info("fluid playtest scene: groundPour pour result={} held={}",
                result, player.getItemInHand(InteractionHand.MAIN_HAND).getItem());
        logGroundPour(level, 0);
    }

    private static void logGroundPour(ServerLevel level, int tick) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        BlockPos origin = groundPourPos;
        double center = VolumeModel.volume(table, FluidServerRuntime.cell(level, origin));
        double cardinal = 0.0;
        double diagonal = 0.0;
        double total = 0.0;
        int cells = 0;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                double volume = VolumeModel.volume(table,
                        FluidServerRuntime.cell(level, origin.offset(dx, 0, dz)));
                total += volume;
                if (volume > 1.0e-9) {
                    cells++;
                }
                if (Math.abs(dx) + Math.abs(dz) == 1) {
                    cardinal += volume;
                } else if (Math.abs(dx) == 1 && Math.abs(dz) == 1) {
                    diagonal += volume;
                }
            }
        }
        Elesora.LOGGER.info("fluid playtest scene: groundPour tick={} center={} cardinal={} diagonal={} total={} cells={}",
                tick, center, cardinal, diagonal, total, cells);
    }

    private static void setupHighFall(ServerLevel level) {
        BlockPos origin = highFallPos;
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 10; z++) {
                for (int dy = -9; dy <= 3; dy++) {
                    level.setBlock(origin.offset(x, dy, z), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 1; z++) {
                level.setBlock(origin.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
            }
        }
        for (int x = -2; x <= 2; x++) {
            for (int z = 2; z <= 4; z++) {
                level.setBlock(origin.offset(x, -5, z), Blocks.STONE.defaultBlockState(), 2);
            }
        }
        level.setBlock(origin.offset(0, -5, 4), Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(StairBlock.FACING, Direction.NORTH), 2);
        for (int x = -3; x <= 3; x++) {
            for (int z = 5; z <= 9; z++) {
                level.setBlock(origin.offset(x, -8, z), Blocks.STONE.defaultBlockState(), 2);
            }
        }
        for (int dy = -8; dy <= 2; dy++) {
            for (int x = -4; x <= 4; x++) {
                level.setBlock(origin.offset(x, dy, -4), Blocks.BARRIER.defaultBlockState(), 2);
                level.setBlock(origin.offset(x, dy, 10), Blocks.BARRIER.defaultBlockState(), 2);
            }
            for (int z = -4; z <= 10; z++) {
                level.setBlock(origin.offset(-4, dy, z), Blocks.BARRIER.defaultBlockState(), 2);
                level.setBlock(origin.offset(4, dy, z), Blocks.BARRIER.defaultBlockState(), 2);
            }
        }
        for (int x = -3; x <= 3; x++) {
            for (int dy = -2; dy <= 2; dy++) {
                level.setBlock(origin.offset(x, dy, 2), Blocks.AIR.defaultBlockState(), 2);
            }
        }
        Elesora.LOGGER.info("fluid playtest scene: highFall setup origin={}", origin);
    }

    private static void pourHighFall(ServerLevel level, MinecraftServer server) {
        if (server.getPlayerList().getPlayers().isEmpty()) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
        player.setGameMode(GameType.SURVIVAL);
        player.setInvulnerable(true);
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
        var result = FluidBucketCompat.use(level, highFallPos.below(), player,
                InteractionHand.MAIN_HAND, Direction.UP);
        Elesora.LOGGER.info("fluid playtest scene: highFall pour result={} held={}",
                result, player.getItemInHand(InteractionHand.MAIN_HAND).getItem());
        logHighFall(level, 0);
    }

    private static void logHighFall(ServerLevel level, int tick) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        BlockPos origin = highFallPos;
        double top = 0.0;
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 1; z++) {
                top += VolumeModel.volume(table, FluidServerRuntime.cell(level, origin.offset(x, 0, z)));
            }
        }
        StringBuilder column = new StringBuilder();
        for (int dy = 0; dy >= -4; dy--) {
            if (column.length() > 0) {
                column.append(',');
            }
            column.append(String.format("%.3f",
                    VolumeModel.volume(table, FluidServerRuntime.cell(level, origin.offset(0, dy, 2)))));
        }
        double ledge = 0.0;
        for (int x = -2; x <= 2; x++) {
            for (int z = 2; z <= 4; z++) {
                ledge += VolumeModel.volume(table, FluidServerRuntime.cell(level, origin.offset(x, -4, z)));
            }
        }
        double lower = 0.0;
        for (int x = -3; x <= 3; x++) {
            for (int z = 5; z <= 9; z++) {
                lower += VolumeModel.volume(table, FluidServerRuntime.cell(level, origin.offset(x, -7, z)));
            }
        }
        double total = 0.0;
        int cells = 0;
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 10; z++) {
                for (int dy = -9; dy <= 3; dy++) {
                    double volume = VolumeModel.volume(table,
                            FluidServerRuntime.cell(level, origin.offset(x, dy, z)));
                    total += volume;
                    if (volume > 1.0e-9) {
                        cells++;
                    }
                }
            }
        }
        Elesora.LOGGER.info("fluid playtest scene: highFall tick={} top={} column=[{}] ledge={} lower={} total={} cells={}",
                tick, top, column, ledge, lower, total, cells);
    }

    private static void logAll(ServerLevel level, String stage) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return;
        }
        FluidContent layers = FluidServerRuntime.cell(level, layersPos);
        FluidContent stairs = FluidServerRuntime.cell(level, stairsPos);
        BlockPos holeBelowPos = holePos.below();
        FluidContent hole = FluidServerRuntime.cell(level, holePos);
        FluidContent holeBelow = FluidServerRuntime.cell(level, holeBelowPos);
        FluidContent source = FluidServerRuntime.cell(level, holeSource);
        FluidContent fenceWater = FluidServerRuntime.cell(level, fenceWaterPos);
        FluidContent slab = FluidServerRuntime.cell(level, slabPos);
        Map<BlockPos, FluidContent> mesh = Map.of(layersPos, layers, stairsPos, stairs,
                holePos, hole, holeBelowPos, holeBelow, holeSource, source,
                fenceWaterPos, fenceWater, slabPos, slab);
        LiquidView view = LiquidViewBuilder.build(table, mesh, Set.of(WaterSpecies.fromRules()),
                WaterSpecies.fromRules(), LiquidGeometry.forLevel(level));
        int viewLayers = 0;
        for (LiquidView.Cell cell : view.cells()) {
            if (cell.packedPos() == layersPos.asLong()) {
                viewLayers = cell.layers().size();
            }
        }
        double total = 0.0;
        for (FluidContent content : FluidServerRuntime.snapshot(level).values()) {
            total += VolumeModel.volume(table, content);
        }
        double stairSpread = 0.0;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            stairSpread += VolumeModel.volume(table,
                    FluidServerRuntime.cell(level, stairsPos.relative(direction)));
        }
        double fenceSpread = 0.0;
        for (Direction direction : Direction.values()) {
            fenceSpread += VolumeModel.volume(table,
                    FluidServerRuntime.cell(level, fenceWaterPos.relative(direction)));
        }
        StringBuilder matrix = new StringBuilder();
        for (MatrixFixture fixture : MATRIX) {
            BlockState state = level.getBlockState(fixture.blockPos());
            boolean waterlogged = state.hasProperty(BlockStateProperties.WATERLOGGED)
                    && state.getValue(BlockStateProperties.WATERLOGGED);
            matrix.append(fixture.name()).append('=')
                    .append(VolumeModel.volume(table, FluidServerRuntime.cell(level, fixture.cellPos())))
                    .append('/').append(waterlogged).append(' ');
        }
        FluidContent milkCell = FluidServerRuntime.cell(level, milkPos);
        FluidContent lavaCell = FluidServerRuntime.cell(level, lavaPos);
        FluidContent gasCell = FluidServerRuntime.cell(level, gasPos);
        double gasAmount = FieldManager.state(level).gasGrid()
                .pressureAt(gasPos.getX(), gasPos.getY() + 2, gasPos.getZ());
        Elesora.LOGGER.info("fluid playtest scene: {} totalVol={} layersVol={} layersSpecies={} "
                        + "layerCount={} layersCell={} stairsVol={} stairsWaterlogged={} stairsSpread={} "
                        + "holeVol={} holeBelowVol={} sourceVol={} fenceWaterVol={} fenceSpread={} "
                        + "slabVol={} slabWaterlogged={} milkVol={} milkState={} lavaVol={} lavaState={} "
                        + "lavaWaterHotVol={} lavaWaterHotState={} gasPoolVol={} gasPressure={} "
                        + "farVol={} matrix=[{}]",
                stage, total, VolumeModel.volume(table, layers), layers.amounts().size(),
                viewLayers, layers, VolumeModel.volume(table, stairs),
                level.getBlockState(stairsPos).getValue(BlockStateProperties.WATERLOGGED),
                stairSpread, VolumeModel.volume(table, hole), VolumeModel.volume(table, holeBelow),
                VolumeModel.volume(table, source), VolumeModel.volume(table, fenceWater), fenceSpread,
                VolumeModel.volume(table, slab),
                level.getBlockState(slabPos).getValue(BlockStateProperties.WATERLOGGED),
                VolumeModel.volume(table, milkCell), level.getBlockState(milkPos),
                VolumeModel.volume(table, lavaCell), level.getBlockState(lavaPos),
                VolumeModel.volume(table, FluidServerRuntime.cell(level, lavaWaterHot)),
                level.getBlockState(lavaWaterHot), VolumeModel.volume(table, gasCell), gasAmount,
                VolumeModel.volume(table, FluidServerRuntime.cell(level, farPos)), matrix);
    }

    private static void logClient(Minecraft minecraft, String stage) {
        LiquidFieldPayload.Cell layers = LiquidFieldState.cellAt(layersPos);
        LiquidFieldPayload.Cell stairs = LiquidFieldState.cellAt(stairsPos);
        LiquidFieldPayload.Cell hole = LiquidFieldState.cellAt(holePos.below());
        LiquidFieldPayload.Cell source = LiquidFieldState.cellAt(holeSource);
        LiquidFieldPayload.Cell fence = LiquidFieldState.cellAt(fenceWaterPos);
        LiquidFieldPayload.Cell slab = LiquidFieldState.cellAt(slabPos);
        LiquidFieldPayload.Cell milk = LiquidFieldState.cellAt(milkPos);
        LiquidFieldPayload.Cell lava = LiquidFieldState.cellAt(lavaPos);
        LiquidFieldPayload.Cell lavaHot = LiquidFieldState.cellAt(lavaWaterHot);
        LiquidFieldPayload.Cell gas = LiquidFieldState.cellAt(gasPos);
        LiquidFieldPayload.Cell far = LiquidFieldState.cellAt(farPos);
        LiquidFieldPayload.Cell fencePool = LiquidFieldState.cellAt(fencePoolPos);
        LiquidFieldPayload.Cell fencePoolEast = LiquidFieldState.cellAt(fencePoolPos.east());
        double gasAlpha = 0.0;
        for (GasVolumeState.Cell gasCell : GasVolumeState.cells()) {
            gasAlpha += gasCell.alpha();
        }
        Elesora.LOGGER.info("fluid playtest scene: client {} cells={} layers={} stairs={} holeBelow={} "
                        + "source={} fence={} slab={} milk={} lava={} lavaHot={} gasPool={} far={} "
                        + "states={}/{}/{} gasNodes={} gasAlpha={} fencePool={} fencePoolEast={}",
                stage, LiquidFieldState.cells().size(), describe(layers), describe(stairs), describe(hole),
                describe(source), describe(fence), describe(slab), describe(milk), describe(lava),
                describe(lavaHot), describe(gas), describe(far),
                minecraft.level.getBlockState(milkPos), minecraft.level.getBlockState(lavaPos),
                minecraft.level.getBlockState(lavaWaterHot), GasVolumeState.cells().size(), gasAlpha,
                describe(fencePool), describe(fencePoolEast));
    }

    private static String describe(LiquidFieldPayload.Cell cell) {
        if (cell == null) {
            return "missing";
        }
        StringBuilder layers = new StringBuilder();
        for (LiquidFieldPayload.Layer layer : cell.layers()) {
            layers.append(layer.height()).append(':').append(Integer.toHexString(layer.tint())).append(' ');
        }
        return "vol=" + cell.volume() + ",layers=" + cell.layers().size()
                + "[" + layers.toString().trim() + "],water=" + cell.water()
                + ",hot=" + cell.hot() + ",tint=" + cell.tint();
    }

    private static void capture(Minecraft minecraft, String name) {
        if (minecraft.getMainRenderTarget().width <= 0
                || minecraft.getMainRenderTarget().height <= 0) {
            Elesora.LOGGER.warn("fluid playtest scene: framebuffer not ready for {}", name);
            return;
        }
        PENDING.incrementAndGet();
        Screenshot.grab(minecraft.gameDirectory, name, minecraft.getMainRenderTarget(),
                message -> {
                    PENDING.decrementAndGet();
                    Elesora.LOGGER.info("fluid playtest scene: {} written: {}", name,
                            message.getString());
                });
        Elesora.LOGGER.info("fluid playtest scene: screenshot {} requested pos={} rot={}/{}",
                name, minecraft.player.blockPosition(), minecraft.player.getXRot(),
                minecraft.player.getYRot());
    }
}
