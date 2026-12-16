package com.agsl.elesora.discovery;

import java.util.List;

public record Identification(List<MotifLabel> labels) {
    public Identification {
        labels = List.copyOf(labels);
    }

    public static Identification empty() {
        return new Identification(List.of());
    }

    public boolean isEmpty() {
        return labels.isEmpty();
    }

    public boolean has(String labelId) {
        for (MotifLabel label : labels) {
            if (label.id().equals(labelId)) {
                return true;
            }
        }
        return false;
    }
}
