package com.agsl.elesora.binding.firework;

public record FireworkBudget(int rayLayerBudget, int maxLayers, int maxColors) {
    public static final FireworkBudget DEFAULT = new FireworkBudget(64, 3, 8);

    public static FireworkBudget of(int rayLayerBudget, int maxLayers, int maxColors) {
        return new FireworkBudget(Math.max(1, rayLayerBudget), Math.max(1, maxLayers),
                Math.max(1, maxColors));
    }
}
