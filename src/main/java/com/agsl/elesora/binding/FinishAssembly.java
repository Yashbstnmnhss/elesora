package com.agsl.elesora.binding;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public record FinishAssembly(CompositionData base, CompositionData finish, List<ResourceLocation> inputs) {
    public static final Codec<FinishAssembly> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            CompositionData.CODEC.fieldOf("base").forGetter(FinishAssembly::base),
            CompositionData.CODEC.fieldOf("finish").forGetter(FinishAssembly::finish),
            ResourceLocation.CODEC.listOf().optionalFieldOf("inputs", List.of()).forGetter(FinishAssembly::inputs)
    ).apply(instance, FinishAssembly::new));

    public static final StreamCodec<FriendlyByteBuf, FinishAssembly> STREAM_CODEC = StreamCodec.of(
            (buf, parts) -> {
                CompositionData.STREAM_CODEC.encode(buf, parts.base());
                CompositionData.STREAM_CODEC.encode(buf, parts.finish());
                buf.writeBoolean(!parts.inputs().isEmpty());
                for (var id : parts.inputs()) {
                    buf.writeResourceLocation(id);
                }
            }, buf -> new FinishAssembly(CompositionData.STREAM_CODEC.decode(buf),
                    CompositionData.STREAM_CODEC.decode(buf),
                    buf.readBoolean() ? List.of(buf.readResourceLocation(), buf.readResourceLocation()) : List.of()));

    public FinishAssembly {
        inputs = List.copyOf(inputs);
        if (!inputs.isEmpty() && (inputs.size() != 2 || inputs.getFirst().equals(inputs.getLast()))) {
            throw new IllegalArgumentException("Invalid assembly inputs");
        }
        if (base.empty() || finish.empty()) {
            throw new IllegalArgumentException("Empty assembly part");
        }
    }

    public List<ElementCount> counts() {
        List<ElementCount> atoms = new ArrayList<>(base.counts());
        atoms.addAll(finish.counts());
        return new SpeciesIdentity(atoms, Optional.empty()).counts();
    }

    static Optional<FinishAssembly> match(List<ResourceLocation> expected, Map<ResourceLocation, CompositionData> actual) {
        if (expected.size() != 2 || actual.size() != 2 || expected.getFirst().equals(expected.getLast())) {
            return Optional.empty();
        }
        var base = actual.get(expected.getFirst());
        var finish = actual.get(expected.getLast());
        if (base == null || finish == null || base.empty() || finish.empty()) {
            return Optional.empty();
        }
        return Optional.of(new FinishAssembly(base, finish, expected));
    }
}
