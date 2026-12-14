package com.agsl.elesora.presentation.text;

import java.util.List;

public record LiquidLayerChips(List<Chip> chips) implements SegmentBar {
    public LiquidLayerChips {
        chips = List.copyOf(chips);
    }

    public boolean layered() {
        return chips.size() >= 2;
    }

    @Override
    public List<Segment> segments() {
        return chips.stream()
                .map(chip -> new Segment(chip.color(), chip.fraction(), chip.label(), true))
                .toList();
    }

    public record Chip(int color, double fraction, String label) {
    }
}
