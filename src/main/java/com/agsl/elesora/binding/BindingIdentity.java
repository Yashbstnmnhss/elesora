package com.agsl.elesora.binding;

import com.agsl.elesora.binding.trait.TraitSet;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.Objects;

public record BindingIdentity(
        SpeciesIdentity species,
        TraitSet traits) {
    public BindingIdentity {
        Objects.requireNonNull(species);
        Objects.requireNonNull(traits);
    }

    public static final Codec<BindingIdentity> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ElementCount.CODEC.listOf()
                    .fieldOf("counts")
                    .forGetter(id -> id.species().counts()),
            Codec.LONG.optionalFieldOf("structure_hash")
                    .forGetter(id -> id.species().structureHash()),
            TraitSet.CODEC.fieldOf("traits")
                    .forGetter(BindingIdentity::traits))
            .apply(instance, (counts, hash, traits) -> new BindingIdentity(
                    new SpeciesIdentity(counts, hash), traits)));
    public static final StreamCodec<FriendlyByteBuf, BindingIdentity> STREAM_CODEC = StreamCodec.of(
            (buf, identity) -> {
                SpeciesIdentity.STREAM_CODEC.encode(
                        buf, identity.species());
                TraitSet.STREAM_CODEC.encode(
                        buf, identity.traits());
            },
            buf -> new BindingIdentity(
                    SpeciesIdentity.STREAM_CODEC.decode(buf),
                    TraitSet.STREAM_CODEC.decode(buf)));

    public BindingIdentity(SpeciesIdentity species) {
        this(species, TraitSet.EMPTY);
    }

    public boolean sameSpecies(BindingIdentity other) {
        return species.equals(other.species);
    }

    public String key() {
        return traits.values().isEmpty()
                ? species.key()
                : species.key() + "|traits:" + traits.key();
    }
}