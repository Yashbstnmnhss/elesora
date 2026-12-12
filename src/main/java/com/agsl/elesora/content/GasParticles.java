package com.agsl.elesora.content;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import com.agsl.elesora.Elesora;
import org.jetbrains.annotations.NotNull;

public final class GasParticles {
    public static final DeferredRegister<ParticleType<?>> TYPES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, Elesora.MODID);

    public static final DeferredHolder<ParticleType<?>, GasParticleType> GAS =
            TYPES.register("gas", GasParticleType::new);

    private GasParticles() {
    }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
    }

    public static final class GasParticleType extends ParticleType<GasParticleOptions> {
        GasParticleType() {
            super(false);
        }

        @Override
        public @NotNull MapCodec<GasParticleOptions> codec() {
            return GasParticleOptions.CODEC;
        }

        @Override
        public @NotNull StreamCodec<? super RegistryFriendlyByteBuf, GasParticleOptions> streamCodec() {
            return GasParticleOptions.STREAM_CODEC;
        }
    }
}
