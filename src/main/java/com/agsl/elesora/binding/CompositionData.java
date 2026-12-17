package com.agsl.elesora.binding;

import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.List;
import java.util.Optional;

public record CompositionData(String formula, SpeciesIdentity identity) {
    public CompositionData(String formula, List<ElementCount> counts) {
        this(formula, new SpeciesIdentity(counts, Optional.empty()));
    }

    public static CompositionData of(Compound compound) {
        return new CompositionData(compound.formula(), SpeciesIdentity.of(compound));
    }

    public List<ElementCount> counts() {
        return identity.counts();
    }

    public static final CompositionData EMPTY = new CompositionData("", List.of());

    public static final Codec<CompositionData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.optionalFieldOf("formula", "").forGetter(CompositionData::formula),
            ElementCount.CODEC.listOf().optionalFieldOf("counts", List.of()).forGetter(CompositionData::counts),
            Codec.LONG.optionalFieldOf("structure_hash").forGetter(value -> value.identity().structureHash())
    ).apply(instance, (formula, counts, hash) -> new CompositionData(formula, new SpeciesIdentity(counts, hash))));

    public static final StreamCodec<FriendlyByteBuf, CompositionData> STREAM_CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeUtf(value.formula(), 64);
                SpeciesIdentity.STREAM_CODEC.encode(buf, value.identity());
            },
            buf -> new CompositionData(buf.readUtf(64), SpeciesIdentity.STREAM_CODEC.decode(buf)));

    public boolean empty() {
        return counts().isEmpty();
    }

    public String displayOrderKey() {
        return formula + "|" + canonicalKey();
    }

    public String canonicalKey() {
        return identity.key();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof CompositionData data && identity.equals(data.identity);
    }

    @Override
    public int hashCode() {
        return identity.hashCode();
    }
}
