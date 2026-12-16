package com.agsl.elesora.container;

import com.agsl.elesora.Elesora;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class EnclosureWallGameTests {
    private EnclosureWallGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "serial_enclos_wallStatePersistsAndReloadsByGeometry")
    public static void wallStatePersistsAndReloadsByGeometry(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos interior = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(interior, Blocks.AIR.defaultBlockState());
        for (Direction direction : Direction.values()) {
            level.setBlockAndUpdate(interior.relative(direction), Blocks.STONE.defaultBlockState());
        }
        Enclosure enclosure = new Enclosure(true, 1, 1, List.of(),
                interior, interior, List.of(interior));
        EnclosureWallSavedData.clear(level);
        double capacity = EnclosureThermal.wallHeatCapacity(level, enclosure);
        if (capacity <= 0.0) {
            helper.fail("wall heat capacity was not computed from boundary blocks");
            return;
        }
        ThermoSystem system = new ThermoSystem(Boundary.SEALED, ThermalBoundary.CONDUCTIVE,
                350.0, 1.0, 1);
        EnclosureThermal.loadWall(level, enclosure, system);
        if (Math.abs(system.wallHeatCapacity() - capacity) > 1.0e-6) {
            helper.fail("loaded wall capacity mismatch: " + system.wallHeatCapacity()
                    + " != " + capacity);
            return;
        }
        system.setWallState(capacity, 412.0);
        EnclosureThermal.saveWall(level, enclosure, system);
        ThermoSystem reloaded = new ThermoSystem(Boundary.SEALED, ThermalBoundary.CONDUCTIVE,
                350.0, 1.0, 1);
        EnclosureThermal.loadWall(level, enclosure, reloaded);
        if (Math.abs(reloaded.wallTemperature() - 412.0) > 1.0e-6) {
            helper.fail("wall temperature did not reload: " + reloaded.wallTemperature());
            return;
        }
        Enclosure shifted = new Enclosure(true, 1, 1, List.of(),
                interior.east(2), interior.east(2), List.of(interior.east(2)));
        ThermoSystem other = new ThermoSystem(Boundary.SEALED, ThermalBoundary.CONDUCTIVE,
                350.0, 1.0, 1);
        EnclosureThermal.loadWall(level, shifted, other);
        if (Math.abs(other.wallTemperature() - 412.0) <= 1.0e-6) {
            helper.fail("different enclosure geometries shared wall state");
            return;
        }
        CompoundTag saved = EnclosureWallSavedData.get(level)
                .save(new CompoundTag(), level.registryAccess());
        EnclosureWallSavedData copy = EnclosureWallSavedData.load(saved, level.registryAccess());
        if (Math.abs(copy.state(enclosure, capacity, 0.0).temperature() - 412.0) > 1.0e-6) {
            helper.fail("wall state did not survive NBT save/load");
            return;
        }
        for (Direction direction : Direction.values()) {
            level.setBlockAndUpdate(interior.relative(direction), Blocks.AIR.defaultBlockState());
        }
        EnclosureWallSavedData.clear(level);
        helper.succeed();
    }
}
