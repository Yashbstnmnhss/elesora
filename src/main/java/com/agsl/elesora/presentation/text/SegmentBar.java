package com.agsl.elesora.presentation.text;

import net.minecraft.world.inventory.tooltip.TooltipComponent;

import java.util.List;

public interface SegmentBar extends TooltipComponent {
    List<Segment> segments();

    record Segment(int color, double fraction, String label, boolean known) {
    }
}
