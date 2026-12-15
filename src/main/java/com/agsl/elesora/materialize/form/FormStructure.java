package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.StructureKind;
import com.mojang.serialization.Codec;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.Locale;

public record FormStructure(StructureKind kind) {
    public static final Codec<FormStructure> CODEC = Codec.STRING.xmap(
            value -> new FormStructure(StructureKind.valueOf(value.toUpperCase(Locale.ROOT))),
            value -> value.kind().name().toLowerCase(Locale.ROOT));

    public static final StreamCodec<FriendlyByteBuf, FormStructure> STREAM_CODEC = StreamCodec.of(
            (buf, value) -> buf.writeVarInt(value.kind().ordinal()),
            buf -> new FormStructure(StructureKind.values()[buf.readVarInt()]));
}
