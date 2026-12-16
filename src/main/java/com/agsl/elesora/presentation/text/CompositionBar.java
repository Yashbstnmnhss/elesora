package com.agsl.elesora.presentation.text;

import net.minecraft.world.inventory.tooltip.TooltipComponent;

import java.util.List;

public record CompositionBar(List<ElementShare> shares) implements SegmentBar {
    public CompositionBar {
        shares = List.copyOf(shares);
    }

    public boolean unknown() {
        return shares.stream().anyMatch(share -> !share.known());
    }

    @Override
    public List<Segment> segments() {
        return shares.stream()
                .map(share -> new Segment(share.color(), share.fraction(), share.display(),
                        share.known()))
                .toList();
    }
}
