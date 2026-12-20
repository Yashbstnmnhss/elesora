package com.agsl.elesora.substance.element;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.math.BigDecimal;

public record ElementMassModel(double base, double cohesionFactor, double coreFactor) {
    public static final ElementMassModel DEFAULT = new ElementMassModel(10.0, 2.0, 0.01);
    public static final Codec<ElementMassModel> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.optionalFieldOf("base", DEFAULT.base()).forGetter(ElementMassModel::base),
            Codec.DOUBLE.optionalFieldOf("cohesion_factor", DEFAULT.cohesionFactor()).forGetter(ElementMassModel::cohesionFactor),
            Codec.DOUBLE.optionalFieldOf("core_factor", DEFAULT.coreFactor()).forGetter(ElementMassModel::coreFactor)
    ).apply(instance, ElementMassModel::new));

    public ElementMassModel {
        if (!Double.isFinite(base) || base <= 0 || !Double.isFinite(cohesionFactor)
                || cohesionFactor < 0 || !Double.isFinite(coreFactor) || coreFactor < 0) {
            throw new IllegalArgumentException("Invalid element mass parameters");
        }
    }

    public BigDecimal mass(Element element, int coreCount) {
        if (element == null || !Double.isFinite(base) || !Double.isFinite(cohesionFactor)
                || !Double.isFinite(coreFactor) || !Double.isFinite(element.cohesion())) {
            throw new IllegalArgumentException("Invalid element mass model");
        }
        BigDecimal value = BigDecimal.valueOf(base).add(BigDecimal.valueOf(cohesionFactor)
                .multiply(BigDecimal.valueOf(element.cohesion())));
        if (coreCount > 0) {
            value = value.multiply(BigDecimal.ONE.add(BigDecimal.valueOf(coreFactor)
                    .multiply(BigDecimal.valueOf(coreCount))));
        }
        if (value.signum() <= 0) {
            throw new IllegalArgumentException("Nonpositive element mass");
        }
        return value.stripTrailingZeros();
    }
}
