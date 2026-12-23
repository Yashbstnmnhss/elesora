package com.agsl.elesora.materialize;

import com.agsl.elesora.materialize.liquid.ContentField;
import com.agsl.elesora.materialize.liquid.ReservoirHeat;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;

public final class LegacyLiquidStorage extends SavedData {
    private static final String NAME = "elesora_legacy_liquid";
    private final ContentField field;
    private final ReservoirHeat reservoirs;

    private LegacyLiquidStorage(ContentField field, ReservoirHeat reservoirs) {
        this.field = field;
        this.reservoirs = reservoirs;
        field.attach(this);
        reservoirs.attach(this);
    }

    public static LegacyLiquidStorage get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new Factory<>(LegacyLiquidStorage::new, LegacyLiquidStorage::load), NAME);
    }

    private LegacyLiquidStorage() {
        this(new ContentField(), new ReservoirHeat());
    }

    public ContentField field() {
        return field;
    }

    public ReservoirHeat reservoirs() {
        return reservoirs;
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        tag.put("field", field.save(new CompoundTag(), registries));
        tag.put("reservoirs", reservoirs.save(new CompoundTag(), registries));
        return tag;
    }

    static LegacyLiquidStorage load(CompoundTag tag, HolderLookup.Provider registries) {
        return new LegacyLiquidStorage(
                ContentField.load(tag.getCompound("field"), registries),
                ReservoirHeat.load(tag.getCompound("reservoirs"), registries));
    }
}
