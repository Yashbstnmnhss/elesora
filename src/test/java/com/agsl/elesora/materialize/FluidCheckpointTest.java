package com.agsl.elesora.materialize;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.materialize.gas.engine.GasSavedData;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.ContentField;
import com.agsl.elesora.materialize.liquid.ContentLedger;
import com.agsl.elesora.materialize.liquid.HeatLedger;
import com.agsl.elesora.materialize.liquid.ReservoirHeat;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class FluidCheckpointTest {
    private static final BlockPos OLD_FIELD_POS = new BlockPos(3, 4, 5);
    private static final CompositionData MAIN_SPECIES =
            new CompositionData("Q2", List.of(new ElementCount(1, 0, 2)));
    private static final CompositionData VARIANT_SPECIES =
            new CompositionData("R2v", List.of(new ElementCount(2, 1, 2)));
    private static final GasSubstance MAIN_GAS =
            new GasSubstance(List.of(new ElementCount(3, 0, 2)), "S2", 0xAA0000, 0.4);
    private static final GasSubstance VARIANT_GAS =
            new GasSubstance(List.of(new ElementCount(4, 2, 1)), "Tv", 0x00AA00, 0.7);
    private static final String RESERVOIR_KEY = "elesora:test|body:0,0,0";

    private static FluidCheckpoint empty() {
        return new FluidCheckpoint(new ContentField(), new ReservoirHeat(), new GasSavedData(),
                new HeatLedger(), new ContentLedger());
    }

    @Test
    void liveGasAndFieldRestoreFromTheSameCut() {
        var checkpoint = empty();
        var grid = new GasGrid();
        checkpoint.gas().bind(grid);
        var cell = ContentCell.of(new CompositionData("test", List.of(new ElementCount(1, 2, 3))), 2, 0.5, 320);
        checkpoint.field().put(BlockPos.ZERO, cell);
        assertTrue(checkpoint.isDirty());
        var before = checkpoint.save(new CompoundTag(), null);
        checkpoint.setDirty(false);
        var gas = GasSubstance.synthetic(5, 0.1);
        assertTrue(grid.tryDeposit(0, 1, 0, Map.of(gas, 2.0), 320, () -> {
            checkpoint.field().put(BlockPos.ZERO, ContentCell.EMPTY);
            return true;
        }));
        grid.refreshAvailability((x, y, z) -> true);
        var after = checkpoint.save(new CompoundTag(), null);
        var original = FluidCheckpoint.load(before, null);
        var recovered = FluidCheckpoint.load(after, null);
        assertEquals(cell, original.field().cell(BlockPos.ZERO));
        assertEquals(0, original.gas().size());
        assertTrue(recovered.field().cell(BlockPos.ZERO).empty());
        var restored = new GasGrid();
        recovered.gas().bind(restored);
        assertEquals(2, restored.totalMoles());
        grid.clear();
        checkpoint.setDirty(false);
        assertTrue(checkpoint.isDirty());
        assertEquals(0, FluidCheckpoint.load(checkpoint.save(new CompoundTag(), null), null).gas().size());
        after.remove("reservoirs");
        assertThrows(IllegalStateException.class, () -> FluidCheckpoint.load(after, null));
    }

    @Test
    void dirtyPropagationAndReentrancy() {
        var checkpoint = empty();
        for (FluidPart part : List.of(checkpoint.field(), checkpoint.gas(), checkpoint.reservoirs(),
                checkpoint.heat(), checkpoint.environment())) {
            checkpoint.setDirty(false);
            assertTrue(checkpoint.begin());
            assertFalse(checkpoint.begin());
            part.setDirty();
            assertFalse(part.isDirty());
            assertFalse(checkpoint.isDirty());
            checkpoint.finish();
            assertTrue(checkpoint.isDirty());
        }
    }

    private static CompoundTag stack(int count) {
        var tag = new CompoundTag();
        tag.putInt("count", count);
        return tag;
    }

    private static CompoundTag next(CompoundTag history, int count) {
        var rows = new ListTag();
        var change = new CompoundTag();
        change.putInt("slot", 1);
        change.put("before", stack(count));
        change.put("after", stack(count + 1));
        rows.add(change);
        return PlayerFluidExchange.append(history, rows);
    }

    @Test
    void receiptsWorkInBothDirectionsAndRejectConflicts() {
        var zero = new CompoundTag();
        var one = next(zero, 0);
        var two = next(one, 1);
        var three = next(two, 2);
        var plan = new TreeMap<Integer, CompoundTag>();
        assertTrue(PlayerFluidExchange.plan(three, one, plan, slot -> stack(1)));
        assertEquals(stack(3), plan.get(1));
        plan.clear();
        assertTrue(PlayerFluidExchange.plan(one, three, plan, slot -> stack(3)));
        assertEquals(stack(1), plan.get(1));
        assertFalse(PlayerFluidExchange.plan(two, next(zero, 42), new TreeMap<>(), slot -> stack(1)));
        assertFalse(PlayerFluidExchange.plan(three, one, new TreeMap<>(), slot -> stack(99)));
        var expired = three;
        for (int i = 3; i < 36; i++) {
            expired = next(expired, i);
        }
        assertFalse(PlayerFluidExchange.plan(expired, one, new TreeMap<>(), slot -> stack(1)));
        var checkpoint = empty();
        checkpoint.record("player", three);
        var stored = checkpoint.save(new CompoundTag(), null);
        assertEquals(three, FluidCheckpoint.load(stored, null).history("player"));
    }

    private static CompoundTag compositionTag(CompositionData data) {
        var tag = new CompoundTag();
        tag.putString("formula", data.formula());
        data.identity().write(tag);
        return tag;
    }

    private static CompositionData readComposition(CompoundTag tag) {
        return new CompositionData(tag.getString("formula"), SpeciesIdentity.read(tag));
    }

    private static CompoundTag versionOneSave() {
        var v1 = new CompoundTag();
        v1.putInt("version", 1);
        var field = new ContentField();
        field.put(OLD_FIELD_POS, new ContentCell(0.5,
                Map.of(MAIN_SPECIES, 1.25, VARIANT_SPECIES, 0.75), 312.5));
        v1.put("field", field.save(new CompoundTag(), null));

        var gas = new GasSavedData();
        var grid = new GasGrid();
        gas.bind(grid);
        assertTrue(grid.tryDeposit(0, 0, 0, Map.of(MAIN_GAS, 2.0), 330.0));
        assertTrue(grid.tryDeposit(1, 0, 0, Map.of(VARIANT_GAS, 1.5), 280.0));
        grid.refreshAvailability((x, y, z) -> true);
        gas.capture(grid);
        v1.put("gas", gas.save(new CompoundTag(), null));

        var state = new CompoundTag();
        state.putString("fluid", RESERVOIR_KEY);
        state.putDouble("heat", 1234.5);
        state.putDouble("volume", 6.0);
        state.putDouble("base_volume", 8.0);
        state.putDouble("base_temperature", 290.0);
        state.putDouble("heat_capacity", 400.0);
        state.putDouble("recharge", 0.2);
        var fractions = new LinkedHashMap<CompositionData, Double>();
        fractions.put(MAIN_SPECIES, 0.25);
        fractions.put(VARIANT_SPECIES, 0.75);
        var species = new ListTag();
        for (var entry : fractions.entrySet()) {
            var part = new CompoundTag();
            part.put("composition", compositionTag(entry.getKey()));
            part.putDouble("fraction", entry.getValue());
            species.add(part);
        }
        state.put("species", species);
        state.putLong("representative", OLD_FIELD_POS.asLong());
        var states = new ListTag();
        states.add(state);
        var reservoirs = new CompoundTag();
        reservoirs.put("states", states);
        v1.put("reservoirs", reservoirs);
        return v1;
    }

    private static CompoundTag legacyHeat() {
        var tag = new CompoundTag();
        tag.putDouble("latent", 77.25);
        tag.putDouble("environment", -33.5);
        return tag;
    }

    private static CompoundTag legacyEnvironment() {
        var tag = new CompoundTag();
        tag.putDouble("environment_moles", 12.75);
        tag.putDouble("environment_volume", 3.5);
        return tag;
    }

    private static FluidCheckpoint migrate(CompoundTag v1, CompoundTag history) {
        var input = v1.copy();
        var exchanges = new CompoundTag();
        exchanges.put("player", history.copy());
        input.put("exchanges", exchanges);
        return FluidCheckpoint.migrateVersionOne(input, null,
                HeatLedger.load(legacyHeat(), null), ContentLedger.load(legacyEnvironment(), null));
    }

    @Test
    void checkpointRejectsMalformedInventoryListsAndLegacyExchangeHistory() {
        var malformedList = new ListTag();
        malformedList.add(StringTag.valueOf("invalid"));
        for (var key : List.of("field", "reservoirs", "gas")) {
            var listKey = switch (key) {
                case "field" -> "cells";
                case "reservoirs" -> "states";
                default -> "nodes";
            };
            var legacy = versionOneSave();
            legacy.getCompound(key).put(listKey, malformedList.copy());
            assertThrows(IllegalStateException.class, () -> FluidCheckpoint.migrateVersionOne(legacy, null,
                    new HeatLedger(), new ContentLedger()));
            var current = versionTwoSave();
            current.getCompound(key).put(listKey, malformedList.copy());
            assertThrows(IllegalStateException.class, () -> FluidCheckpoint.load(current, null));
        }
        var malformedHistory = versionOneSave();
        malformedHistory.putString("exchanges", "invalid");
        assertThrows(IllegalStateException.class, () -> FluidCheckpoint.migrateVersionOne(malformedHistory, null,
                new HeatLedger(), new ContentLedger()));
        var absentHistory = versionOneSave();
        var migrated = FluidCheckpoint.migrateVersionOne(absentHistory, null, new HeatLedger(), new ContentLedger());
        assertTrue(migrated.history("player").isEmpty());
        assertEquals(2.0, migrated.field().cell(OLD_FIELD_POS).totalMoles(), 0.0);
    }

    @Test
    void checkpointRejectsWrongVersionAndMissingSections() {
        var wrongLegacy = versionOneSave();
        wrongLegacy.putInt("version", 2);
        assertThrows(IllegalStateException.class, () -> FluidCheckpoint.migrateVersionOne(
                wrongLegacy, null, new HeatLedger(), new ContentLedger()));
        for (int version : List.of(0, 1, 3)) {
            var wrongCurrent = versionTwoSave();
            wrongCurrent.putInt("version", version);
            assertThrows(IllegalStateException.class, () -> FluidCheckpoint.load(wrongCurrent, null));
        }
        for (String section : List.of("field", "reservoirs", "gas")) {
            var legacyMissing = versionOneSave();
            legacyMissing.remove(section);
            assertThrows(IllegalStateException.class, () -> FluidCheckpoint.migrateVersionOne(
                    legacyMissing, null, new HeatLedger(), new ContentLedger()));
            var currentMissing = versionTwoSave();
            currentMissing.remove(section);
            assertThrows(IllegalStateException.class, () -> FluidCheckpoint.load(currentMissing, null));
        }
        for (String pair : List.of("field:cells", "reservoirs:states", "gas:nodes")) {
            String[] path = pair.split(":");
            var legacyMissing = versionOneSave();
            legacyMissing.getCompound(path[0]).remove(path[1]);
            assertThrows(IllegalStateException.class, () -> FluidCheckpoint.migrateVersionOne(
                    legacyMissing, null, new HeatLedger(), new ContentLedger()));
            var currentMissing = versionTwoSave();
            currentMissing.getCompound(path[0]).remove(path[1]);
            assertThrows(IllegalStateException.class, () -> FluidCheckpoint.load(currentMissing, null));
        }
    }

    @Test
    void malformedOwnerHistoryIsPreservedAndNeverTreatedAsEmpty() {
        var legacy = versionOneSave();
        var exchanges = new CompoundTag();
        exchanges.putString("player", "corrupt");
        legacy.put("exchanges", exchanges);
        var migrated = FluidCheckpoint.migrateVersionOne(legacy, null,
                new HeatLedger(), new ContentLedger());
        assertFalse(migrated.historyValid("player"));
        assertTrue(migrated.historyValid("other"));
        var saved = migrated.save(new CompoundTag(), null);
        assertEquals("corrupt", saved.getCompound("exchanges").getString("player"));
        var reloaded = FluidCheckpoint.load(saved, null);
        assertFalse(reloaded.historyValid("player"));
        assertTrue(reloaded.historyValid("other"));
        assertEquals("corrupt", reloaded.save(new CompoundTag(), null)
                .getCompound("exchanges").getString("player"));
    }

    @Test
    void innerInventoryEntryCorruptionRejectsOrIsRecordedAsDefect() {
        var badFieldVariant = versionOneSave();
        badFieldVariant.getCompound("field").getList("cells", Tag.TAG_COMPOUND).getCompound(0)
                .getList("species", Tag.TAG_COMPOUND).getCompound(0)
                .getList("counts", Tag.TAG_COMPOUND).getCompound(0).putInt("variant", -1);
        assertThrows(IllegalArgumentException.class, () -> FluidCheckpoint.migrateVersionOne(
                badFieldVariant, null, new HeatLedger(), new ContentLedger()));

        var badFieldHash = versionOneSave();
        badFieldHash.getCompound("field").getList("cells", Tag.TAG_COMPOUND).getCompound(0)
                .getList("species", Tag.TAG_COMPOUND).getCompound(0)
                .putString("structure_hash", "not-a-long");
        assertThrows(IllegalArgumentException.class, () -> FluidCheckpoint.migrateVersionOne(
                badFieldHash, null, new HeatLedger(), new ContentLedger()));

        var badReservoir = versionOneSave();
        badReservoir.getCompound("reservoirs").getList("states", Tag.TAG_COMPOUND).getCompound(0)
                .getList("species", Tag.TAG_COMPOUND).getCompound(0).getCompound("composition")
                .getList("counts", Tag.TAG_COMPOUND).getCompound(0).putInt("variant", -1);
        assertThrows(IllegalArgumentException.class, () -> FluidCheckpoint.migrateVersionOne(
                badReservoir, null, new HeatLedger(), new ContentLedger()));

        var badGas = versionOneSave();
        badGas.getCompound("gas").getList("nodes", Tag.TAG_COMPOUND).getCompound(0)
                .getList("parts", Tag.TAG_COMPOUND).getCompound(0)
                .getList("counts", Tag.TAG_COMPOUND).getCompound(0).putInt("variant", -1);
        assertThrows(IllegalArgumentException.class, () -> FluidCheckpoint.migrateVersionOne(
                badGas, null, new HeatLedger(), new ContentLedger()));

        var missingVolume = versionOneSave();
        missingVolume.getCompound("field").getList("cells", Tag.TAG_COMPOUND).getCompound(0)
                .remove("volume");
        var migrated = FluidCheckpoint.migrateVersionOne(
                missingVolume, null, new HeatLedger(), new ContentLedger());
        ContentCell cell = migrated.field().cell(OLD_FIELD_POS);
        System.out.println("FLUID_CHECKPOINT inner | missing volume | volume=" + cell.volume()
                + " totalMoles=" + cell.totalMoles() + " temperature=" + cell.temperature());
        assertEquals(0.0, cell.volume(), 0.0);
        assertEquals(2.0, cell.totalMoles(), 0.0);
        assertEquals(312.5, cell.temperature(), 0.0,
                "DEFECT for H1: a cell entry without volume loads as volume 0 while moles stay, "
                        + "indistinguishable from data loss");
    }

    @Test
    void currentCheckpointRejectsInnerEntryCorruptionAndMalformedExchanges() {
        var badFieldVariant = versionTwoSave();
        badFieldVariant.getCompound("field").getList("cells", Tag.TAG_COMPOUND).getCompound(0)
                .getList("species", Tag.TAG_COMPOUND).getCompound(0)
                .getList("counts", Tag.TAG_COMPOUND).getCompound(0).putInt("variant", -1);
        assertThrows(IllegalArgumentException.class, () -> FluidCheckpoint.load(badFieldVariant, null));

        var badFieldHash = versionTwoSave();
        badFieldHash.getCompound("field").getList("cells", Tag.TAG_COMPOUND).getCompound(0)
                .getList("species", Tag.TAG_COMPOUND).getCompound(0)
                .putString("structure_hash", "not-a-long");
        assertThrows(IllegalArgumentException.class, () -> FluidCheckpoint.load(badFieldHash, null));

        var badReservoir = versionTwoSave();
        badReservoir.getCompound("reservoirs").getList("states", Tag.TAG_COMPOUND).getCompound(0)
                .getList("species", Tag.TAG_COMPOUND).getCompound(0).getCompound("composition")
                .getList("counts", Tag.TAG_COMPOUND).getCompound(0).putInt("variant", -1);
        assertThrows(IllegalArgumentException.class, () -> FluidCheckpoint.load(badReservoir, null));

        var badGas = versionTwoSave();
        badGas.getCompound("gas").getList("nodes", Tag.TAG_COMPOUND).getCompound(0)
                .getList("parts", Tag.TAG_COMPOUND).getCompound(0)
                .getList("counts", Tag.TAG_COMPOUND).getCompound(0).putInt("variant", -1);
        assertThrows(IllegalArgumentException.class, () -> FluidCheckpoint.load(badGas, null));

        var badExchanges = versionTwoSave();
        badExchanges.putString("exchanges", "invalid");
        assertThrows(IllegalStateException.class, () -> FluidCheckpoint.load(badExchanges, null));
    }

    private static CompoundTag versionTwoSave() {
        return migrate(versionOneSave(), next(new CompoundTag(), 0)).save(new CompoundTag(), null);
    }

    private static String fmt(double value) {
        return Double.toString(value);
    }

    private static Map<String, String> snapshot(FluidCheckpoint checkpoint) {
        var out = new TreeMap<String, String>();
        var cell = checkpoint.field().cell(OLD_FIELD_POS);
        out.put("field.volume", fmt(cell.volume()));
        out.put("field.temperature", fmt(cell.temperature()));
        for (var entry : cell.moles().entrySet()) {
            out.put("field.mol." + entry.getKey().canonicalKey(), fmt(entry.getValue()));
        }
        for (var entry : cell.atomMoles().entrySet()) {
            out.put("field.atom." + entry.getKey(), fmt(entry.getValue()));
        }
        var states = checkpoint.reservoirs().save(new CompoundTag(), null).getList("states", Tag.TAG_COMPOUND);
        for (int i = 0; i < states.size(); i++) {
            var state = states.getCompound(i);
            String prefix = "reservoir." + state.getString("fluid") + ".";
            for (String key : List.of("heat", "volume", "base_volume", "base_temperature",
                    "heat_capacity", "recharge")) {
                out.put(prefix + key, fmt(state.getDouble(key)));
            }
            var species = state.getList("species", Tag.TAG_COMPOUND);
            for (int s = 0; s < species.size(); s++) {
                var part = species.getCompound(s);
                var composition = readComposition(part.getCompound("composition"));
                out.put(prefix + "fraction." + composition.canonicalKey(), fmt(part.getDouble("fraction")));
            }
            out.put(prefix + "representative", Long.toString(state.getLong("representative")));
        }
        var nodes = checkpoint.gas().save(new CompoundTag(), null).getList("nodes", Tag.TAG_COMPOUND);
        for (int i = 0; i < nodes.size(); i++) {
            var node = nodes.getCompound(i);
            String prefix = "gas." + node.getInt("x") + "," + node.getInt("y") + "," + node.getInt("z") + ".";
            out.put(prefix + "amount", fmt(node.getDouble("amount")));
            out.put(prefix + "temperature", fmt(node.getDouble("temperature")));
            var parts = node.getList("parts", Tag.TAG_COMPOUND);
            for (int p = 0; p < parts.size(); p++) {
                var part = parts.getCompound(p);
                var gas = new GasSubstance(SpeciesIdentity.read(part), part.getString("formula"),
                        part.getInt("color"), part.getDouble("density"));
                out.put(prefix + "mol." + gas.identity().key(), fmt(part.getDouble("moles")));
            }
        }
        var heat = checkpoint.heat().save(new CompoundTag(), null);
        out.put("heat.latent", fmt(heat.getDouble("latent")));
        out.put("heat.environment", fmt(heat.getDouble("environment")));
        var environment = checkpoint.environment().save(new CompoundTag(), null);
        out.put("environment.moles", fmt(environment.getDouble("environment_moles")));
        out.put("environment.volume", fmt(environment.getDouble("environment_volume")));
        var history = checkpoint.history("player");
        var entries = history.getList("entries", Tag.TAG_COMPOUND);
        out.put("exchanges.entries", Integer.toString(entries.size()));
        out.put("exchanges.lastId", Long.toString(entries.isEmpty() ? -1
                : entries.getCompound(entries.size() - 1).getLong("id")));
        return out;
    }

    private static double molesOf(GasGrid.Node node, GasSubstance gas) {
        var parcel = node.parts().get(gas);
        return parcel == null ? 0.0 : parcel.moles();
    }

    private static void writeDat(Path path, CompoundTag data) throws IOException {
        SharedConstants.tryDetectVersion();
        var root = new CompoundTag();
        root.put("data", data);
        NbtUtils.addCurrentDataVersion(root);
        NbtIo.writeCompressed(root, path);
    }

    private static String sha256(Path path) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path));
        var text = new StringBuilder();
        for (byte value : digest) {
            text.append(String.format("%02x", value & 0xFF));
        }
        return text.toString();
    }

    private static Path evidenceDir() throws IOException {
        Path path = Path.of("build", "h1-r7-checkpoint-evidence");
        Files.createDirectories(path);
        return path;
    }

    @Test
    void versionOneMigratesAndSurvivesTwoRestarts() throws Exception {
        var v1 = versionOneSave();
        var history = next(new CompoundTag(), 0);
        var migrated = migrate(v1, history);
        var baseline = snapshot(migrated);
        var first = migrated.save(new CompoundTag(), null);
        assertEquals(2, first.getInt("version"));

        Path evidence = evidenceDir();
        writeDat(evidence.resolve("checkpoint.v1.dat"), v1);
        writeDat(evidence.resolve("checkpoint.v2.dat"), first);

        var restartOne = FluidCheckpoint.load(first, null);
        var firstSnapshot = snapshot(restartOne);
        assertEquals(baseline, firstSnapshot);
        var restartTwo = FluidCheckpoint.load(restartOne.save(new CompoundTag(), null), null);
        var secondSnapshot = snapshot(restartTwo);
        assertEquals(baseline, secondSnapshot);

        var rows = new ArrayList<String>();
        rows.add("stage\tkey\tvalue");
        for (var entry : baseline.entrySet()) {
            rows.add("migrated\t" + entry.getKey() + "\t" + entry.getValue());
        }
        for (var entry : firstSnapshot.entrySet()) {
            rows.add("restart1\t" + entry.getKey() + "\t" + entry.getValue());
        }
        for (var entry : secondSnapshot.entrySet()) {
            rows.add("restart2\t" + entry.getKey() + "\t" + entry.getValue());
        }
        rows.add("hash\tcheckpoint.v1.dat\t" + sha256(evidence.resolve("checkpoint.v1.dat")));
        rows.add("hash\tcheckpoint.v2.dat\t" + sha256(evidence.resolve("checkpoint.v2.dat")));
        Files.write(evidence.resolve("migration.tsv"), rows, StandardCharsets.UTF_8);

        var cell = restartTwo.field().cell(OLD_FIELD_POS);
        assertEquals(0.5, cell.volume(), 0.0);
        assertEquals(312.5, cell.temperature(), 0.0);
        assertEquals(1.25, cell.moles().get(MAIN_SPECIES), 0.0);
        assertEquals(0.75, cell.moles().get(VARIANT_SPECIES), 0.0);
        assertEquals(2.5, cell.atomMoles().get(ElementVariantKey.of(new ElementCount(1, 0, 2))), 0.0);
        assertEquals(1.5, cell.atomMoles().get(ElementVariantKey.of(new ElementCount(2, 1, 2))), 0.0);

        var states = restartTwo.reservoirs().save(new CompoundTag(), null).getList("states", Tag.TAG_COMPOUND);
        var state = states.getCompound(0);
        assertEquals(RESERVOIR_KEY, state.getString("fluid"));
        assertEquals(1234.5, state.getDouble("heat"), 0.0);
        assertEquals(6.0, state.getDouble("volume"), 0.0);
        assertEquals(400.0, state.getDouble("heat_capacity"), 0.0);
        var fractions = new TreeMap<String, Double>();
        var species = state.getList("species", Tag.TAG_COMPOUND);
        for (int i = 0; i < species.size(); i++) {
            var part = species.getCompound(i);
            fractions.put(readComposition(part.getCompound("composition")).canonicalKey(),
                    part.getDouble("fraction"));
        }
        assertEquals(0.25, fractions.get(MAIN_SPECIES.canonicalKey()), 0.0);
        assertEquals(0.75, fractions.get(VARIANT_SPECIES.canonicalKey()), 0.0);

        var heat = restartTwo.heat().save(new CompoundTag(), null);
        assertEquals(77.25, heat.getDouble("latent"), 0.0);
        assertEquals(-33.5, heat.getDouble("environment"), 0.0);
        var environment = restartTwo.environment().save(new CompoundTag(), null);
        assertEquals(12.75, environment.getDouble("environment_moles"), 0.0);
        assertEquals(3.5, environment.getDouble("environment_volume"), 0.0);
        assertEquals(history, restartTwo.history("player"));

        var restoredGas = GasSavedData.load(restartTwo.gas().save(new CompoundTag(), null), null);
        var grid = new GasGrid();
        restoredGas.bind(grid);
        grid.refreshAvailability((x, y, z) -> true);
        assertEquals(2, grid.inventorySize());
        assertEquals(0, grid.nodes().size());
        assertEquals(0.0, grid.totalMoles(), 0.0);
        var byPosition = new TreeMap<Long, GasGrid.Node>();
        for (var node : grid.inventory()) {
            byPosition.put(BlockPos.asLong(node.x(), node.y(), node.z()), node);
        }
        var mainNode = byPosition.get(BlockPos.asLong(0, 0, 0));
        var variantNode = byPosition.get(BlockPos.asLong(1, 0, 0));
        assertNotNull(mainNode);
        assertNotNull(variantNode);
        assertEquals(2.0, molesOf(mainNode, MAIN_GAS), 0.0);
        assertEquals(330.0, mainNode.temperature(), 0.0);
        assertEquals(1.5, molesOf(variantNode, VARIANT_GAS), 0.0);
        assertEquals(280.0, variantNode.temperature(), 0.0);
    }

    private record Segment(String name, Consumer<CompoundTag> corrupt) {
    }

    private static void removeFromSection(CompoundTag root, String section, String key) {
        var sub = root.getCompound(section).copy();
        sub.remove(key);
        root.put(section, sub);
    }

    @Test
    void eachDamagedSegmentKeepsEvidenceAndIsRejected() throws Exception {
        var v2 = versionTwoSave();
        Path evidence = evidenceDir();
        Path original = evidence.resolve("checkpoint.original.dat");
        writeDat(original, v2);
        String originalHash = sha256(original);

        var rows = new ArrayList<String>();
        rows.add("segment\toriginal_sha256\tcorrupt_sha256\tresult");
        for (var segment : List.of(
                new Segment("field", tag -> removeFromSection(tag, "field", "cells")),
                new Segment("reservoirs", tag -> removeFromSection(tag, "reservoirs", "states")),
                new Segment("gas", tag -> removeFromSection(tag, "gas", "nodes")),
                new Segment("heat", tag -> removeFromSection(tag, "heat", "latent")),
                new Segment("environment", tag -> removeFromSection(tag, "environment", "environment_moles")),
                new Segment("exchanges", tag -> tag.remove("exchanges")))) {
            var damaged = v2.copy();
            segment.corrupt().accept(damaged);
            Path file = evidence.resolve("checkpoint.corrupt-" + segment.name() + ".dat");
            writeDat(file, damaged);
            String result;
            try {
                var root = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
                FluidCheckpoint.load(root.getCompound("data"), null);
                result = "ACCEPTED";
            } catch (Exception error) {
                result = error.getClass().getSimpleName() + ": " + error.getMessage();
            }
            rows.add(segment.name() + "\t" + originalHash + "\t" + sha256(file) + "\t"
                    + result.replace('\t', ' '));
            assertTrue(result.startsWith("IllegalStateException"), segment.name() + " " + result);
            assertTrue(Files.exists(file), segment.name());
        }
        assertEquals(6, rows.size() - 1);
        Files.write(evidence.resolve("evidence.tsv"), rows, StandardCharsets.UTF_8);
    }

    @Test
    void invalidRecoveryLeavesNoPartialPlan() {
        var zero = new CompoundTag();
        var valid = next(next(zero, 0), 1);
        var entries = valid.getList("entries", Tag.TAG_COMPOUND);
        entries.getCompound(1).getList("slots", Tag.TAG_COMPOUND)
                .getCompound(0).put("before", stack(99));
        var staged = new TreeMap<Integer, CompoundTag>();
        staged.put(7, stack(8));
        assertFalse(PlayerFluidExchange.plan(valid, zero, staged, slot -> stack(0)));
        assertEquals(Map.of(7, stack(8)), staged);

        var duplicate = next(zero, 0);
        var slots = duplicate.getList("entries", Tag.TAG_COMPOUND)
                .getCompound(0).getList("slots", Tag.TAG_COMPOUND);
        slots.add(slots.getCompound(0).copy());
        assertFalse(PlayerFluidExchange.plan(duplicate, zero, staged, slot -> stack(0)));
        assertEquals(Map.of(7, stack(8)), staged);
    }

    @Test
    void invalidOwnerHistoryCannotBecomeEmptyHistory() {
        var owner = new CompoundTag();
        assertTrue(PlayerFluidExchange.historySlotValid(owner, "player"));
        owner.putString("player", "damaged");
        assertFalse(PlayerFluidExchange.historySlotValid(owner, "player"));
        owner.put("player", new CompoundTag());
        assertTrue(PlayerFluidExchange.historySlotValid(owner, "player"));
    }
}
