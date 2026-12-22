package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.mojang.serialization.Codec;

public record PartialSolid(FluidContent residual) {
    public static final PartialSolid EMPTY = new PartialSolid(FluidContent.EMPTY);

    public static final Codec<PartialSolid> CODEC = FluidContent.CODEC.xmap(
            PartialSolid::new, PartialSolid::residual);

    public PartialSolid {
        residual = residual == null ? FluidContent.EMPTY : residual;
    }

    public boolean empty() {
        return residual.empty();
    }

    public double totalMoles() {
        return residual.totalMoles();
    }
}
