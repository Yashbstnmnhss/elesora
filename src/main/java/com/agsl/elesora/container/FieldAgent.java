package com.agsl.elesora.container;

public record FieldAgent(double x, double y, double z, double amount, double temperature) {
    public FieldAgent moved(double dx, double dy, double dz) {
        return new FieldAgent(x + dx, y + dy, z + dz, amount, temperature);
    }

    public FieldAgent withAmount(double newAmount) {
        return new FieldAgent(x, y, z, newAmount, temperature);
    }

    public FieldAgent withTemperature(double newTemperature) {
        return new FieldAgent(x, y, z, amount, newTemperature);
    }

    public double distanceTo(FieldAgent other) {
        double dx = x - other.x;
        double dy = y - other.y;
        double dz = z - other.z;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
