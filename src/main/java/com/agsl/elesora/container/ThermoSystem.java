package com.agsl.elesora.container;

import com.agsl.elesora.thermo.ThermoHolder;

import java.util.LinkedHashMap;
import java.util.Map;

public final class ThermoSystem implements ReactionEnvironment {
    private final int volume;
    private final double gasConstant;
    private final Map<String, Integer> contents = new LinkedHashMap<>();
    private Boundary boundary;
    private ThermalBoundary thermal;
    private double temperature;
    private double ambientPressure;
    private String wallMaterial = "";
    private String catalystSurface = "";
    private double wallHeatCapacity;
    private double wallTemperature = Double.NaN;

    public ThermoSystem(Boundary boundary, double temperature, double pressure, int volume) {
        this(boundary, ThermalBoundary.CONDUCTIVE, temperature, pressure, volume,
                ThermoHolder.get().gasConstant());
    }

    public ThermoSystem(Boundary boundary, ThermalBoundary thermal,
                        double temperature, double pressure, int volume) {
        this(boundary, thermal, temperature, pressure, volume, ThermoHolder.get().gasConstant());
    }

    public ThermoSystem(Boundary boundary, ThermalBoundary thermal, double temperature,
                        double pressure, int volume, double gasConstant) {
        this.boundary = boundary;
        this.thermal = thermal;
        this.temperature = temperature;
        this.ambientPressure = pressure;
        this.volume = volume;
        this.gasConstant = gasConstant;
    }

    public Boundary boundary() {
        return boundary;
    }

    public ThermalBoundary thermal() {
        return thermal;
    }

    public double temperature() {
        return temperature;
    }

    public double pressure() {
        if (boundary == Boundary.SEALED && volume > 0) {
            return total() * gasConstant * temperature / volume;
        }
        return ambientPressure;
    }

    public double volume() {
        return volume;
    }

    public Map<String, Integer> contents() {
        return Map.copyOf(contents);
    }

    public String wallMaterial() {
        return wallMaterial;
    }

    public String catalystSurface() {
        return catalystSurface;
    }

    public double wallHeatCapacity() {
        return wallHeatCapacity;
    }

    public double wallTemperature() {
        return Double.isNaN(wallTemperature) ? temperature : wallTemperature;
    }

    public void setWallState(double heatCapacity, double temperature) {
        wallHeatCapacity = Math.max(0.0, heatCapacity);
        wallTemperature = temperature;
    }

    public double exchangeWithWall(double internalCapacity, double rate) {
        double wall = wallHeatCapacity;
        double inner = Math.max(0.0, internalCapacity);
        if (wall <= 1.0e-9 || inner <= 1.0e-9) {
            return 0.0;
        }
        double wallT = wallTemperature();
        double fraction = Math.max(0.0, Math.min(1.0, rate));
        double equalized = (temperature * inner + wallT * wall) / (inner + wall);
        double nextInner = temperature + (equalized - temperature) * fraction;
        double heat = inner * (nextInner - temperature);
        temperature = nextInner;
        wallTemperature = wallT - heat / wall;
        return heat;
    }

    public void setWallMaterial(String value) {
        wallMaterial = value == null ? "" : value;
    }

    public void setCatalystSurface(String value) {
        catalystSurface = value == null ? "" : value;
    }

    public int total() {
        int sum = 0;
        for (int amount : contents.values()) {
            sum += amount;
        }
        return sum;
    }

    public void add(String compoundKey, int amount) {
        if (amount <= 0) {
            return;
        }
        contents.merge(compoundKey, amount, Integer::sum);
    }

    public int extract(String compoundKey, int amount) {
        int present = contents.getOrDefault(compoundKey, 0);
        int removed = Math.max(0, Math.min(amount, present));
        if (removed == 0) {
            return 0;
        }
        int left = present - removed;
        if (left == 0) {
            contents.remove(compoundKey);
        } else {
            contents.put(compoundKey, left);
        }
        return removed;
    }

    public int vent() {
        if (boundary == Boundary.SEALED) {
            return 0;
        }
        int released = total();
        contents.clear();
        return released;
    }

    public void seal() {
        boundary = Boundary.SEALED;
    }

    public void open() {
        boundary = Boundary.OPEN;
    }

    public void setBoundary(Boundary newBoundary) {
        boundary = newBoundary;
    }

    public void setThermal(ThermalBoundary newThermal) {
        thermal = newThermal;
    }

    public void setTemperature(double newTemperature) {
        temperature = newTemperature;
    }

    public void relaxTowards(Ambient ambient, double coolingRate) {
        double rate = thermal == ThermalBoundary.INSULATING
                ? Math.max(0.0, Math.min(1.0, coolingRate)) * 0.15
                : Math.max(0.0, Math.min(1.0, coolingRate));
        temperature = temperature + (ambient.temperature() - temperature) * rate;
        if (boundary != Boundary.SEALED) {
            ambientPressure = ambient.pressure();
        }
    }

    public double leakRate(Boundary mass, double baseLeak) {
        return switch (mass) {
            case OPEN -> 1.0;
            case SEMI -> baseLeak;
            case SEALED -> 0.0;
        };
    }

    public double concentrationPerBlock(String compoundKey) {
        return volume <= 0 ? 0.0 : contents.getOrDefault(compoundKey, 0) / (double) volume;
    }
}
