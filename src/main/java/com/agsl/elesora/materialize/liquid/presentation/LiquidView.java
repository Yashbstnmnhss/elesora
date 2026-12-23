package com.agsl.elesora.materialize.liquid.presentation;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;

public record LiquidView(List<Cell> cells) {
    public static final Codec<LiquidView> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Cell.CODEC.listOf().optionalFieldOf("cells", List.of()).forGetter(LiquidView::cells)
    ).apply(instance, LiquidView::new));

    public LiquidView {
        cells = List.copyOf(cells == null ? List.of() : cells);
    }

    public static LiquidView empty() {
        return new LiquidView(List.of());
    }

    public record Layer(double volume, int tint) {
        public static final Codec<Layer> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.fieldOf("volume").forGetter(Layer::volume),
                Codec.INT.fieldOf("tint").forGetter(Layer::tint)
        ).apply(instance, Layer::new));

        public Layer {
            volume = Math.max(0.0, Double.isFinite(volume) ? volume : 0.0);
        }
    }

    public record Cell(long packedPos, double volume, double fraction, int vanillaLevel,
                       boolean source, boolean aqueous, boolean hot, double waterLikeFraction,
                       double temperature, int phaseCount, int tint, List<Layer> layers) {
        public static final Codec<Cell> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.LONG.fieldOf("pos").forGetter(Cell::packedPos),
                Codec.DOUBLE.fieldOf("volume").forGetter(Cell::volume),
                Codec.DOUBLE.fieldOf("fraction").forGetter(Cell::fraction),
                Codec.INT.fieldOf("vanilla_level").forGetter(Cell::vanillaLevel),
                Codec.BOOL.fieldOf("source").forGetter(Cell::source),
                Codec.BOOL.fieldOf("aqueous").forGetter(Cell::aqueous),
                Codec.BOOL.fieldOf("hot").forGetter(Cell::hot),
                Codec.DOUBLE.fieldOf("water_like_fraction").forGetter(Cell::waterLikeFraction),
                Codec.DOUBLE.fieldOf("temperature").forGetter(Cell::temperature),
                Codec.INT.fieldOf("phase_count").forGetter(Cell::phaseCount),
                Codec.INT.fieldOf("tint").forGetter(Cell::tint),
                Layer.CODEC.listOf().optionalFieldOf("layers", List.of()).forGetter(Cell::layers)
        ).apply(instance, Cell::new));

        public Cell {
            layers = List.copyOf(layers == null ? List.of() : layers);
        }

        public Cell(long packedPos, double volume, double fraction, int vanillaLevel,
                    boolean source, boolean aqueous, boolean hot, double waterLikeFraction,
                    double temperature, int phaseCount, int tint) {
            this(packedPos, volume, fraction, vanillaLevel, source, aqueous, hot,
                    waterLikeFraction, temperature, phaseCount, tint, List.of());
        }
    }
}
