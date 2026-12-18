package com.agsl.elesora.container;

import com.agsl.elesora.Elesora;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.function.Predicate;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class H1WbEnvironmentEnclosureGameTests {
    private static final String TAG = "H1WB_E02";
    private static final BlockPos INTERIOR_MIN = new BlockPos(40004, 10, 40004);
    private static final BlockPos INTERIOR_MAX = new BlockPos(40006, 12, 40006);
    private static final BlockPos START = new BlockPos(40005, 11, 40005);
    private static final BlockPos HOLE = new BlockPos(40007, 11, 40005);
    private static final BlockPos CLEAR_MIN = START.offset(-4, -4, -4);
    private static final BlockPos CLEAR_MAX = START.offset(4, 4, 4);

    private H1WbEnvironmentEnclosureGameTests() {
    }

    private static synchronized void record(String stage, String line) {
        String text = TAG + " | " + stage + " | " + line;
        Elesora.LOGGER.info("{} {}", TAG, text);
        try {
            Path root = Path.of(System.getProperty("user.dir", "."));
            Path file = root.resolve("build").resolve("h1-wb-e02-environment-gametest.txt");
            Files.createDirectories(file.getParent());
            Files.writeString(file, text + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException error) {
            Elesora.LOGGER.error("{} record failed {}", TAG, error.toString());
        }
    }

    private static boolean check(GameTestHelper helper, boolean condition, String message) {
        if (!condition) {
            helper.fail(message);
        }
        return condition;
    }

    private static String fmt(double value) {
        return String.format(Locale.ROOT, "%.9f", value);
    }

    private static Predicate<BlockPos> solid(ServerLevel level) {
        return pos -> {
            var state = level.getBlockState(pos);
            return !state.isAir() && state.isSolidRender(level, pos);
        };
    }

    private static EnclosureScanner.Probe probe(ServerLevel level) {
        return EnclosureScanner.probe(solid(level), START, 512, 4);
    }

    private static void clearArea(ServerLevel level) {
        for (BlockPos pos : BlockPos.betweenClosed(CLEAR_MIN, CLEAR_MAX)) {
            level.setBlockAndUpdate(pos.immutable(), Blocks.AIR.defaultBlockState());
        }
    }

    private static void buildRoom(ServerLevel level) {
        BlockPos wallMin = INTERIOR_MIN.offset(-1, -1, -1);
        BlockPos wallMax = INTERIOR_MAX.offset(1, 1, 1);
        for (BlockPos pos : BlockPos.betweenClosed(wallMin, wallMax)) {
            boolean shell = pos.getX() == wallMin.getX() || pos.getX() == wallMax.getX()
                    || pos.getY() == wallMin.getY() || pos.getY() == wallMax.getY()
                    || pos.getZ() == wallMin.getZ() || pos.getZ() == wallMax.getZ();
            level.setBlockAndUpdate(pos.immutable(),
                    shell ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
        }
    }

    private static String describe(ServerLevel level, ChunkPos chunk, EnclosureScanner.Probe probe) {
        Enclosure enclosure = probe.enclosure();
        return "chunk=" + chunk.x + "," + chunk.z
                + "|chunkNow=" + (level.getChunkSource().getChunkNow(chunk.x, chunk.z) != null)
                + "|sealed=" + enclosure.sealed()
                + "|volume=" + enclosure.volume()
                + "|min=" + enclosure.min().toShortString()
                + "|max=" + enclosure.max().toShortString()
                + "|escapes=" + enclosure.escapePoints().size()
                + "|leak=" + probe.leak()
                + "|truncated=" + probe.truncated()
                + "|sawSolid=" + probe.sawSolid();
    }

    @GameTest(template = "empty", timeoutTicks = 400,
            batch = "serial_h1_wb_enclosure_wall_change_and_chunk_reload")
    public static void enclosureQueriesFollowWallBlocksAndChunkReload(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkPos chunk = new ChunkPos(START);
        clearArea(level);
        buildRoom(level);
        EnclosureWallSavedData.clear(level);
        record("setup", "start=" + START.toShortString()
                + "|interiorMin=" + INTERIOR_MIN.toShortString()
                + "|interiorMax=" + INTERIOR_MAX.toShortString()
                + "|hole=" + HOLE.toShortString());

        EnclosureScanner.Probe sealed = probe(level);
        if (!check(helper, sealed.enclosure().sealed() && sealed.enclosure().volume() == 27
                        && sealed.enclosure().min().equals(INTERIOR_MIN)
                        && sealed.enclosure().max().equals(INTERIOR_MAX)
                        && sealed.enclosure().suitableAsReactor(),
                "sealed fixture was not recognized: " + describe(level, chunk, sealed))) {
            return;
        }
        double capacityBefore = EnclosureThermal.wallHeatCapacity(level, sealed.enclosure());
        if (!check(helper, capacityBefore > 0.0,
                "wall heat capacity was not derived from room walls: " + capacityBefore)) {
            return;
        }
        ThermoSystem wallSystem = new ThermoSystem(Boundary.SEALED, ThermalBoundary.CONDUCTIVE,
                350.0, 1.0, sealed.enclosure().volume());
        EnclosureThermal.loadWall(level, sealed.enclosure(), wallSystem);
        wallSystem.setWallState(capacityBefore, 401.0);
        EnclosureThermal.saveWall(level, sealed.enclosure(), wallSystem);
        record("sealed", describe(level, chunk, sealed)
                + "|capacity=" + fmt(capacityBefore) + "|savedWallT=401.0");

        level.setBlockAndUpdate(HOLE, Blocks.AIR.defaultBlockState());
        EnclosureScanner.Probe opened = probe(level);
        if (!check(helper, !opened.enclosure().sealed() && opened.leak()
                        && !opened.enclosure().escapePoints().isEmpty()
                        && !opened.enclosure().suitableAsReactor(),
                "wall break did not open enclosure: " + describe(level, chunk, opened))) {
            return;
        }
        record("wallBroken", describe(level, chunk, opened));

        level.setBlockAndUpdate(HOLE, Blocks.STONE.defaultBlockState());
        EnclosureScanner.Probe restored = probe(level);
        if (!check(helper, restored.enclosure().sealed() && restored.enclosure().volume() == 27
                        && restored.enclosure().min().equals(INTERIOR_MIN)
                        && restored.enclosure().max().equals(INTERIOR_MAX),
                "wall restore did not reseal enclosure: " + describe(level, chunk, restored))) {
            return;
        }
        double capacityAfterRestore = EnclosureThermal.wallHeatCapacity(level, restored.enclosure());
        ThermoSystem restoredWall = new ThermoSystem(Boundary.SEALED, ThermalBoundary.CONDUCTIVE,
                350.0, 1.0, restored.enclosure().volume());
        EnclosureThermal.loadWall(level, restored.enclosure(), restoredWall);
        if (!check(helper, Math.abs(capacityAfterRestore - capacityBefore) <= 1.0e-6
                        && Math.abs(restoredWall.wallTemperature() - 401.0) <= 1.0e-6,
                "restored wall state mismatch capacity=" + capacityAfterRestore
                        + " expected=" + capacityBefore
                        + " wallT=" + restoredWall.wallTemperature())) {
            return;
        }
        record("wallRestored", describe(level, chunk, restored)
                + "|capacity=" + fmt(capacityAfterRestore)
                + "|wallT=" + fmt(restoredWall.wallTemperature()));

        level.getChunkSource().save(true);
        CompoundTag persisted = level.getChunkSource().chunkMap.read(chunk).join().orElse(null);
        if (!check(helper, persisted != null, "chunk nbt was not written for unload fixture")) {
            return;
        }
        record("saved", "chunkNbt=true|nbtEntries=" + persisted.size());
        level.getChunkSource().tick(() -> true, true);
        helper.runAfterDelay(60, () -> {
            boolean loadedAfterTick = level.getChunkSource().getChunkNow(chunk.x, chunk.z) != null;
            if (!check(helper, !loadedAfterTick,
                    "fixture chunk did not unload: " + describe(level, chunk, restored))) {
                return;
            }
            record("unloaded", "chunkNow=false|hasChunk="
                    + level.getChunkSource().hasChunk(chunk.x, chunk.z));

            level.getChunkAt(START);
            EnclosureScanner.Probe reloaded = probe(level);
            if (!check(helper, reloaded.enclosure().sealed()
                            && reloaded.enclosure().volume() == 27
                            && reloaded.enclosure().min().equals(INTERIOR_MIN)
                            && reloaded.enclosure().max().equals(INTERIOR_MAX),
                    "reloaded enclosure mismatch: " + describe(level, chunk, reloaded))) {
                return;
            }
            if (!check(helper, level.getBlockState(HOLE).is(Blocks.STONE)
                            && level.getBlockState(INTERIOR_MIN).isAir()
                            && level.getBlockState(START).isAir(),
                    "reloaded blocks mismatch hole=" + level.getBlockState(HOLE)
                            + " interior=" + level.getBlockState(INTERIOR_MIN))) {
                return;
            }
            double capacityReloaded = EnclosureThermal.wallHeatCapacity(level, reloaded.enclosure());
            ThermoSystem reloadedWall = new ThermoSystem(Boundary.SEALED,
                    ThermalBoundary.CONDUCTIVE, 350.0, 1.0, reloaded.enclosure().volume());
            EnclosureWallSavedData.WallState reloadedState = EnclosureThermal.loadWall(level,
                    reloaded.enclosure(), reloadedWall);
            if (!check(helper, Math.abs(capacityReloaded - capacityBefore) <= 1.0e-6
                            && Math.abs(reloadedWall.wallTemperature() - 401.0) <= 1.0e-6,
                    "reloaded wall state mismatch capacity=" + capacityReloaded
                            + " expected=" + capacityBefore
                            + " wallT=" + reloadedWall.wallTemperature()
                            + " state=" + reloadedState)) {
                return;
            }
            record("reloaded", describe(level, chunk, reloaded)
                    + "|capacity=" + fmt(capacityReloaded)
                    + "|wallT=" + fmt(reloadedWall.wallTemperature())
                    + "|savedDataScope=level_saved_data_memory_not_server_restart");

            clearArea(level);
            EnclosureWallSavedData.clear(level);
            helper.succeed();
        });
    }
}
