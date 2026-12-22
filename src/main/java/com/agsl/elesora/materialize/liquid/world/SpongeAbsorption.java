package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.substance.element.ElementTable;

public final class SpongeAbsorption {
    private SpongeAbsorption() {
    }

    public record Plan(FluidContent sourceRemaining, FluidContainer held, FluidContent absorbed) {
        public Plan {
            sourceRemaining = sourceRemaining == null ? FluidContent.EMPTY : sourceRemaining;
            held = held == null ? new FluidContainer(0.0, FluidContent.EMPTY) : held;
            absorbed = absorbed == null ? FluidContent.EMPTY : absorbed;
        }
    }

    public static Plan absorb(ElementTable table, FluidContent source, FluidContainer held,
                              boolean aqueous) {
        FluidContainer container = held == null ? new FluidContainer(0.0, FluidContent.EMPTY) : held;
        FluidContent current = source == null ? FluidContent.EMPTY : source;
        if (!aqueous || current.empty() || container.capacity() <= 0.0) {
            return new Plan(current, container, FluidContent.EMPTY);
        }
        FluidContainer.Fill fill = container.fill(table, current);
        return new Plan(fill.remaining(), fill.container(), fill.accepted());
    }
}
