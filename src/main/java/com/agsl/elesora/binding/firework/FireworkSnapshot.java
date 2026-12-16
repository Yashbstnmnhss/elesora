package com.agsl.elesora.binding.firework;

import net.minecraft.resources.ResourceLocation;

import java.util.List;

public record FireworkSnapshot(
        ResourceLocation id,
        String shape,
        Params params,
        long seed,
        int rays,
        int layers,
        int colors,
        int flight,
        boolean trail,
        boolean twinkle,
        List<Integer> tint
) {
    public record Params(double symmetry, double energy, double cohesion, int colors) {
    }

    public FireworkSnapshot {
        tint = List.copyOf(tint);
    }
}
