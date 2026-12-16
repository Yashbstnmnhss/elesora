package com.agsl.elesora.binding.firework;

public record ElementProfile(int valence, double energy, double cohesion) {
    public static final ElementProfile DEFAULT = new ElementProfile(1, 0.5, 0.5);
}
