package com.agsl.elesora.presentation.text;

import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;

import java.util.ArrayList;
import java.util.List;

public final class FireworkPalettes {
    private FireworkPalettes() {
    }

    public static List<FireworkPalette> of(Fireworks rocket, FireworkExplosion star, int limit) {
        List<FireworkExplosion> explosions = rocket != null ? rocket.explosions()
                : star != null ? List.of(star) : List.of();
        List<FireworkPalette> result = new ArrayList<>();
        for (int i = 0; i < Math.min(Math.max(0, limit), explosions.size()); i++) {
            FireworkExplosion explosion = explosions.get(i);
            if (explosion.colors().isEmpty() && explosion.fadeColors().isEmpty()) {
                continue;
            }
            result.add(new FireworkPalette(i + 1, explosion.colors().intStream().limit(32).boxed().toList(),
                    explosion.fadeColors().intStream().limit(32).boxed().toList(),
                    explosion.colors().size(), explosion.fadeColors().size()));
        }
        return List.copyOf(result);
    }
}
