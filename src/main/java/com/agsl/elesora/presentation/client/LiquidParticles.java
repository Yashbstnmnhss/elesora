package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.LiquidProbe;
import com.agsl.elesora.materialize.liquid.LiquidProperties;
import com.agsl.elesora.materialize.liquid.SubstanceLiquidBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Vector3f;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class LiquidParticles {
    private static final int PROBES = 16;
    private static final AtomicBoolean REPORTED =
            new AtomicBoolean();

    private LiquidParticles() {
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null || level.getGameTime() % 4L != 0L) {
            return;
        }
        RandomSource random = level.random;
        BlockPos origin = minecraft.player.blockPosition();
        for (int probe = 0; probe < PROBES; probe++) {
            BlockPos pos = probe < 4
                    ? origin.below().offset(probe % 2, 0, probe / 2)
                    : origin.offset(random.nextInt(17) - 8, random.nextInt(9) - 3,
                    random.nextInt(17) - 8);
            if (!(level.getBlockState(pos).getBlock() instanceof SubstanceLiquidBlock)) {
                continue;
            }
            if (!level.getBlockState(pos.above()).isAir()) {
                continue;
            }
            LiquidProperties properties = LiquidProbe.properties(level, pos);
            FluidRules.Effect effect = FluidRules.get().effect(properties);
            if (effect == null || random.nextDouble() > effect.rate()) {
                continue;
            }
            ParticleOptions particle = particle(effect, properties);
            if (particle == null) {
                continue;
            }
            if (REPORTED.compareAndSet(false, true)) {
                Elesora.LOGGER.info("liquid particles: {} at {} tint=#{}", effect.particle(),
                        pos.toShortString(),
                        String.format(Locale.ROOT, "%06X", properties.tint()));
            }
            level.addParticle(particle, pos.getX() + random.nextDouble(),
                    pos.getY() + 0.9 + random.nextDouble() * 0.1,
                    pos.getZ() + random.nextDouble(), 0.0, 0.02, 0.0);
        }
    }

    static ParticleOptions particle(FluidRules.Effect effect, LiquidProperties properties) {
        ResourceLocation id = ResourceLocation.tryParse(effect.particle());
        if (id == null) {
            return null;
        }
        var type = BuiltInRegistries.PARTICLE_TYPE.getOptional(id).orElse(null);
        if (type instanceof SimpleParticleType simple) {
            return simple;
        }
        if (effect.tinted() && id.equals(ResourceLocation.withDefaultNamespace("dust"))) {
            int tint = properties.tint();
            float red = ((tint >> 16) & 0xFF) / 255.0F;
            float green = ((tint >> 8) & 0xFF) / 255.0F;
            float blue = (tint & 0xFF) / 255.0F;
            return new DustParticleOptions(new Vector3f(red, green, blue), 1.0F);
        }
        return null;
    }
}
