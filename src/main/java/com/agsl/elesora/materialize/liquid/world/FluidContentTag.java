package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.materialize.liquid.core.FluidContent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;

final class FluidContentTag {
    private FluidContentTag() {
    }

    static CompoundTag write(FluidContent content) {
        Tag encoded = FluidContent.CODEC.encodeStart(NbtOps.INSTANCE, content == null ? FluidContent.EMPTY : content)
                .getOrThrow(message -> new IllegalArgumentException("Cannot encode fluid content: " + message));
        if (encoded instanceof CompoundTag tag) {
            return tag;
        }
        throw new IllegalArgumentException("Fluid content codec did not produce a compound tag");
    }

    static FluidContent read(CompoundTag tag) {
        if (tag == null || tag.isEmpty()) {
            return FluidContent.EMPTY;
        }
        return FluidContent.CODEC.parse(NbtOps.INSTANCE, tag)
                .getOrThrow(message -> new IllegalArgumentException("Cannot decode fluid content: " + message));
    }
}
