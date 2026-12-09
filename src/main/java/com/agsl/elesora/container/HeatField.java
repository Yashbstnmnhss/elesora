package com.agsl.elesora.container;

import java.util.ArrayList;
import java.util.List;

public final class HeatField {
    private final List<HeatSource> sources = new ArrayList<>();

    public void clear() {
        sources.clear();
    }

    public void add(HeatSource source) {
        sources.add(source);
    }

    public int size() {
        return sources.size();
    }

    public double temperatureAt(double ambient, double x, double y, double z) {
        double total = ambient;
        for (HeatSource source : sources) {
            total += source.contributionAt(x, y, z);
        }
        return Math.round(total * 100.0) / 100.0;
    }

    public double dominantSourceAt(double x, double y, double z) {
        double best = 0.0;
        for (HeatSource source : sources) {
            best = Math.max(best, source.contributionAt(x, y, z));
        }
        return Math.round(best * 100.0) / 100.0;
    }
}
