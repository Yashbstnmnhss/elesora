package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.container.FieldManager;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;

public final class ContentLedger extends SavedData {
    private static final String NAME = "elesora_content_ledger";
    private static final String ENVIRONMENT_MOLES = "environment_moles";
    private static final String ENVIRONMENT_VOLUME = "environment_volume";

    private double environmentMoles;
    private double environmentVolume;

    public static ContentLedger get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(ContentLedger::new, ContentLedger::load), NAME);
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
        return data;
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        tag.putDouble(ENVIRONMENT_MOLES, environmentMoles);
        tag.putDouble(ENVIRONMENT_VOLUME, environmentVolume);
        return tag;
    }
}
