package com.agsl.elesora.presentation.text;

import java.util.ArrayList;
import java.util.List;

public record PartsBar(List<String> parts) implements SegmentBar {
    private static final int[] COLORS = {
            0x66B0AF, 0x9D5357, 0xC7A15A, 0x7C8FD1, 0x8FAF66, 0xB07BB0, 0x667C8F, 0xD1835A
    };

    public PartsBar {
        parts = List.copyOf(parts);
    }

    @Override
    public List<Segment> segments() {
        if (parts.isEmpty()) {
            return List.of();
        }
        List<Segment> segments = new ArrayList<>(parts.size());
        double fraction = 1.0 / parts.size();
        for (int index = 0; index < parts.size(); index++) {
            String part = parts.get(index);
            int space = part.indexOf(' ');
            String label = space <= 0 ? part : part.substring(0, space);
            segments.add(new Segment(COLORS[index % COLORS.length], fraction, label, true));
        }
        return segments;
    }
}
