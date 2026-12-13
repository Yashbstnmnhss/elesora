package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;

import java.util.*;

public record LiquidCell(double volume, Map<CompositionData, Double> moles) {
    public static final LiquidCell EMPTY = new LiquidCell(0.0, Map.of());

    public LiquidCell {
        volume = LiquidVolume.clamp(volume);
        moles = Map.copyOf(moles);
    }

    public static LiquidCell of(CompositionData species, double amount, double volume) {
        if (species == null || species.empty() || amount <= 0.0) {
            return EMPTY;
        }
        return new LiquidCell(volume, Map.of(species, amount));
    }

    public Transfer add(CompositionData species, double amount, double volume, double capacity) {
        if (species == null || species.empty() || amount <= 0.0 || volume <= 0.0) {
            return new Transfer(this, 0.0, Map.of());
        }
        double free = Math.max(0.0, capacity - this.volume);
        double acceptedVolume = Math.min(volume, free);
        double ratio = acceptedVolume / volume;
        double acceptedMoles = amount * ratio;
        double rejectedVolume = volume - acceptedVolume;
        Map<CompositionData, Double> rejected = rejectedVolume <= 0.0
                ? Map.of()
                : Map.of(species, amount - acceptedMoles);
        if (acceptedVolume <= 0.0) {
            return new Transfer(this, rejectedVolume, rejected);
        }
        Map<CompositionData, Double> merged = new LinkedHashMap<>(moles);
        merged.merge(species, acceptedMoles, Double::sum);
        return new Transfer(new LiquidCell(this.volume + acceptedVolume, merged),
                rejectedVolume, rejected);
    }

    public LiquidCell remove(double volume) {
        double taken = Math.min(Math.max(0.0, volume), this.volume);
        if (taken <= 0.0 || this.volume <= 0.0) {
            return this;
        }
        double keep = 1.0 - taken / this.volume;
        Map<CompositionData, Double> remaining = new LinkedHashMap<>();
        for (Map.Entry<CompositionData, Double> entry : moles.entrySet()) {
            double amount = entry.getValue() * keep;
            if (amount > 1.0e-9) {
                remaining.put(entry.getKey(), amount);
            }
        }
        return new LiquidCell(this.volume - taken, remaining);
    }

    public LiquidCell remove(CompositionData species, double amount) {
        Double current = moles.get(species);
        if (current == null || amount <= 0.0) {
            return this;
        }
        double taken = Math.min(amount, current);
        double total = totalMoles();
        Map<CompositionData, Double> remaining = new LinkedHashMap<>(moles);
        if (current - taken <= 1.0e-9) {
            remaining.remove(species);
        } else {
            remaining.put(species, current - taken);
        }
        double volumeShare = total <= 0.0 ? 0.0 : taken / total;
        return new LiquidCell(this.volume * (1.0 - volumeShare), remaining);
    }

    public double totalMoles() {
        double total = 0.0;
        for (double amount : moles.values()) {
            total += amount;
        }
        return total;
    }

    public boolean empty() {
        return volume <= 0.0 || moles.isEmpty();
    }

    public Map<CompositionData, Double> fractions() {
        double total = totalMoles();
        Map<CompositionData, Double> fractions = new LinkedHashMap<>();
        if (total <= 0.0) {
            return Map.of();
        }
        for (Map.Entry<CompositionData, Double> entry : moles.entrySet()) {
            fractions.put(entry.getKey(), entry.getValue() / total);
        }
        return Map.copyOf(fractions);
    }

    public List<ElementCount> mixture() {
        Map<Integer, Double> totals = new TreeMap<>();
        for (Map.Entry<CompositionData, Double> entry : moles.entrySet()) {
            for (ElementCount count : entry.getKey().counts()) {
                totals.merge(count.elementIndex(), count.count() * entry.getValue(),
                        Double::sum);
            }
        }
        List<ElementCount> merged = new ArrayList<>(totals.size());
        for (Map.Entry<Integer, Double> entry : totals.entrySet()) {
            int atoms = (int) Math.round(entry.getValue());
            if (atoms > 0) {
                merged.add(new ElementCount(entry.getKey(), atoms));
            }
        }
        return List.copyOf(merged);
    }

    public record Transfer(LiquidCell cell, double rejectedVolume,
                           Map<CompositionData, Double> rejectedMoles) {
    }
}
