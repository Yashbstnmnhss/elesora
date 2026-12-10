package com.agsl.elesora.container;

import java.util.LinkedHashMap;
import java.util.Map;

public final class ThermoSystem {
    private Boundary boundary;
    private ThermalBoundary thermal;
    private double temperature;
    private double pressure;
    private final int volume;
    private final Map<String, Integer> contents = new LinkedHashMap<>();

    public ThermoSystem(Boundary boundary, double temperature, double pressure, int volume) {
        this(boundary, ThermalBoundary.CONDUCTIVE, temperature, pressure, volume);
    }

    public ThermoSystem(Boundary boundary, ThermalBoundary thermal,
                        double temperature, double pressure, int volume) {
        this.boundary = boundary;
        this.thermal = thermal;
        this.temperature = temperature;
        this.pressure = pressure;
        this.volume = volume;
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
        return pressure;
    }

    public int volume() {
        return volume;
    }

    public Map<String, Integer> contents() {
        return Map.copyOf(contents);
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

    public void setPressure(double newPressure) {
        pressure = newPressure;
    }

    public void relaxTowards(Ambient ambient, double coolingRate) {
        double rate = thermal == ThermalBoundary.INSULATING
                ? Math.max(0.0, Math.min(1.0, coolingRate)) * 0.15
                : Math.max(0.0, Math.min(1.0, coolingRate));
        temperature = temperature + (ambient.temperature() - temperature) * rate;
        if (boundary != Boundary.SEALED) {
            pressure = ambient.pressure();
        }
    }

    public void recomputeSealedPressure(double gasConstant) {
        if (boundary != Boundary.SEALED || volume <= 0) {
            return;
        }
        pressure = total() * gasConstant * temperature / volume;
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
