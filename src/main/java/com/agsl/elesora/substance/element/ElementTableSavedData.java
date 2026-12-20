package com.agsl.elesora.substance.element;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Files;

public final class ElementTableSavedData extends SavedData {
    private static final String NAME = "elesora_element_table";

    private final ElementTable table;

    private ElementTableSavedData(ElementTable table) {
        this.table = table;
    }

    public static ElementTableSavedData getOrCreate(ServerLevel level, ElementTable generated) {
        var folder = DimensionType.getStorageFolder(level.dimension(), level.getServer().getWorldPath(LevelResource.ROOT));
        var path = folder.resolve("data").resolve(NAME + ".dat");
        SavedData.Factory<ElementTableSavedData> factory = new SavedData.Factory<>(
                () -> {
                    if (!Files.notExists(path)) {
                        throw new IllegalStateException("Refusing to overwrite unreadable element table " + path);
                    }
                    if (!valid(generated)) {
                        throw new IllegalArgumentException("Invalid generated element table");
                    }
                    return new ElementTableSavedData(generated);
                },
                (tag, provider) -> new ElementTableSavedData(
                        ElementTable.CODEC.parse(NbtOps.INSTANCE, tag.get("table")).result()
                                .filter(ElementTableSavedData::valid)
                                .orElseThrow(() -> new IllegalArgumentException("Invalid saved element table " + path))),
                DataFixTypes.LEVEL
        );
        DimensionDataStorage storage = level.getDataStorage();
        ElementTableSavedData data = storage.computeIfAbsent(factory, NAME);
        data.setDirty();
        return data;
    }

    public ElementTable table() {
        return table;
    }

    private static boolean valid(ElementTable table) {
        if (table == null || table.elements() == null || table.elements().isEmpty()
                || table.elements().size() > 4096) {
            return false;
        }
        for (int i = 0; i < table.elements().size(); i++) {
            Element element = table.elements().get(i);
            if (element == null || element.index() != i || element.key() == null || element.key().isBlank()
                    || element.symbol() == null || element.symbol().isBlank()
                    || !Double.isFinite(element.affinity()) || !Double.isFinite(element.cohesion())
                    || !Double.isFinite(element.reactivity()) || !Double.isFinite(element.energy())
                    || !Double.isFinite(element.abundance())) {
                return false;
            }
        }
        return true;
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider provider) {
        ElementTable.CODEC.encodeStart(NbtOps.INSTANCE, table).result()
                .ifPresent(value -> tag.put("table", value));
        return tag;
    }
}
