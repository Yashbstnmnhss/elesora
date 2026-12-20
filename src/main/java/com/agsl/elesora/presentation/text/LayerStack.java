package com.agsl.elesora.presentation.text;

import java.util.ArrayList;
import java.util.List;

public final class LayerStack {
    private LayerStack() {
    }

    public record Band(int top, int bottom, int color, boolean known) {
    }

    public static List<Band> bands(List<SegmentBar.Segment> bottomFirst, int height) {
        if (height <= 0) {
            return List.of();
        }
        var result = new ArrayList<Band>();
        double accumulated = 0.0;
        int bottom = height;
        for (var segment : bottomFirst) {
            double fraction = Double.isFinite(segment.fraction()) ? Math.max(0.0, segment.fraction()) : 0.0;
            accumulated += fraction;
            int top = height - (int) Math.round(Math.min(1.0, accumulated) * height);
            if (top < bottom) {
                result.add(new Band(top, bottom, segment.color(), segment.known()));
                bottom = top;
            }
        }
        return List.copyOf(result);
    }
}
