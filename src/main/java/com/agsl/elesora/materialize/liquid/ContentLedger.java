package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.materialize.FluidCheckpoint;
import com.agsl.elesora.materialize.FluidPart;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ContentLedger extends FluidPart {

    private static final String ENVIRONMENT_MOLES = "environment_moles";
    private static final String ENVIRONMENT_VOLUME = "environment_volume";
    private static final String ENVIRONMENT_SPECIES = "environment_species";

    private double environmentMoles;
    private double environmentVolume;
    private final Map<CompositionData, Double> species = new LinkedHashMap<>();

    public static ContentLedger get(ServerLevel level) {
        return FluidCheckpoint.get(level).environment();
    }

    public static void addEnvironment(ServerLevel level, double moles, double volume) {
        if (level == null || (Math.abs(moles) <= 1.0e-9 && Math.abs(volume) <= 1.0e-9)) {
            return;
        }
        ContentLedger data = get(level);
        data.environmentMoles += moles;
        data.environmentVolume += volume;
        data.setDirty();
    }

    public static double environmentMoles(ServerLevel level) {
        return get(level).environmentMoles;
    }

    public static void addEnvironment(ServerLevel level, CompositionData material, double moles, double volume) {
        if (level == null || material == null || material.empty() || !Double.isFinite(moles)
                || !Double.isFinite(volume) || (moles == 0.0 && volume == 0.0)) {
            return;
        }
        ContentLedger data = get(level);
        data.environmentMoles += moles;
        data.environmentVolume += volume;
        data.species.merge(material, moles, Double::sum);
        data.setDirty();
    }

    public static Map<CompositionData, Double> environmentSpecies(ServerLevel level) {
        return Collections.unmodifiableMap(new LinkedHashMap<>(get(level).species));
    }

    public static double environmentVolume(ServerLevel level) {
        return get(level).environmentVolume;
    }

    public record Audit(double fieldMoles, double blockMoles, double gasMoles,
                        double environmentMoles, double environmentVolume,
                        int fieldCells, int blockCells) {
        public double liquidMoles() {
            return fieldMoles + blockMoles;
        }

        public double totalMoles() {
            return fieldMoles + blockMoles + gasMoles + environmentMoles;
        }

        public boolean balanced(double expected, double tolerance) {
            return Math.abs(totalMoles() - expected) <= tolerance;
        }
    }

    public static Audit audit(ServerLevel level) {
        double fieldMoles = 0.0;
        int fieldCells = 0;
        for (ContentCell cell : ContentField.get(level).snapshot().values()) {
            fieldMoles += cell.totalMoles();
            fieldCells++;
        }
        for (var pending : ContentField.get(level).displacedSnapshot().values()) {
            for (ContentCell cell : pending) {
                fieldMoles += cell.totalMoles();
                fieldCells++;
            }
        }
        double blockMoles = 0.0;
        int blockCells = 0;
        for (ContentCell cell : LiquidCellIndex.loadedCells(level)) {
            blockMoles += cell.totalMoles();
            blockCells++;
        }
        double gasMoles = FieldManager.state(level).gasGrid().totalMoles();
        ContentLedger data = get(level);
        return new Audit(fieldMoles, blockMoles, gasMoles, data.environmentMoles,
                data.environmentVolume, fieldCells, blockCells);
    }

    public static ContentLedger load(CompoundTag tag, HolderLookup.Provider registries) {
        ContentLedger data = new ContentLedger();
        data.environmentMoles = tag.getDouble(ENVIRONMENT_MOLES);
        data.environmentVolume = tag.getDouble(ENVIRONMENT_VOLUME);
        ListTag list = tag.getList(ENVIRONMENT_SPECIES, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag part = list.getCompound(i);
            CompositionData material = LiquidSpeciesTag.read(part);
            double amount = part.getDouble("moles");
            if (!material.empty() && Double.isFinite(amount)) {
                data.species.merge(material, amount, Double::sum);
            }
        }
        return data;
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        tag.putDouble(ENVIRONMENT_MOLES, environmentMoles);
        tag.putDouble(ENVIRONMENT_VOLUME, environmentVolume);
        ListTag list = new ListTag();
        species.entrySet().stream().sorted(Map.Entry.comparingByKey(
                Comparator.comparing(CompositionData::canonicalKey))).forEach(entry -> {
            CompoundTag part = LiquidSpeciesTag.write(entry.getKey());
            part.putDouble("moles", entry.getValue());
            list.add(part);
        });
        tag.put(ENVIRONMENT_SPECIES, list);
        return tag;
    }
}
