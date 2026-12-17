package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import net.minecraft.nbt.CompoundTag;

final class LiquidSpeciesTag {
    private LiquidSpeciesTag() {
    }

    static CompoundTag write(CompositionData data) {
        CompoundTag tag = new CompoundTag();
        tag.putString("formula", data.formula());
        data.identity().write(tag);
        return tag;
    }

    static CompositionData read(CompoundTag tag) {
        return new CompositionData(tag.getString("formula"), SpeciesIdentity.read(tag));
    }
}
