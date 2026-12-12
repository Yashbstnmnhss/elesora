package com.agsl.elesora.presentation.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;

import org.jetbrains.annotations.NotNull;

import com.agsl.elesora.content.GasParticleOptions;

public final class GasParticle extends TextureSheetParticle {
    private GasParticle(ClientLevel level, double x, double y, double z,
                        double vx, double vy, double vz, GasParticleOptions options, SpriteSet sprites) {
        super(level, x, y, z, vx, vy, vz);
        setColor(options.red(), options.green(), options.blue());
        setAlpha(options.alpha());
        this.xd = options.driftX();
        this.yd = options.driftY();
        this.zd = options.driftZ();
        this.quadSize = Math.max(0.1F, options.scale()) * (0.7F + random.nextFloat() * 0.6F);
        this.lifetime = 40 + random.nextInt(40);
        this.gravity = 0.0F;
        this.friction = 0.96F;
        pickSprite(sprites);
    }

    @Override
    public @NotNull ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public static final class Provider implements ParticleProvider<GasParticleOptions> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public GasParticle createParticle(@NotNull GasParticleOptions options, @NotNull ClientLevel level,
                                          double x, double y, double z,
                                          double vx, double vy, double vz) {
            return new GasParticle(level, x, y, z, vx, vy, vz, options, sprites);
        }
    }
}
