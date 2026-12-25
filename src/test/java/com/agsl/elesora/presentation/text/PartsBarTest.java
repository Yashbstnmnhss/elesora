package com.agsl.elesora.presentation.text;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PartsBarTest {
    @Test
    void partsBecomeEqualSegmentsWithRoleLabels() {
        PartsBar bar = new PartsBar(List.of("head Fe2", "handle C6", "binding O1"));
        List<SegmentBar.Segment> segments = bar.segments();

        assertEquals(3, segments.size());
        assertEquals(1.0, segments.stream().mapToDouble(SegmentBar.Segment::fraction).sum(),
                1.0e-9);
        assertEquals("head", segments.get(0).label());
        assertEquals("handle", segments.get(1).label());
        assertEquals("binding", segments.get(2).label());
        assertTrue(segments.stream().allMatch(SegmentBar.Segment::known));
        assertFalse(segments.get(0).color() == 0);
    }

    @Test
    void emptyPartsProduceNoSegments() {
        assertTrue(new PartsBar(List.of()).segments().isEmpty());
    }
}
