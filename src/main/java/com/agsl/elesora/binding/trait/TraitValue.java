package com.agsl.elesora.binding.trait;

import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Objects;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;

public sealed interface TraitValue {
    String key();

    Codec<TraitValue> CODEC = Codec.STRING.<TraitValue>partialDispatch(
            "type",
            value -> DataResult.success(switch (value) {
                case Symbol s -> "symbol";
                case Scalar s -> "scalar";
                case Vector v -> "vector";
            }),
            type -> switch (type) {
                case "symbol" -> DataResult.success(Symbol.CODEC);
                case "scalar" -> DataResult.success(Scalar.CODEC);
                case "vector" -> DataResult.success(Vector.CODEC);
                default -> DataResult.error(() -> "Unknown trait type: " + type);
            });

    record Symbol(ResourceLocation value) implements TraitValue {
        public Symbol {
            Objects.requireNonNull(value);
        }

        public static final MapCodec<Symbol> CODEC = ResourceLocation.CODEC.fieldOf("value")
                .xmap(Symbol::new, Symbol::value);

        public String key() {
            return "s:" + value;
        }
    }

    record Scalar(double value) implements TraitValue {
        public Scalar {
            value = finite(value);
        }

        public static final MapCodec<Scalar> CODEC = Codec.DOUBLE
                .validate(v -> Double.isFinite(v) ? DataResult.success(v) : DataResult.error(() -> "Non-finite scalar"))
                .fieldOf("value").xmap(Scalar::new, Scalar::value);

        public String key() {
            return "n:" + Double.toHexString(value);
        }
    }

    record Vector(List<Double> values) implements TraitValue {
        public Vector {
            values = values.stream().map(TraitValue::finite).toList();
            if (values.isEmpty()) {
                throw new IllegalArgumentException("Empty vector");
            }
        }

        public static final MapCodec<Vector> CODEC = Codec.DOUBLE.listOf()
                .validate(v -> !v.isEmpty() && v.stream().allMatch(Double::isFinite)
                        ? DataResult.success(v)
                        : DataResult.error(() -> "Invalid vector"))
                .fieldOf("value").xmap(Vector::new, Vector::values);

        public String key() {
            return "v:" + values.stream()
                    .map(Double::toHexString)
                    .toList();
        }
    }

    private static double finite(double value) {
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException("Non-finite trait");
        }
        return value == 0.0 ? 0.0 : value;
    }
}