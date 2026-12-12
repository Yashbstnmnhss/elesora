package com.agsl.elesora.substance.element;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.jetbrains.annotations.NotNull;

public final class ElementTableSavedData extends SavedData {
    private static final String NAME = "elesora_element_table";

    private final ElementTable table;

    private ElementTableSavedData(ElementTable table) {
        this.table = table;
    }

    public ElementTable table() {
        return table;
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider provider) {
        ElementTable.CODEC.encodeStart(NbtOps.INSTANCE, table).result()
                .ifPresent(value -> tag.put("table", value));
        return tag;
    }

    public static ElementTableSavedData getOrCreate(ServerLevel level, ElementTable generated) {
        SavedData.Factory<ElementTableSavedData> factory = new SavedData.Factory<>(
                () -> new ElementTableSavedData(generated),
                (tag, provider) -> new ElementTableSavedData(
                        ElementTable.CODEC.parse(NbtOps.INSTANCE, tag.get("table")).result().orElse(generated)),
                DataFixTypes.LEVEL
        );
        DimensionDataStorage storage = level.getDataStorage();
        ElementTableSavedData data = storage.computeIfAbsent(factory, NAME);
        data.setDirty();
        return data;
    }
}
