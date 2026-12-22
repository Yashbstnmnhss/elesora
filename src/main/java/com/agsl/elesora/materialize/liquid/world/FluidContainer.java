package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.substance.element.ElementTable;

public record FluidContainer(double capacity, FluidContent content) {
    public FluidContainer {
        if (!Double.isFinite(capacity) || capacity < 0.0) {
            throw new IllegalArgumentException("Container capacity must be finite and non-negative");
        }
        content = content == null ? FluidContent.EMPTY : content;
    }

    public double volume(ElementTable table) {
        return VolumeModel.volume(table, content);
    }

    public double free(ElementTable table) {
        return Math.max(0.0, capacity - volume(table));
    }

    public Fill fill(ElementTable table, FluidContent incoming) {
        FluidContent base = content == null ? FluidContent.EMPTY : content;
        if (incoming == null || incoming.empty() || capacity <= 0.0) {
            return new Fill(this, FluidContent.EMPTY, incoming == null ? FluidContent.EMPTY : incoming);
        }
        double free = Math.max(0.0, capacity - VolumeModel.volume(table, base));
        if (free <= 1.0e-12) {
            return new Fill(this, FluidContent.EMPTY, incoming);
        }
        LiquidTransfer.Split split = LiquidTransfer.split(table, incoming, free);
        FluidContent credited = LiquidTransfer.credit(table, base, split.portion(), capacity);
        if (credited == null) {
            return new Fill(this, FluidContent.EMPTY, incoming);
        }
        return new Fill(new FluidContainer(capacity, credited), split.portion(), split.remaining());
    }

    public Pour pour(ElementTable table, double requestedVolume) {
        FluidContent base = content == null ? FluidContent.EMPTY : content;
        if (base.empty() || !Double.isFinite(requestedVolume) || requestedVolume <= 0.0) {
            return new Pour(this, FluidContent.EMPTY);
        }
        LiquidTransfer.Split split = LiquidTransfer.split(table, base, requestedVolume);
        return new Pour(new FluidContainer(capacity, split.remaining()), split.portion());
    }

    public record Fill(FluidContainer container, FluidContent accepted, FluidContent remaining) {
        public Fill {
            container = container == null ? new FluidContainer(0.0, FluidContent.EMPTY) : container;
            accepted = accepted == null ? FluidContent.EMPTY : accepted;
            remaining = remaining == null ? FluidContent.EMPTY : remaining;
        }
    }

    public record Pour(FluidContainer container, FluidContent withdrawn) {
        public Pour {
            container = container == null ? new FluidContainer(0.0, FluidContent.EMPTY) : container;
            withdrawn = withdrawn == null ? FluidContent.EMPTY : withdrawn;
        }
    }
}
