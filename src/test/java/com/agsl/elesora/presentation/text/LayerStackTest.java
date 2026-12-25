package com.agsl.elesora.presentation.text;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LayerStackTest {
    @Test
    void rendersBottomFirstLayersFromBottomToTop() {
        var segments = List.of(new SegmentBar.Segment(0x112233, 0.25, "bottom", true),
                new SegmentBar.Segment(0x445566, 0.75, "top", true));
        assertEquals(List.of(new LayerStack.Band(15, 20, 0x112233, true),
                new LayerStack.Band(0, 15, 0x445566, true)), LayerStack.bands(segments, 20));
    }

    @Test
    void ignoresInvalidFractionsAndClipsOverfullStack() {
        var segments = List.of(new SegmentBar.Segment(1, Double.NaN, "invalid", true),
                new SegmentBar.Segment(2, 0.6, "bottom", true),
                new SegmentBar.Segment(3, 0.8, "top", false));
        assertEquals(List.of(new LayerStack.Band(4, 10, 2, true),
                new LayerStack.Band(0, 4, 3, false)), LayerStack.bands(segments, 10));
        assertTrue(LayerStack.bands(segments, 0).isEmpty());
    }
}
