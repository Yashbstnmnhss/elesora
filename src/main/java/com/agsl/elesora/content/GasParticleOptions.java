package com.agsl.elesora.content;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import org.jetbrains.annotations.NotNull;

public record GasParticleOptions(float red, float green, float blue, float alpha, float scale,
                                 float driftX, float driftY, float driftZ)
        implements ParticleOptions {
    public static final MapCodec<GasParticleOptions> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(
                    Codec.FLOAT.fieldOf("r").forGetter(GasParticleOptions::red),
                    Codec.FLOAT.fieldOf("g").forGetter(GasParticleOptions::green),
                    Codec.FLOAT.fieldOf("b").forGetter(GasParticleOptions::blue),
                    Codec.FLOAT.fieldOf("a").forGetter(GasParticleOptions::alpha),
                    Codec.FLOAT.fieldOf("s").forGetter(GasParticleOptions::scale),
                    Codec.FLOAT.optionalFieldOf("vx", 0.0F).forGetter(GasParticleOptions::driftX),
                    Codec.FLOAT.optionalFieldOf("vy", 0.0F).forGetter(GasParticleOptions::driftY),
                    Codec.FLOAT.optionalFieldOf("vz", 0.0F).forGetter(GasParticleOptions::driftZ)
            ).apply(instance, GasParticleOptions::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, GasParticleOptions> STREAM_CODEC =
            StreamCodec.of((buffer, value) -> {
                buffer.writeFloat(value.red());
                buffer.writeFloat(value.green());
                buffer.writeFloat(value.blue());
                buffer.writeFloat(value.alpha());
                buffer.writeFloat(value.scale());
                buffer.writeFloat(value.driftX());
                buffer.writeFloat(value.driftY());
                buffer.writeFloat(value.driftZ());
            }, buffer -> new GasParticleOptions(buffer.readFloat(), buffer.readFloat(),
                    buffer.readFloat(), buffer.readFloat(), buffer.readFloat(),
                    buffer.readFloat(), buffer.readFloat(), buffer.readFloat()));

    @Override
    public @NotNull ParticleType<?> getType() {
        return GasParticles.GAS.get();
    }
}
