package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.LiquidCalibration;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiquidWorldTickerTest {
    private static ElementTable table() {
        return new ElementTable(1234L, List.of(
                new Element(0, 1, 1, "A", "a", 2, 3.0, 2.0, 4.0, 3.0, List.of(), false)));
    }

    private static FluidContent volumeContent(ElementTable table, double volume) {
        CompositionData species = new CompositionData("W", List.of(new ElementCount(0, 1)));
        return FluidContent.of(species, volume / VolumeModel.molarVolume(table, species), 300.0);
    }

    @BeforeEach
    void resetCalibration() {
        LiquidCalibration.reset();
    }

    @Test
    void stepCommitsSnapshotFlowChangesAndIsIdempotentWhenStable() {
        ElementTable table = table();
        LiquidWorld world = new LiquidWorld();
        BlockPos left = new BlockPos(0, 64, 0);
        BlockPos right = new BlockPos(1, 64, 0);
        world.put(left, volumeContent(table, 1.0));
        LiquidFlowSystem.Geometry geometry = pos ->
                pos.equals(left) || pos.equals(right) ? 1.0 : 0.0;
        LiquidWorldTicker.Step first = LiquidWorldTicker.step(table, world, geometry);
        assertTrue(first.changed());
        assertEquals(2, first.changedCells());
        assertEquals(Set.of(left, right), first.changedPositions());
        assertEquals(1L, first.transactionId());
        assertEquals(1.0, first.volumeBefore(), 1.0e-9);
        assertEquals(1.0, first.volumeAfter(), 1.0e-9);
        assertEquals(0.5, VolumeModel.volume(table, world.cell(left)), 1.0e-9);
        assertEquals(0.5, VolumeModel.volume(table, world.cell(right)), 1.0e-9);
        assertEquals(volumeContent(table, 1.0).totalMoles(),
                world.cell(left).totalMoles() + world.cell(right).totalMoles(), 1.0e-9);
        CompoundTag saved = world.save();
        LiquidWorld reloaded = LiquidWorld.load(saved);
        assertEquals(world.snapshot(), reloaded.snapshot());
        LiquidWorldTicker.Step second = LiquidWorldTicker.step(table, reloaded, geometry);
        assertFalse(second.changed());
        assertEquals(0, second.changedCells());
        assertTrue(second.changedPositions().isEmpty());
        assertEquals(1L, second.transactionId());
        assertEquals(reloaded.snapshot(), second.snapshot());
    }

    @Test
    void emptyWorldAndInvalidArgumentsAreHandled() {
        ElementTable table = table();
        LiquidWorld world = new LiquidWorld();
        LiquidWorldTicker.Step empty = LiquidWorldTicker.step(table, world, pos -> 1.0);
        assertFalse(empty.changed());
        assertEquals(0.0, empty.volumeBefore(), 0.0);
        assertEquals(0L, empty.transactionId());
        assertThrows(IllegalArgumentException.class,
                () -> LiquidWorldTicker.step(null, world, pos -> 1.0));
        assertThrows(IllegalArgumentException.class,
                () -> LiquidWorldTicker.step(table, null, pos -> 1.0));
        assertThrows(IllegalArgumentException.class,
                () -> LiquidWorldTicker.step(table, world, null));
    }

    @Test
    void legacyGuardStillDetectsOldWorldFilesOnDisk(@TempDir Path root) throws Exception {
        Path file = root.resolve("data").resolve("elesora_fluids.dat");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "legacy");
        LegacyFluidGuard.Inspection inspection = LegacyFluidGuard.inspect(root);
        assertTrue(inspection.requiresRejection());
        assertTrue(Files.exists(file));
    }
}
