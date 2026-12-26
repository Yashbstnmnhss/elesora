package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.IngredientInventory;
import com.agsl.elesora.binding.trait.TraitMath;
import com.agsl.elesora.binding.trait.TraitRuleSpec;
import com.agsl.elesora.binding.trait.TraitSet;
import net.minecraft.resources.ResourceLocation;
import java.util.ArrayList;
import java.util.EnumMap;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.agsl.elesora.substance.compound.SpeciesIdentity;

import java.util.Map;
import java.util.Optional;

public final class UnitCalibration {
    private static final int MAX_ATOMS = 128;
    private static final int MAX_FINGERPRINT = 128;
    private static final int MAX_MASSES = 4096;

    public record MassBasis(String fingerprint, Map<ElementVariantKey, IngredientAllocation.Amount> atomMasses) {
        public MassBasis {
            if (fingerprint == null || fingerprint.isBlank() || fingerprint.length() > MAX_FINGERPRINT
                    || atomMasses == null || atomMasses.isEmpty() || atomMasses.size() > MAX_MASSES
                    || atomMasses.entrySet().stream().anyMatch(entry -> entry.getKey() == null
                    || entry.getKey().elementIndex() < 0 || entry.getKey().variantId() < 0
                    || entry.getValue() == null || !entry.getValue().positive())) {
                throw new IllegalArgumentException("Invalid model mass basis");
            }
            atomMasses = Map.copyOf(atomMasses);
        }
    }

    public record Quantity(SpeciesIdentity identity, IngredientAllocation.Amount unitMass,
                           IngredientAllocation.Amount molarMass, IngredientAllocation.Amount unitMoles,
                           String basisFingerprint) {
    }

    public record InventoryMass(IngredientAllocation.Amount perItem, IngredientAllocation.Amount total,
                                int count, String basisFingerprint) {
    }

    private UnitCalibration() {
    }

    public static Optional<Quantity> calculate(SpeciesIdentity identity, IngredientAllocation.Amount unitMass,
                                                MassBasis basis) {
        if (identity == null || identity.counts().isEmpty() || identity.counts().size() > MAX_ATOMS
                || unitMass == null || !unitMass.positive() || basis == null) {
            return Optional.empty();
        }
        try {
            IngredientAllocation.Amount molarMass = molarMass(identity, basis.atomMasses()).orElse(null);
            if (molarMass == null) {
                return Optional.empty();
            }
            return Optional.of(new Quantity(identity, unitMass, molarMass,
                    unitMass.divide(molarMass), basis.fingerprint()));
        } catch (ArithmeticException | IllegalArgumentException error) {
            return Optional.empty();
        }
    }

    public static Optional<Quantity> fromMoles(SpeciesIdentity identity, IngredientAllocation.Amount unitMoles,
                                                MassBasis basis) {
        if (identity == null || unitMoles == null || !unitMoles.positive() || basis == null) {
            return Optional.empty();
        }
        try {
            var mass = molarMass(identity, basis.atomMasses());
            if (mass.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(new Quantity(identity, mass.get().multiply(unitMoles), mass.get(), unitMoles,
                    basis.fingerprint()));
        } catch (ArithmeticException | IllegalArgumentException error) {
            return Optional.empty();
        }
    }

    public static Optional<InventoryMass> inventoryMass(IngredientInventory inventory, int count,
                                                        MassBasis basis) {
        return inventoryMass(inventory, count, basis, true);
    }

    public static Optional<InventoryMass> representedInventoryMass(IngredientInventory inventory, int count,
                                                                   MassBasis basis) {
        return inventoryMass(inventory, count, basis, false);
    }

    private static Optional<InventoryMass> inventoryMass(IngredientInventory inventory, int count,
                                                         MassBasis basis, boolean includePools) {
        if (inventory == null || count <= 0 || basis == null
                || !inventory.basisFingerprint().equals(basis.fingerprint())) {
            return Optional.empty();
        }
        try {
            IngredientAllocation.Amount mass = IngredientAllocation.Amount.of(0, 1);
            for (var part : inventory.parts()) {
                for (var entry : part.entries()) {
                    var molar = molarMass(entry.identity(), basis.atomMasses()).orElse(null);
                    if (molar == null) {
                        return Optional.empty();
                    }
                    mass = mass.add(entry.amount().multiply(molar));
                }
            }
            if (includePools) {
                mass = mass.add(inventory.poolMassPerItem());
            }
            return mass.positive() || !includePools && !inventory.pools().isEmpty()
                    ? Optional.of(new InventoryMass(mass, mass.multiply(count), count, basis.fingerprint())) : Optional.empty();
        } catch (ArithmeticException | IllegalArgumentException error) {
            return Optional.empty();
        }
    }

    public static Optional<TraitMath.Result> inventoryTraits(IngredientInventory inventory, MassBasis basis,
                                                              Map<ResourceLocation, TraitRuleSpec> rules) {
        if (inventory == null || basis == null || rules == null
                || !inventory.basisFingerprint().equals(basis.fingerprint())) {
            return Optional.empty();
        }
        var inputs = new ArrayList<TraitMath.Component>();
        for (var part : inventory.parts()) {
            for (var entry : part.entries()) {
                var amounts = new EnumMap<TraitRuleSpec.WeightBasis, Double>(TraitRuleSpec.WeightBasis.class);
                amounts.put(TraitRuleSpec.WeightBasis.MOLES, asDouble(entry.amount()));
                fromMoles(entry.identity(), entry.amount(), basis).ifPresent(quantity ->
                        amounts.put(TraitRuleSpec.WeightBasis.MASS, asDouble(quantity.unitMass())));
                inputs.add(new TraitMath.Component(entry.traits(), amounts));
            }
        }
        for (var pool : inventory.pools()) {
            inputs.add(new TraitMath.Component(TraitSet.EMPTY,
                    Map.of(TraitRuleSpec.WeightBasis.MASS, asDouble(pool.mass()))));
        }
        return Optional.of(TraitMath.mixByBasis(inputs, rules));
    }

    private static double asDouble(IngredientAllocation.Amount amount) {
        return amount.numerator().doubleValue() / amount.denominator().doubleValue();
    }

    private static Optional<IngredientAllocation.Amount> molarMass(
            SpeciesIdentity identity, Map<ElementVariantKey, IngredientAllocation.Amount> atomMasses) {
        if (identity == null || identity.counts().isEmpty() || identity.counts().size() > MAX_ATOMS) {
            return Optional.empty();
        }
        IngredientAllocation.Amount result = IngredientAllocation.Amount.of(0, 1);
        for (var atom : identity.counts()) {
            if (atom.elementIndex() < 0 || atom.variantId() < 0 || atom.count() <= 0) {
                return Optional.empty();
            }
            var mass = atomMasses.get(ElementVariantKey.of(atom));
            if (mass == null || !mass.positive()) {
                return Optional.empty();
            }
            result = result.add(mass.multiply(atom.count()));
        }
        return result.positive() ? Optional.of(result) : Optional.empty();
    }
}
