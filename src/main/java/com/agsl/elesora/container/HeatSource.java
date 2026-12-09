package com.agsl.elesora.container;

public record HeatSource(double x, double y, double z, double power, double falloff) {
    public double contributionAt(double px, double py, double pz) {
        double dx = px - x;
        double dy = py - y;
        double dz = pz - z;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        return power * Math.exp(-distance / Math.max(0.1, falloff));
    }
}
