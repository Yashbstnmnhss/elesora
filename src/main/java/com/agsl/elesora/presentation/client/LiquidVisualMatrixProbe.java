package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.material.FluidState;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.content.ModBlocks;
import com.agsl.elesora.content.ModFluids;
import com.agsl.elesora.materialize.liquid.ContentCapacity;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.ContentField;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.LiquidFieldManager;
import com.agsl.elesora.materialize.liquid.LiquidLayers;
import com.agsl.elesora.materialize.liquid.LiquidProperties;
import com.agsl.elesora.materialize.liquid.SubstanceLiquidBlockEntity;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

final class LiquidVisualMatrixProbe {
    private static final int WAIT_COMMAND = 2;
    private static final int WAIT_STEP = 4;
    private static final int WAIT_SETTLE = 3;
    private static final int WAIT_SHOT = 12;
    private static final int FLOW_TICKS = 20;
    private static final int BREAK_TICKS = 2;
    private static final int NATURAL_TICKS = 5;
    private static final int PLATFORM_RADIUS = 6;
    private static final int PLATFORM_HEIGHT = 4;
    private static final int REGION_RADIUS = 7;
    private static final int REGION_DOWN = 3;
    private static final int REGION_UP = 6;
    private static final int DEADLINE_TICKS = 12000;
    private static final int AWAIT_TIMEOUT = 200;
    private static final int SNAPSHOT_RADIUS = 3;

    private enum Kind {
        COMMAND, SCENE, CAMERA, BREAK, BREAK_NEIGHBOUR, PLACE, PLACE_FOCUS, AWAIT_CREATIVE,
        AWAIT_FROZEN, AWAIT_UNFROZEN, AWAIT_BROKEN, AWAIT_NEIGHBOUR_AIR, AWAIT_STAIRS,
        FILL_STAIRS, STEP, WAIT, SNAPSHOT, CAPTURE, RESTORE_SERVER, RESTORE_CLIENT,
        CLEANUP_LOG, EXIT
    }

    private record Stage(Kind kind, String text, int ticks,
                         LiquidVisualMatrixPlan.Capture capture) {
        static Stage command(String command, int wait) {
            return new Stage(Kind.COMMAND, command, wait, null);
        }

        static Stage scene(LiquidVisualMatrixPlan.Capture capture) {
            return new Stage(Kind.SCENE, "", 0, capture);
        }

        static Stage camera(LiquidVisualMatrixPlan.Capture capture) {
            return new Stage(Kind.CAMERA, "", 0, capture);
        }

        static Stage breakBlock() {
            return new Stage(Kind.BREAK, "", 0, null);
        }

        static Stage breakNeighbour() {
            return new Stage(Kind.BREAK_NEIGHBOUR, "", 0, null);
        }

        static Stage place() {
            return new Stage(Kind.PLACE, "", 0, null);
        }

        static Stage placeFocus() {
            return new Stage(Kind.PLACE_FOCUS, "", 0, null);
        }

        static Stage awaitCreative() {
            return new Stage(Kind.AWAIT_CREATIVE, "", 1, null);
        }

        static Stage awaitFrozen() {
            return new Stage(Kind.AWAIT_FROZEN, "", 1, null);
        }

        static Stage awaitUnfrozen() {
            return new Stage(Kind.AWAIT_UNFROZEN, "", 1, null);
        }

        static Stage awaitBroken() {
            return new Stage(Kind.AWAIT_BROKEN, "", 1, null);
        }

        static Stage awaitNeighbourAir() {
            return new Stage(Kind.AWAIT_NEIGHBOUR_AIR, "", 1, null);
        }

        static Stage awaitStairs() {
            return new Stage(Kind.AWAIT_STAIRS, "", 1, null);
        }

        static Stage fillStairs() {
            return new Stage(Kind.FILL_STAIRS, "", 0, null);
        }

        static Stage step() {
            return new Stage(Kind.STEP, "tick step 1", WAIT_STEP, null);
        }

        static List<Stage> steps(int count) {
            List<Stage> stages = new ArrayList<>(count);
            for (int index = 0; index < count; index++) {
                stages.add(step());
            }
            return stages;
        }

        static Stage wait(int ticks) {
            return new Stage(Kind.WAIT, "", ticks, null);
        }

        static Stage snapshot(LiquidVisualMatrixPlan.Capture capture) {
            return new Stage(Kind.SNAPSHOT, "", 0, capture);
        }

        static Stage capture(LiquidVisualMatrixPlan.Capture capture) {
            return new Stage(Kind.CAPTURE, "", 0, capture);
        }

        static Stage restoreServer() {
            return new Stage(Kind.RESTORE_SERVER, "", 0, null);
        }

        static Stage restoreClient() {
            return new Stage(Kind.RESTORE_CLIENT, "", 0, null);
        }

        static Stage cleanupLog() {
            return new Stage(Kind.CLEANUP_LOG, "", 0, null);
        }

        static Stage exit() {
            return new Stage(Kind.EXIT, "", 0, null);
        }
    }

    private static boolean started;
    private static boolean finished;
    private static boolean clientSaved;
    private static volatile boolean serverSaved;
    private static volatile boolean serverPending;
    private static int awaitAttempts;
    private static boolean cameraActive;
    private static int wait;
    private static int stageIndex;
    private static int deadline;
    private static int clientTicks;
    private static List<Stage> stages = List.of();
    private static LiquidVisualMatrixPlan.Capture current;
    private static LiquidVisualMatrixSpecies.Selection mix;
    private static BlockPos origin;
    private static BlockPos focus;
    private static BlockPos stairs;
    private static BlockPos neighbour;
    private static UUID playerId;
    private static long worldSeed;
    private static long elementSeed;
    private static String worldName = "unknown";
    private static long snapshotTick;
    private static List<LiquidVisualMatrixPlan.CellView> snapshot = List.of();
    private static LiquidVisualMatrixPlan.CellState snapshotCell =
            LiquidVisualMatrixPlan.CellState.EMPTY;
    private static String snapshotHolder = "none";
    private static String snapshotBlock = "unknown";
    private static String snapshotFluid = "empty";
    private static int snapshotFluidAmount;
    private static String sceneBlockBefore = "unknown";
    private static LiquidVisualMatrixPlan.CellState sequenceCellBefore =
            LiquidVisualMatrixPlan.CellState.EMPTY;
    private static String sequenceHolderBefore = "none";
    private static String sequenceBlockBefore = "unknown";
    private static int plannedCaptures;
    private static boolean bounded;
    private static final List<LiquidVisualMatrixPlan.Entry> entries = new ArrayList<>();
    private static final AtomicInteger pendingShots = new AtomicInteger();
    private static final Map<String, Summary> summaries = new TreeMap<>();
    private static LiquidVisualMatrixChecks.Sequence checksSequence;
    private static LiquidVisualMatrixChecks.Result pendingCheck;

    private static boolean previousHideGui;
    private static boolean previousNoPhysics;
    private static int previousSlot;
    private static ItemStack previousItem = ItemStack.EMPTY;
    private static float previousXRot;
    private static float previousYRot;
    private static double previousX;
    private static double previousY;
    private static double previousZ;
    private static int previousNightVisionDuration;
    private static int previousNightVisionAmplifier;
    private static boolean hadNightVision;

    private static long savedDayTime;
    private static int savedRainTime;
    private static int savedThunderTime;
    private static int savedClearTime;
    private static boolean savedRaining;
    private static boolean savedThundering;
    private static boolean savedDaylight;
    private static boolean savedWeatherCycle;
    private static boolean savedMobSpawning;
    private static boolean savedFireTick;
    private static int savedRandomTick;
    private static GameType savedGameType = GameType.DEFAULT_MODE;
    private static boolean savedFlying;
    private static final Map<BlockPos, BlockState> regionStates = new TreeMap<>();
    private static final Map<BlockPos, CompoundTag> regionBlockEntities = new TreeMap<>();
    private static final Map<BlockPos, ContentCell> regionCells = new TreeMap<>();
    private static int restoredBlocks;
    private static int restoredCells;

    private LiquidVisualMatrixProbe() {
    }

    static void tick(Minecraft minecraft) {
        if (finished || minecraft.level == null || minecraft.player == null) {
            return;
        }
        if (!started) {
            start(minecraft);
            return;
        }
        clientTicks++;
        if (deadline-- <= 0) {
            fail(minecraft, new IllegalStateException("visual matrix deadline exceeded"));
            return;
        }
        if (cameraActive && current != null) {
            applyCamera(minecraft, current.angle());
        }
        if (serverPending) {
            return;
        }
        if (wait > 0) {
            wait--;
            return;
        }
        if (stageIndex >= stages.size()) {
            finished = true;
            return;
        }
        Stage stage = stages.get(stageIndex++);
        try {
            wait = run(minecraft, stage);
        } catch (Throwable error) {
            fail(minecraft, error);
        }
    }

    private static void start(Minecraft minecraft) {
        var server = minecraft.getSingleplayerServer();
        if (server == null || minecraft.gameMode == null || !ElementTableState.ready()) {
            return;
        }
        ElementTable table = ElementTableState.table();
        mix = LiquidVisualMatrixSpecies.choose(table);
        Elesora.LOGGER.info("liquid matrix: species pool={} fallback={} {}",
                mix.poolSize(), mix.fallback(), mix.describe());
        if (mix.fallback()) {
            Elesora.LOGGER.warn("liquid matrix: species pool fell back to pure-element species");
        }
        List<LiquidVisualMatrixPlan.Capture> selected = new ArrayList<>();
        for (LiquidVisualMatrixPlan.Capture capture : LiquidVisualMatrixPlan.captures()) {
            if (mix.supports(capture.sample())) {
                selected.add(capture);
            } else {
                Elesora.LOGGER.warn("liquid matrix: skip {} (sample {} unavailable)",
                        capture.file(), capture.sample().id());
            }
        }
        if (selected.isEmpty()) {
            Elesora.LOGGER.warn("liquid matrix: no sample can be built from the element table");
            finished = true;
            return;
        }
        plannedCaptures = selected.size();
        bounded = LiquidVisualMatrixPlan.bounded();
        playerId = minecraft.player.getUUID();
        if (minecraft.screen != null) {
            Elesora.LOGGER.info("liquid matrix: closing screen {}",
                    minecraft.screen.getClass().getSimpleName());
            minecraft.setScreen(null);
        }
        origin = minecraft.player.blockPosition().immutable();
        focus = origin.above(1);
        stairs = focus.east(1);
        neighbour = focus.south(1);
        elementSeed = table.seed();
        saveClient(minecraft);
        minecraft.options.hideGui = true;
        minecraft.player.noPhysics = true;
        serverPending = true;
        server.execute(() -> {
            try {
                setupServer(server);
            } finally {
                serverPending = false;
            }
        });
        stages = buildStages(selected);
        stageIndex = 0;
        wait = 0;
        deadline = DEADLINE_TICKS;
        started = true;
        Elesora.LOGGER.info("liquid matrix: start origin={} focus={} stairs={} neighbour={} "
                        + "captures={} bounded={} species={}", origin, focus, stairs, neighbour,
                selected.size(), bounded, mix.describe());
    }

    private static List<Stage> buildStages(List<LiquidVisualMatrixPlan.Capture> selected) {
        List<Stage> list = new ArrayList<>();
        list.add(Stage.command("tick freeze", WAIT_COMMAND));
        list.add(Stage.awaitFrozen());
        list.add(Stage.command("effect give @s minecraft:night_vision 99999 0 true", 1));
        list.add(Stage.awaitCreative());
        int index = 0;
        while (index < selected.size()) {
            LiquidVisualMatrixPlan.Capture capture = selected.get(index);
            if (capture.sequence()) {
                int end = index + 1;
                while (end < selected.size()) {
                    LiquidVisualMatrixPlan.Capture next = selected.get(end);
                    if (!next.sequence()
                            || next.caseName() != capture.caseName()
                            || next.sample() != capture.sample()
                            || next.variant() != capture.variant()
                            || next.angle() != capture.angle()) {
                        break;
                    }
                    end++;
                }
                appendSequence(list, selected.subList(index, end));
                index = end;
                continue;
            }
            appendCurated(list, capture);
            index++;
        }
        list.add(Stage.restoreServer());
        list.add(Stage.command("tick unfreeze", WAIT_COMMAND));
        list.add(Stage.awaitUnfrozen());
        list.add(Stage.command(nightVisionRestore(), 1));
        list.add(Stage.restoreClient());
        list.add(Stage.cleanupLog());
        list.add(Stage.exit());
        return List.copyOf(list);
    }

    private static void appendSequence(List<Stage> list,
                                       List<LiquidVisualMatrixPlan.Capture> group) {
        LiquidVisualMatrixPlan.Capture first = group.getFirst();
        list.add(Stage.scene(first));
        list.add(Stage.camera(first));
        list.add(Stage.wait(WAIT_SETTLE));
        list.add(Stage.snapshot(first));
        list.add(Stage.capture(first));
        if (group.size() <= 1) {
            return;
        }
        switch (first.caseName()) {
            case BREAK -> list.add(Stage.breakBlock());
            case PLACE -> list.add(Stage.placeFocus());
            default -> {
            }
        }
        for (int index = 1; index < group.size(); index++) {
            list.add(Stage.step());
            list.add(Stage.snapshot(group.get(index)));
            list.add(Stage.capture(group.get(index)));
        }
    }

    private static void appendCurated(List<Stage> list,
                                      LiquidVisualMatrixPlan.Capture capture) {
        list.add(Stage.scene(capture));
        list.add(Stage.camera(capture));
        list.add(Stage.wait(WAIT_SETTLE));
        if (capture.sample() == LiquidVisualMatrixPlan.Sample.D_STAIRS) {
            list.add(Stage.place());
            list.add(Stage.awaitStairs());
            list.add(Stage.fillStairs());
        }
        switch (capture.caseName()) {
            case SETTLED -> list.add(Stage.step());
            case BREAK -> {
                list.add(Stage.breakBlock());
                list.add(Stage.awaitBroken());
                list.addAll(Stage.steps(BREAK_TICKS));
            }
            case FLOW -> {
                list.add(Stage.breakBlock());
                list.add(Stage.awaitBroken());
                list.addAll(Stage.steps(FLOW_TICKS));
            }
            case NATURAL -> {
                list.add(Stage.breakNeighbour());
                list.add(Stage.awaitNeighbourAir());
                list.addAll(Stage.steps(NATURAL_TICKS));
            }
            case PLACE -> throw new IllegalStateException("place runs as a sequence");
        }
        list.add(Stage.wait(WAIT_SETTLE));
        list.add(Stage.snapshot(capture));
        list.add(Stage.capture(capture));
        list.add(Stage.wait(WAIT_SHOT));
    }

    private static String nightVisionRestore() {
        if (!hadNightVision) {
            return "effect clear @s minecraft:night_vision";
        }
        int seconds = Math.max(1, (int) Math.ceil(previousNightVisionDuration / 20.0));
        return "effect give @s minecraft:night_vision " + seconds + " "
                + previousNightVisionAmplifier;
    }

    private static int run(Minecraft minecraft, Stage stage) {
        switch (stage.kind()) {
            case COMMAND -> {
                send(minecraft, stage.text());
                return stage.ticks();
            }
            case SCENE -> {
                LiquidVisualMatrixPlan.Capture capture = stage.capture();
                schedule(minecraft, level -> buildScene(level, capture));
                return 0;
            }
            case CAMERA -> {
                current = stage.capture();
                cameraActive = true;
                applyCamera(minecraft, current.angle());
                Elesora.LOGGER.info("liquid matrix: camera {} xRot={} yRot={}",
                        current.angle().id(), current.angle().xRot(), current.angle().yRot());
                return 0;
            }
            case BREAK -> {
                performBreak(minecraft, focus, "break");
                return 0;
            }
            case BREAK_NEIGHBOUR -> {
                performBreak(minecraft, neighbour, "natural-neighbour-break");
                return 0;
            }
            case PLACE -> {
                performPlace(minecraft, stairs, LiquidVisualMatrixPlan.Sample.D_STAIRS);
                return 0;
            }
            case PLACE_FOCUS -> {
                performPlace(minecraft, focus, current.sample());
                return 0;
            }
            case AWAIT_CREATIVE -> {
                if (minecraft.gameMode.getPlayerMode() == GameType.CREATIVE) {
                    awaitAttempts = 0;
                    Elesora.LOGGER.info("liquid matrix: client game mode creative");
                    return 0;
                }
                if (awaitAttempts >= AWAIT_TIMEOUT) {
                    awaitAttempts = 0;
                    ELog.warn("liquid matrix: ABORT {} {} waited={} await=creative",
                            current == null ? "precondition" : current.caseName().id(),
                            current == null ? "no-capture" : current.file(), AWAIT_TIMEOUT);
                    return 0;
                }
                awaitAttempts++;
                stageIndex--;
                return 1;
            }
            case AWAIT_FROZEN -> {
                return await(minecraft,
                        level -> level.getServer().tickRateManager().isFrozen(),
                        "server frozen", false);
            }
            case AWAIT_UNFROZEN -> {
                return await(minecraft,
                        level -> !level.getServer().tickRateManager().isFrozen(),
                        "server unfrozen", false);
            }
            case AWAIT_BROKEN -> {
                return await(minecraft,
                        level -> level.getBlockState(focus).getBlock()
                                != ModBlocks.CONTENT_DISPLAY.get(),
                        "break at " + focus, true);
            }
            case AWAIT_NEIGHBOUR_AIR -> {
                return await(minecraft, level -> !level.getBlockState(neighbour).is(Blocks.OAK_STAIRS),
                        "neighbour break at " + neighbour, true);
            }
            case AWAIT_STAIRS -> {
                return await(minecraft,
                        level -> level.getBlockState(stairs).getBlock() == Blocks.OAK_STAIRS,
                        "stairs at " + stairs, true);
            }
            case FILL_STAIRS -> {
                schedule(minecraft, LiquidVisualMatrixProbe::fillStairs);
                return 0;
            }
            case STEP -> {
                send(minecraft, stage.text());
                return stage.ticks();
            }
            case WAIT -> {
                return stage.ticks();
            }
            case SNAPSHOT -> {
                LiquidVisualMatrixPlan.Capture capture = stage.capture();
                schedule(minecraft, level -> snapshotCells(level, capture));
                return 0;
            }
            case CAPTURE -> {
                capture(minecraft, stage.capture());
                return stage.ticks();
            }
            case RESTORE_SERVER -> {
                schedule(minecraft, LiquidVisualMatrixProbe::restoreServer);
                return 0;
            }
            case RESTORE_CLIENT -> {
                restoreClient(minecraft);
                return 0;
            }
            case CLEANUP_LOG -> {
                logCleanup(minecraft);
                return 0;
            }
            case EXIT -> {
                if (pendingShots.get() > 0) {
                    return 1;
                }
                finished = true;
                if (System.getenv("ELESORA_SCENE_EXIT") != null) {
                    Elesora.LOGGER.info("liquid matrix: exit requested");
                    Thread exitThread = new Thread(() -> {
                try {
                    Thread.sleep(300);
                } catch (InterruptedException ignored) {
                }
                Runtime.getRuntime().halt(0);
            }, "elesora-probe-exit");
            exitThread.setDaemon(true);
            exitThread.start();
                } else {
                    Elesora.LOGGER.info("liquid matrix: complete, staying in world");
                }
                return 0;
            }
        }
        return 0;
    }

    private static void send(Minecraft minecraft, String command) {
        if (minecraft.player == null || minecraft.player.connection == null) {
            return;
        }
        minecraft.player.connection.sendCommand(command);
        Elesora.LOGGER.info("liquid matrix: command /{}", command);
    }

    private static void schedule(Minecraft minecraft, ServerTask task) {
        var server = minecraft.getSingleplayerServer();
        if (server == null) {
            return;
        }
        serverPending = true;
        server.execute(() -> {
            try {
                task.run(server.overworld());
            } catch (Throwable error) {
                Elesora.LOGGER.error("liquid matrix: server task failed", error);
            } finally {
                serverPending = false;
            }
        });
    }

    private interface ServerTask {
        void run(ServerLevel level);
    }

    private interface ServerCheck {
        boolean test(ServerLevel level);
    }

    private static int await(Minecraft minecraft, ServerCheck check, String label,
                             boolean driveTicks) {
        var server = minecraft.getSingleplayerServer();
        boolean satisfied = server != null && check.test(server.overworld());
        if (satisfied) {
            awaitAttempts = 0;
            ELog.info("liquid matrix: await ok {}", label);
            return 0;
        }
        if (awaitAttempts >= AWAIT_TIMEOUT) {
            awaitAttempts = 0;
            ELog.warn("liquid matrix: ABORT {} {} waited={} await={}",
                    current == null ? "precondition" : current.caseName().id(),
                    current == null ? "no-capture" : current.file(), AWAIT_TIMEOUT, label);
            return 0;
        }
        if (driveTicks && awaitAttempts > 0) {
            send(minecraft, "tick step 1");
        }
        awaitAttempts++;
        stageIndex--;
        return 1;
    }

    private static void applyCamera(Minecraft minecraft, LiquidVisualMatrixPlan.Angle angle) {
        Vec3 feet = cameraFeet(angle);
        minecraft.player.setPos(feet.x, feet.y, feet.z);
        minecraft.player.setDeltaMovement(Vec3.ZERO);
        minecraft.player.setXRot(angle.xRot());
        minecraft.player.setYRot(angle.yRot());
    }

    private static Vec3 cameraFeet(LiquidVisualMatrixPlan.Angle angle) {
        double x = focus.getX() + 0.5;
        double y = focus.getY();
        double z = focus.getZ() + 0.5;
        return switch (angle) {
            case TOP -> new Vec3(x, y + 2.2, z);
            case OBLIQUE -> new Vec3(x + 2.0, y + 1.5, z + 2.0);
            case INSIDE -> new Vec3(x + 1.0, y - 1.0, z);
            case SIDE -> new Vec3(x, y - 1.1, z - 3.0);
            case GRAZING -> new Vec3(x, y - 1.1, z + 3.0);
        };
    }

    private static void performBreak(Minecraft minecraft, BlockPos pos, String label) {
        MultiPlayerGameMode mode = minecraft.gameMode;
        BlockPos target = pos.immutable();
        boolean local = mode.destroyBlock(target);
        boolean sent = mode.startDestroyBlock(target, Direction.UP);
        Elesora.LOGGER.info("liquid matrix: action {} path=gameMode.destroyBlock({})={} "
                        + "then startDestroyBlock={} player={} rot={}/{}",
                label, target, local, sent, minecraft.player.blockPosition(),
                minecraft.player.getXRot(), minecraft.player.getYRot());
    }

    private static void performPlace(Minecraft minecraft, BlockPos target,
                                     LiquidVisualMatrixPlan.Sample sample) {
        schedule(minecraft, level -> {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(playerId);
            if (player == null) {
                return;
            }
            BlockPos floor = target.below();
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(floor).add(0.0, 0.5, 0.0),
                    Direction.UP, floor, false);
            ItemStack previous = player.getMainHandItem();
            ItemStack hand = new ItemStack(placeItem(sample));
            try {
                player.setItemInHand(InteractionHand.MAIN_HAND, hand);
                InteractionResult result = player.gameMode.useItemOn(player, level, hand,
                        InteractionHand.MAIN_HAND, hit);
                ELog.info("liquid matrix: server place sample={} at={} on={} result={} state={}",
                        sample.id(), target, floor, result, level.getBlockState(target));
            } finally {
                player.setItemInHand(InteractionHand.MAIN_HAND, previous);
            }
        });
    }

    private static Item placeItem(LiquidVisualMatrixPlan.Sample sample) {
        return switch (sample) {
            case SLAB -> Items.OAK_SLAB;
            case FENCE -> Items.OAK_FENCE;
            case WALL -> Items.COBBLESTONE_WALL;
            case PANE -> Items.GLASS_PANE;
            case TRAPDOOR_CLOSED, TRAPDOOR_OPEN -> Items.OAK_TRAPDOOR;
            case DOOR_OPEN -> Items.OAK_DOOR;
            default -> Items.OAK_STAIRS;
        };
    }

    private static void setupServer(MinecraftServer server) {
        ServerLevel level = server.overworld();
        worldSeed = level.getSeed();
        worldName = server.getWorldData().getLevelName();
        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
        if (level.getLevelData() instanceof ServerLevelData data) {
            savedDayTime = level.getDayTime();
            savedRainTime = data.getRainTime();
            savedThunderTime = data.getThunderTime();
            savedClearTime = data.getClearWeatherTime();
            savedRaining = data.isRaining();
            savedThundering = data.isThundering();
        }
        GameRules rules = level.getGameRules();
        savedDaylight = rules.getBoolean(GameRules.RULE_DAYLIGHT);
        savedWeatherCycle = rules.getBoolean(GameRules.RULE_WEATHER_CYCLE);
        savedMobSpawning = rules.getBoolean(GameRules.RULE_DOMOBSPAWNING);
        savedFireTick = rules.getBoolean(GameRules.RULE_DOFIRETICK);
        savedRandomTick = rules.getInt(GameRules.RULE_RANDOMTICKING);
        if (player != null) {
            savedGameType = player.gameMode.getGameModeForPlayer();
            savedFlying = player.getAbilities().flying;
            player.setGameMode(GameType.CREATIVE);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        }
        snapshotRegion(level);
        serverSaved = true;
        level.setDayTime(6000L);
        level.setWeatherParameters(6000, 0, false, false);
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
        rules.getRule(GameRules.RULE_DOFIRETICK).set(false, server);
        rules.getRule(GameRules.RULE_RANDOMTICKING).set(0, server);
        buildPlatform(level);
        ELog.info("liquid matrix: server setup origin={} region={}..{} time={} "
                        + "weather=clear gamerules=daylight:false,weatherCycle:false,"
                        + "mobSpawning:false,fireTick:false,randomTick:0",
                origin, origin.offset(-REGION_RADIUS, -REGION_DOWN, -REGION_RADIUS),
                origin.offset(REGION_RADIUS, REGION_UP, REGION_RADIUS), level.getDayTime());
    }

    private static void snapshotRegion(ServerLevel level) {
        regionStates.clear();
        regionBlockEntities.clear();
        regionCells.clear();
        for (int x = -REGION_RADIUS; x <= REGION_RADIUS; x++) {
            for (int y = -REGION_DOWN; y <= REGION_UP; y++) {
                for (int z = -REGION_RADIUS; z <= REGION_RADIUS; z++) {
                    BlockPos pos = origin.offset(x, y, z);
                    regionStates.put(pos, level.getBlockState(pos));
                    BlockEntity blockEntity = level.getBlockEntity(pos);
                    if (blockEntity != null) {
                        regionBlockEntities.put(pos,
                                blockEntity.saveWithFullMetadata(level.registryAccess()));
                    }
                }
            }
        }
        ContentField field = ContentField.get(level);
        for (Map.Entry<BlockPos, ContentCell> entry : field.snapshot().entrySet()) {
            if (inRegion(entry.getKey())) {
                regionCells.put(entry.getKey(), entry.getValue());
            }
        }
        ELog.info("liquid matrix: region snapshot blocks={} blockEntities={} cells={}",
                regionStates.size(), regionBlockEntities.size(), regionCells.size());
    }

    private static boolean inRegion(BlockPos pos) {
        return Math.abs(pos.getX() - origin.getX()) <= REGION_RADIUS
                && pos.getY() - origin.getY() >= -REGION_DOWN
                && pos.getY() - origin.getY() <= REGION_UP
                && Math.abs(pos.getZ() - origin.getZ()) <= REGION_RADIUS;
    }

    private static void buildPlatform(ServerLevel level) {
        for (int x = -PLATFORM_RADIUS; x <= PLATFORM_RADIUS; x++) {
            for (int z = -PLATFORM_RADIUS; z <= PLATFORM_RADIUS; z++) {
                set(level, origin.offset(x, -1, z), Blocks.STONE.defaultBlockState());
                for (int y = 0; y <= PLATFORM_HEIGHT; y++) {
                    set(level, origin.offset(x, y, z), Blocks.AIR.defaultBlockState());
                }
            }
        }
    }

    private static void set(ServerLevel level, BlockPos pos, BlockState state) {
        if (!level.getBlockState(pos).equals(state)) {
            level.setBlock(pos, state, 3);
        }
    }

    private static void buildScene(ServerLevel level, LiquidVisualMatrixPlan.Capture capture) {
        ElementTable serverTable = ElementTableHolder.get();
        if (serverTable == null) {
            ELog.warn("liquid matrix: no element table on server for {}", capture.file());
            return;
        }
        clearRegionCells(level);
        buildPlatform(level);
        if (capture.caseName() == LiquidVisualMatrixPlan.Case.PLACE) {
            set(level, focus.below(), Blocks.STONE.defaultBlockState());
        }
        if (capture.sample() == LiquidVisualMatrixPlan.Sample.D_STAIRS) {
            set(level, stairs.below(), Blocks.STONE.defaultBlockState());
        }
        if (capture.variant().control()) {
            putVanillaScene(level, capture);
        } else if (capture.caseName() == LiquidVisualMatrixPlan.Case.PLACE) {
            putPlaceCell(level);
        } else {
            switch (capture.sample()) {
                case A_IMMISCIBLE, B_CHAIN, C_LOW_VOLUME, E_MIXED -> {
                    putDisplay(level, focus, sampleCell(serverTable, capture.sample()));
                    if (capture.caseName() == LiquidVisualMatrixPlan.Case.NATURAL) {
                        setNaturalWaterlogged(level, neighbour);
                    }
                }
                case D_STAIRS -> putDisplay(level, focus, sampleCell(serverTable,
                        LiquidVisualMatrixPlan.Sample.D_STAIRS));
                case STAIRS, SLAB, FENCE, WALL, PANE, TRAPDOOR_CLOSED, TRAPDOOR_OPEN,
                     DOOR_OPEN, CARPET, AIR, SOLID -> putExtremeCell(level, capture.sample());
            }
        }
        sceneBlockBefore = level.getBlockState(focus).toString();
        ContentCell cell = ContentField.get(level).cell(focus);
        ELog.info("liquid matrix: scene {} setup=server-direct variant={} sample={} case={} "
                        + "angle={} focus={} cell={} block={} stairsBlock={} neighbourBlock={}",
                capture.file(), capture.variant().id(), capture.sample().id(),
                capture.caseName().id(), capture.angle().id(), focus,
                describeCell(serverTable, cell), level.getBlockState(focus),
                level.getBlockState(stairs), level.getBlockState(neighbour));
    }

    private static void clearRegionCells(ServerLevel level) {
        ContentField field = ContentField.get(level);
        List<BlockPos> cleared = new ArrayList<>();
        for (Map.Entry<BlockPos, ContentCell> entry : field.snapshot().entrySet()) {
            if (inRegion(entry.getKey())) {
                cleared.add(entry.getKey());
                field.put(entry.getKey(), ContentCell.EMPTY);
            }
        }
        for (BlockPos pos : cleared) {
            LiquidFieldManager.sync(level, pos);
        }
    }

    private static void putDisplay(ServerLevel level, BlockPos pos, ContentCell cell) {
        set(level, pos, ModBlocks.CONTENT_DISPLAY.get().defaultBlockState());
        ContentField field = ContentField.get(level);
        field.put(pos, cell);
        LiquidFieldManager.sync(level, pos);
    }

    private static void setNaturalWaterlogged(ServerLevel level, BlockPos pos) {
        BlockState state = Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true);
        set(level, pos, state);
        ELog.info("liquid matrix: natural waterlogged oak_stairs at {} (vanilla water, "
                + "no content cell)", pos);
    }

    private static void putPlaceCell(ServerLevel level) {
        ContentCell cell = new ContentCell(1.0, Map.of(mix.immiscibleA(), 1.0));
        set(level, focus, ModFluids.SUBSTANCE.get().defaultFluidState().createLegacyBlock());
        if (!(level.getBlockEntity(focus) instanceof SubstanceLiquidBlockEntity holder)) {
            throw new IllegalStateException("missing liquid holder at " + focus);
        }
        holder.setCell(cell);
        ELog.info("liquid matrix: place target setup=server-direct at {} cell={}", focus,
                describeCell(ElementTableHolder.get(), cell));
    }

    private static void putVanillaScene(ServerLevel level,
                                        LiquidVisualMatrixPlan.Capture capture) {
        if (capture.caseName() == LiquidVisualMatrixPlan.Case.PLACE
                || capture.sample() == LiquidVisualMatrixPlan.Sample.AIR) {
            set(level, focus, Blocks.WATER.defaultBlockState());
            return;
        }
        switch (capture.sample()) {
            case A_IMMISCIBLE, B_CHAIN, C_LOW_VOLUME, D_STAIRS, E_MIXED ->
                    set(level, focus, Blocks.WATER.defaultBlockState());
            case STAIRS, SLAB, FENCE, WALL, PANE, TRAPDOOR_CLOSED, TRAPDOOR_OPEN, DOOR_OPEN -> {
                BlockState state = extremeState(capture.sample());
                if (capture.sample() == LiquidVisualMatrixPlan.Sample.DOOR_OPEN) {
                    set(level, focus.below(), Blocks.STONE.defaultBlockState());
                    set(level, focus.above(), state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,
                            DoubleBlockHalf.UPPER));
                }
                set(level, focus, state);
            }
            case CARPET -> {
                set(level, focus, Blocks.WHITE_CARPET.defaultBlockState());
                set(level, focus.above(), Blocks.WATER.defaultBlockState());
            }
            case SOLID -> {
                set(level, focus, Blocks.STONE.defaultBlockState());
                set(level, focus.above(), Blocks.WATER.defaultBlockState());
            }
        }
        ELog.info("liquid matrix: vanilla control at {} block={} above={}", focus,
                level.getBlockState(focus), level.getBlockState(focus.above()));
    }

    private static void putExtremeCell(ServerLevel level, LiquidVisualMatrixPlan.Sample sample) {
        BlockState state = extremeState(sample);
        if (sample == LiquidVisualMatrixPlan.Sample.DOOR_OPEN) {
            set(level, focus.below(), Blocks.STONE.defaultBlockState());
            set(level, focus.above(), state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,
                    DoubleBlockHalf.UPPER));
        }
        set(level, focus, state);
        double capacity = ContentCapacity.of(level, focus);
        double volume = capacity > 1.0e-6 ? Math.min(capacity * 0.8, 0.5) : 0.5;
        ContentCell cell = new ContentCell(volume, Map.of(mix.immiscibleA(), volume));
        ContentField field = ContentField.get(level);
        field.put(focus, cell);
        LiquidFieldManager.sync(level, focus);
        ELog.info("liquid matrix: extreme {} setup=server-direct block={} capacity={} "
                        + "volume={} forced={}", sample.id(), level.getBlockState(focus),
                capacity, volume, capacity < volume);
    }

    private static BlockState extremeState(LiquidVisualMatrixPlan.Sample sample) {
        return switch (sample) {
            case STAIRS -> Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, true);
            case SLAB -> Blocks.OAK_SLAB.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, true);
            case FENCE -> Blocks.OAK_FENCE.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, true);
            case WALL -> Blocks.COBBLESTONE_WALL.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, true);
            case PANE -> Blocks.GLASS_PANE.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, true);
            case TRAPDOOR_CLOSED -> Blocks.OAK_TRAPDOOR.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED, true);
            case TRAPDOOR_OPEN -> Blocks.OAK_TRAPDOOR.defaultBlockState()
                    .setValue(BlockStateProperties.OPEN, true)
                    .setValue(BlockStateProperties.WATERLOGGED, true);
            case DOOR_OPEN -> Blocks.OAK_DOOR.defaultBlockState()
                    .setValue(BlockStateProperties.OPEN, true);
            case CARPET -> Blocks.WHITE_CARPET.defaultBlockState();
            case AIR -> Blocks.AIR.defaultBlockState();
            case SOLID -> Blocks.STONE.defaultBlockState();
            default -> throw new IllegalStateException("not an extreme sample " + sample);
        };
    }

    private static ContentCell sampleCell(ElementTable table, LiquidVisualMatrixPlan.Sample sample) {
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        double volume;
        switch (sample) {
            case A_IMMISCIBLE -> {
                volume = 1.0;
                moles.put(mix.immiscibleA(), 1.0);
                moles.put(mix.immiscibleB(), 1.0);
            }
            case B_CHAIN -> {
                volume = 1.0;
                moles.put(mix.chainA(), 1.0);
                moles.put(mix.chainB(), 1.0);
                moles.put(mix.chainC(), 1.0);
            }
            case C_LOW_VOLUME -> {
                volume = 0.25;
                moles.put(mix.immiscibleA(), 0.25);
                moles.put(mix.immiscibleB(), 0.25);
            }
            case D_STAIRS -> {
                volume = 1.0;
                moles.put(mix.immiscibleA(), 1.0);
            }
            case E_MIXED -> {
                volume = 1.0;
                moles.put(mix.miscibleA(), 1.0);
                moles.put(mix.miscibleB(), 1.0);
                moles.put(mix.outsider(), 1.0);
            }
            default -> throw new IllegalStateException("unknown sample " + sample);
        }
        return new ContentCell(volume, moles);
    }

    private static void fillStairs(ServerLevel level) {
        ElementTable serverTable = ElementTableHolder.get();
        if (serverTable == null) {
            return;
        }
        BlockState state = level.getBlockState(stairs);
        if (state.getBlock() != Blocks.OAK_STAIRS) {
            ELog.warn("liquid matrix: stairs missing at {} state={}", stairs, state);
            return;
        }
        if (state.hasProperty(BlockStateProperties.WATERLOGGED)
                && !state.getValue(BlockStateProperties.WATERLOGGED)) {
            level.setBlock(stairs, state.setValue(BlockStateProperties.WATERLOGGED, true), 3);
        }
        double volume = Math.min(ContentCapacity.of(level, stairs) * 0.8, 0.2);
        ContentCell cell = new ContentCell(volume, Map.of(mix.immiscibleA(), volume));
        ContentField field = ContentField.get(level);
        field.put(stairs, cell);
        LiquidFieldManager.sync(level, stairs);
        ELog.info("liquid matrix: stairs filled at {} volume={} block={}", stairs,
                volume, level.getBlockState(stairs));
    }

    private static void snapshotCells(ServerLevel level, LiquidVisualMatrixPlan.Capture capture) {
        ElementTable serverTable = ElementTableHolder.get();
        ContentField field = ContentField.get(level);
        List<LiquidVisualMatrixPlan.CellView> views = new ArrayList<>();
        for (int dx = -SNAPSHOT_RADIUS; dx <= SNAPSHOT_RADIUS; dx++) {
            for (int dy = -SNAPSHOT_RADIUS; dy <= SNAPSHOT_RADIUS; dy++) {
                for (int dz = -SNAPSHOT_RADIUS; dz <= SNAPSHOT_RADIUS; dz++) {
                    BlockPos pos = focus.offset(dx, dy, dz);
                    ContentCell cell = field.cell(pos);
                    if (cell.empty() && level.getBlockEntity(pos)
                            instanceof SubstanceLiquidBlockEntity holder) {
                        cell = holder.cell();
                    }
                    if (cell.empty()) {
                        continue;
                    }
                    views.add(view(level, serverTable, pos, cell));
                }
            }
        }
        snapshot = List.copyOf(views);
        snapshotTick = level.getGameTime();
        ContentCell focusCell = field.cell(focus);
        String holder = focusCell.empty() ? "none" : "content_field";
        if (focusCell.empty() && level.getBlockEntity(focus)
                instanceof SubstanceLiquidBlockEntity blockEntity
                && !blockEntity.cell().empty()) {
            focusCell = blockEntity.cell();
            holder = "block_entity";
        }
        snapshotCell = cellState(focusCell);
        snapshotHolder = holder;
        BlockState focusState = level.getBlockState(focus);
        FluidState focusFluid = focusState.getFluidState();
        snapshotBlock = focusState.toString();
        snapshotFluid = focusFluid.isEmpty() ? "empty"
                : BuiltInRegistries.FLUID.getKey(
                focusFluid.getType()) + "[amount=" + focusFluid.getAmount() + "]";
        snapshotFluidAmount = focusFluid.isEmpty() ? 0 : focusFluid.getAmount();
        if (checksSequence == null || !capture.sequence() || capture.tickOffset() == 0) {
            checksSequence = new LiquidVisualMatrixChecks.Sequence(ElementTableHolder.get(),
                    capture.sample(), capture.caseName(), mix.chainA(), mix.chainC());
        }
        pendingCheck = checksSequence.next(new LiquidVisualMatrixChecks.Snapshot(
                capture.tickOffset(), focusCell, List.copyOf(views)));
        ELog.info("liquid matrix: snapshot {} tick={} cells={} focus={} holder={} "
                        + "block={} fluid={}",
                capture.file(), snapshotTick, views.size(), describeState(snapshotCell), holder,
                snapshotBlock, snapshotFluid);
    }

    private static LiquidVisualMatrixPlan.CellState cellState(ContentCell cell) {
        if (cell == null || cell.empty()) {
            return LiquidVisualMatrixPlan.CellState.EMPTY;
        }
        StringBuilder formula = new StringBuilder();
        for (CompositionData species : cell.moles().keySet()) {
            if (formula.length() > 0) {
                formula.append('+');
            }
            formula.append(species.formula());
        }
        return new LiquidVisualMatrixPlan.CellState(formula.toString(), cell.volume(),
                cell.temperature());
    }

    private static String describeState(LiquidVisualMatrixPlan.CellState state) {
        return state.formula() + ":v" + LiquidVisualMatrixPlan.number(state.volume())
                + ":T" + LiquidVisualMatrixPlan.number(state.temperature());
    }

    private static LiquidVisualMatrixPlan.CellView view(ServerLevel level, ElementTable table,
                                                       BlockPos pos, ContentCell cell) {
        List<LiquidVisualMatrixPlan.Species> species = new ArrayList<>();
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            species.add(new LiquidVisualMatrixPlan.Species(entry.getKey().formula(),
                    entry.getValue()));
        }
        List<LiquidVisualMatrixPlan.Layer> layers = new ArrayList<>();
        if (table != null) {
            for (LiquidLayers.Layer layer : LiquidLayers.of(table, cell)) {
                ContentCell layerCell = new ContentCell(layer.volume(), layer.amounts(),
                        cell.temperature());
                int tint = LiquidProperties.of(table, layerCell.mixture(),
                        cell.temperature()).tint();
                layers.add(new LiquidVisualMatrixPlan.Layer(
                        String.format(Locale.ROOT, "%06x", tint & 0xFFFFFF), layer.volume(),
                        layer.moles()));
            }
        }
        return new LiquidVisualMatrixPlan.CellView(pos.getX(), pos.getY(), pos.getZ(),
                level.getBlockState(pos).toString(), cell.volume(), cell.temperature(),
                List.copyOf(species), List.copyOf(layers));
    }

    private static String describeCell(ElementTable table, ContentCell cell) {
        if (cell.empty()) {
            return "empty";
        }
        StringBuilder text = new StringBuilder("v").append(
                LiquidVisualMatrixPlan.number(cell.volume()));
        text.append("m").append(LiquidVisualMatrixPlan.number(cell.totalMoles()));
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            text.append(' ').append(entry.getKey().formula()).append(':')
                    .append(LiquidVisualMatrixPlan.number(entry.getValue()));
        }
        if (table != null) {
            text.append(" layers=").append(LiquidLayers.of(table, cell).size());
        }
        return text.toString();
    }

    private static void capture(Minecraft minecraft, LiquidVisualMatrixPlan.Capture capture) {
        if (minecraft.getMainRenderTarget().width <= 0
                || minecraft.getMainRenderTarget().height <= 0
                || minecraft.getWindow().getScreenWidth() <= 0
                || minecraft.getWindow().getScreenHeight() <= 0) {
            ELog.warn("liquid matrix: framebuffer not ready for {}", capture.file());
            return;
        }
        LiquidVisualMatrixChecks.Result result = pendingCheck;
        if (result == null) {
            ELog.warn("liquid matrix: no server check for {}", capture.file());
            result = new LiquidVisualMatrixChecks.Result(List.of(),
                    LiquidVisualMatrixPlan.Delta.ZERO, "",
                    new LiquidVisualMatrixPlan.SeriesPoint(capture.tickOffset(), 0.0, 0.0, 0));
        }
        LiquidVisualMatrixPlan.CellState before;
        String holderBefore;
        String blockBefore;
        if (capture.sequence()) {
            if (capture.tickOffset() == 0) {
                sequenceCellBefore = snapshotCell;
                sequenceHolderBefore = snapshotHolder;
                sequenceBlockBefore = sceneBlockBefore;
            }
            before = sequenceCellBefore;
            holderBefore = sequenceHolderBefore;
            blockBefore = sequenceBlockBefore;
        } else {
            before = snapshotCell;
            holderBefore = snapshotHolder;
            blockBefore = sceneBlockBefore;
        }
        LiquidVisualMatrixPlan.Entry entry = new LiquidVisualMatrixPlan.Entry(
                capture.file(), capture.sample().id(), capture.caseName().id(),
                capture.angle().id(), capture.variant().id(), capture.tickOffset(),
                minecraft.player.getX(), minecraft.player.getY(),
                minecraft.player.getZ(), minecraft.player.getXRot(),
                minecraft.player.getYRot(), snapshotTick, clientTicks,
                blockBefore, snapshotBlock, holderBefore, snapshotHolder, snapshotFluid,
                snapshotFluidAmount, before, snapshotCell,
                result.delta(), result.assertions(), result.anomaly(), snapshot);
        entries.add(entry);
        recordSummary(capture, result);
        writeManifest(minecraft);
        String file = capture.file();
        long shotTick = snapshotTick;
        int shotClientTick = clientTicks;
        pendingShots.incrementAndGet();
        Screenshot.grab(minecraft.gameDirectory, file, minecraft.getMainRenderTarget(),
                message -> {
                    int pending = pendingShots.decrementAndGet();
                    long bytes = -1L;
                    try {
                        bytes = Files.size(minecraft.gameDirectory.toPath()
                                .resolve(Screenshot.SCREENSHOT_DIR).resolve(file));
                    } catch (IOException error) {
                        ELog.warn("liquid matrix: size unavailable for {}", file, error);
                    }
                    ELog.info("liquid matrix: capture {} bytes={} tick={} clientTick={} "
                                    + "pending={} message={}", file, bytes, shotTick,
                            shotClientTick, pending, message.getString());
                });
        ELog.info("liquid matrix: shot {} requested tick={} clientTick={} pos={} rot={}/{} "
                        + "cells={}", file, shotTick, shotClientTick,
                minecraft.player.blockPosition(), minecraft.player.getXRot(),
                minecraft.player.getYRot(), snapshot.size());
    }

    private static void writeManifest(Minecraft minecraft) {
        try {
            Path path = minecraft.gameDirectory.toPath().resolve("elesora/visual-matrix")
                    .resolve("manifest.json");
            Files.createDirectories(path.getParent());
            Files.writeString(path, LiquidVisualMatrixPlan.manifest(worldName, worldSeed,
                    elementSeed, plannedCaptures, bounded, caseSummaries(), entries),
                    StandardCharsets.UTF_8);
            if (entries.size() == 1) {
                ELog.info("liquid matrix: manifest {}", path.toAbsolutePath());
            }
        } catch (IOException error) {
            ELog.warn("liquid matrix: manifest write failed", error);
        }
    }

    private static void recordSummary(LiquidVisualMatrixPlan.Capture capture,
                                      LiquidVisualMatrixChecks.Result result) {
        String key = capture.sample().id() + "/" + capture.caseName().id()
                + (capture.variant().control() ? "/water" : "");
        Summary summary = summaries.computeIfAbsent(key, ignored -> new Summary());
        summary.ticks++;
        for (LiquidVisualMatrixPlan.Assertion assertion : result.assertions()) {
            if (assertion.skipped()) {
                summary.skipped++;
            } else if (assertion.pass()) {
                summary.passed++;
            } else {
                summary.failed++;
            }
        }
        summary.maxDeltaVolume = Math.max(summary.maxDeltaVolume,
                Math.abs(result.delta().volume()));
        summary.maxDeltaMoles = Math.max(summary.maxDeltaMoles,
                Math.abs(result.delta().moles()));
        if (!result.anomaly().isEmpty()) {
            summary.anomalies++;
        }
        summary.series.add(result.point());
    }

    private static List<LiquidVisualMatrixPlan.CaseSummary> caseSummaries() {
        List<LiquidVisualMatrixPlan.CaseSummary> result = new ArrayList<>();
        for (Map.Entry<String, Summary> entry : summaries.entrySet()) {
            Summary summary = entry.getValue();
            result.add(new LiquidVisualMatrixPlan.CaseSummary(entry.getKey(), summary.ticks,
                    summary.passed, summary.failed, summary.skipped, summary.maxDeltaVolume,
                    summary.maxDeltaMoles, summary.anomalies, List.copyOf(summary.series)));
        }
        return List.copyOf(result);
    }

    private static final class Summary {
        private int ticks;
        private int passed;
        private int failed;
        private int skipped;
        private int anomalies;
        private double maxDeltaVolume;
        private double maxDeltaMoles;
        private final List<LiquidVisualMatrixPlan.SeriesPoint> series = new ArrayList<>();
    }

    private static void saveClient(Minecraft minecraft) {
        previousHideGui = minecraft.options.hideGui;
        previousNoPhysics = minecraft.player.noPhysics;
        previousSlot = minecraft.player.getInventory().selected;
        previousItem = minecraft.player.getInventory().getItem(previousSlot).copy();
        previousXRot = minecraft.player.getXRot();
        previousYRot = minecraft.player.getYRot();
        previousX = minecraft.player.getX();
        previousY = minecraft.player.getY();
        previousZ = minecraft.player.getZ();
        MobEffectInstance nightVision = minecraft.player.getEffect(MobEffects.NIGHT_VISION);
        hadNightVision = nightVision != null;
        previousNightVisionDuration = nightVision == null ? 0 : nightVision.getDuration();
        previousNightVisionAmplifier = nightVision == null ? 0 : nightVision.getAmplifier();
        clientSaved = true;
    }

    private static void restoreClient(Minecraft minecraft) {
        cameraActive = false;
        current = null;
        if (!clientSaved) {
            return;
        }
        minecraft.options.hideGui = previousHideGui;
        minecraft.player.noPhysics = previousNoPhysics;
        minecraft.player.getInventory().selected = previousSlot;
        minecraft.player.getInventory().setItem(previousSlot, previousItem);
        minecraft.player.setPos(previousX, previousY, previousZ);
        minecraft.player.setDeltaMovement(Vec3.ZERO);
        minecraft.player.setXRot(previousXRot);
        minecraft.player.setYRot(previousYRot);
        clientSaved = false;
        ELog.info("liquid matrix: client restored hideGui={} noPhysics={} slot={} "
                        + "pos={}/{}/{} rot={}/{}", previousHideGui, previousNoPhysics,
                previousSlot, previousX, previousY, previousZ, previousXRot, previousYRot);
    }

    private static void restoreServer(ServerLevel level) {
        if (!serverSaved) {
            return;
        }
        ContentField field = ContentField.get(level);
        List<BlockPos> touched = new ArrayList<>();
        for (Map.Entry<BlockPos, ContentCell> entry : field.snapshot().entrySet()) {
            if (inRegion(entry.getKey())) {
                touched.add(entry.getKey());
                field.put(entry.getKey(), ContentCell.EMPTY);
            }
        }
        for (BlockPos pos : regionStates.keySet()) {
            BlockState original = regionStates.get(pos);
            if (!level.getBlockState(pos).equals(original)) {
                level.setBlock(pos, original, 3);
                restoredBlocks++;
            }
        }
        for (Map.Entry<BlockPos, CompoundTag> entry : regionBlockEntities.entrySet()) {
            BlockEntity blockEntity = level.getBlockEntity(entry.getKey());
            if (blockEntity != null) {
                blockEntity.loadWithComponents(entry.getValue(), level.registryAccess());
            }
        }
        for (Map.Entry<BlockPos, ContentCell> entry : regionCells.entrySet()) {
            field.put(entry.getKey(), entry.getValue());
            touched.add(entry.getKey());
        }
        for (BlockPos pos : touched) {
            LiquidFieldManager.sync(level, pos);
        }
        restoredCells = regionCells.size();
        if (level.getLevelData() instanceof ServerLevelData data) {
            level.setDayTime(savedDayTime);
            level.setWeatherParameters(savedClearTime, savedRainTime, savedRaining,
                    savedThundering);
            data.setThunderTime(savedThunderTime);
        }
        GameRules rules = level.getGameRules();
        MinecraftServer server = level.getServer();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(savedDaylight, server);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(savedWeatherCycle, server);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(savedMobSpawning, server);
        rules.getRule(GameRules.RULE_DOFIRETICK).set(savedFireTick, server);
        rules.getRule(GameRules.RULE_RANDOMTICKING).set(savedRandomTick, server);
        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
        if (player != null) {
            player.setGameMode(savedGameType);
            player.getAbilities().flying = savedFlying;
            player.onUpdateAbilities();
        }
        serverSaved = false;
        ELog.info("liquid matrix: server restored blocks={} cells={} time={} weather={} "
                        + "gamerules=daylight:{},weatherCycle:{},mobSpawning:{},fireTick:{},"
                        + "randomTick:{} gameType={}", restoredBlocks, restoredCells,
                savedDayTime, savedRaining, savedDaylight, savedWeatherCycle,
                savedMobSpawning, savedFireTick, savedRandomTick, savedGameType);
    }

    private static void logCleanup(Minecraft minecraft) {
        for (LiquidVisualMatrixPlan.CaseSummary summary : caseSummaries()) {
            ELog.info("liquid matrix: SUMMARY {} ticks={} pass={} fail={} skip={} "
                            + "maxDVolume={} maxDMoles={} anomalies={}", summary.caseKey(),
                    summary.ticks(), summary.passed(), summary.failed(), summary.skipped(),
                    LiquidVisualMatrixPlan.number(summary.maxDeltaVolume()),
                    LiquidVisualMatrixPlan.number(summary.maxDeltaMoles()),
                    summary.anomalies());
        }
        ELog.info("liquid matrix: CLEANUP restored time={} weather=raining:{} rainTime:{} "
                        + "thunderTime:{} clearTime:{} gamerules=doDaylightCycle:{},"
                        + "doWeatherCycle:{},doMobSpawning:{},doFireTick:{},randomTickSpeed:{} "
                        + "nightVision={} hideGui={} noPhysics={} gameType={} blocks={} cells={} "
                        + "captures={} pendingShots={} manifest={}",
                savedDayTime, savedRaining, savedRainTime, savedThunderTime, savedClearTime,
                savedDaylight, savedWeatherCycle, savedMobSpawning, savedFireTick,
                savedRandomTick, hadNightVision ? "restored(" + previousNightVisionDuration
                        + "tick/" + previousNightVisionAmplifier + ")" : "cleared",
                minecraft.options.hideGui, minecraft.player.noPhysics, savedGameType,
                restoredBlocks, restoredCells, entries.size(), pendingShots.get(),
                minecraft.gameDirectory.toPath().resolve("elesora/visual-matrix/manifest.json"));
    }

    private static void fail(Minecraft minecraft, Throwable error) {
        ELog.error("liquid matrix: failure at stage {} capture {}", stageIndex,
                current == null ? "none" : current.file(), error);
        restoreClient(minecraft);
        send(minecraft, nightVisionRestore());
        send(minecraft, "tick unfreeze");
        var server = minecraft.getSingleplayerServer();
        if (server != null && serverSaved) {
            server.execute(() -> {
                try {
                    restoreServer(server.overworld());
                } catch (Throwable restoreError) {
                    ELog.error("liquid matrix: emergency restore failed", restoreError);
                }
            });
        }
        finished = true;
    }

    private static final org.slf4j.Logger ELog = Elesora.LOGGER;
}
