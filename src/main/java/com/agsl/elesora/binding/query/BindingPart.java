package com.agsl.elesora.binding.query;

import com.agsl.elesora.binding.BindingIdentity;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import io.netty.buffer.ByteBuf;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public record BindingPart(String role, String source, int count, Optional<BindingIdentity> identity,
                          boolean witness, int denominator, Optional<String> phase, Optional<String> structure) {
    public BindingPart(String role, String source, int count, Optional<BindingIdentity> identity, boolean witness, int denominator) {
        this(role, source, count, identity, witness, denominator, Optional.empty(), Optional.empty());
    }
    public BindingPart(String role, String source, int count, Optional<BindingIdentity> identity, boolean witness) {
        this(role, source, count, identity, witness, 1);
    }
    public static final Codec<BindingPart> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("role").forGetter(BindingPart::role),
            Codec.STRING.fieldOf("source").forGetter(BindingPart::source),
            Codec.intRange(1, Integer.MAX_VALUE).fieldOf("count").forGetter(BindingPart::count),
            BindingIdentity.CODEC.optionalFieldOf("identity").forGetter(BindingPart::identity),
            Codec.BOOL.fieldOf("witness").forGetter(BindingPart::witness),
            Codec.intRange(1, 64).optionalFieldOf("denominator", 1).forGetter(BindingPart::denominator),
            Codec.STRING.optionalFieldOf("phase").forGetter(BindingPart::phase),
            Codec.STRING.optionalFieldOf("structure").forGetter(BindingPart::structure)
    ).apply(instance, BindingPart::new));
    public static final Codec<List<BindingPart>> LIST_CODEC = CODEC.listOf();
    public static final StreamCodec<ByteBuf, List<BindingPart>> STREAM_CODEC = ByteBufCodecs.fromCodec(LIST_CODEC);

    public BindingPart {
        Objects.requireNonNull(role);
        Objects.requireNonNull(source);
        Objects.requireNonNull(identity);
        Objects.requireNonNull(phase);
        Objects.requireNonNull(structure);
        if (role.isBlank() || source.isBlank() || count <= 0 || denominator < 1 || denominator > 64) {
            throw new IllegalArgumentException("Invalid binding part");
        }
    }
}
