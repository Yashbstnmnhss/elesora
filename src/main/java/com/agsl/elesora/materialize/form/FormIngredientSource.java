package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.compile.IngredientAllocation;
import com.agsl.elesora.binding.compile.UnitCalibration;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.world.item.ItemStack;

import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

public final class FormIngredientSource {
    private FormIngredientSource() {
    }

    public static Optional<Snapshot> captureOne(int slot, ItemStack stack, ItemStack remainder,
                                                ElementTable table, UnitCalibration.MassBasis basis,
                                                Function<ItemStack, Optional<UnitCalibration.Quantity>> calibration) {
        if (slot < 0 || stack == null || stack.isEmpty() || remainder == null || calibration == null
                || basis == null
                || stack.has(ElesoraComponents.CONTENT_CELL.get())
                || stack.has(ElesoraComponents.FINISH_ASSEMBLY.get())
                || stack.has(ElesoraComponents.INGREDIENT_INVENTORY.get())
                || stack.has(ElesoraComponents.HEAT.get())
                || stack.has(ElesoraComponents.STRUCTURE.get())) {
            return Optional.empty();
        }
        FormMaterializer.Materialized materialized = FormMaterializer.extract(stack).orElse(null);
        if (materialized == null || table == null || materialized.material().counts().stream()
                .anyMatch(atom -> atom.elementIndex() < 0 || atom.elementIndex() >= table.elements().size())) {
            return Optional.empty();
        }
        UnitCalibration.Quantity measured = calibration.apply(stack.copyWithCount(1)).orElse(null);
        if (!matches(measured, materialized, basis)) {
            return Optional.empty();
        }
        try {
            Map<SpeciesIdentity, IngredientAllocation.Amount> returnedAmounts = Map.of();
            if (!remainder.isEmpty()) {
                FormMaterializer.Materialized returned = FormMaterializer.extract(remainder).orElse(null);
                if (returned == null || remainder.has(ElesoraComponents.HEAT.get())
                        || remainder.has(ElesoraComponents.STRUCTURE.get())) {
                    return Optional.empty();
                }
                UnitCalibration.Quantity returnedMeasured = calibration.apply(remainder.copyWithCount(1)).orElse(null);
                if (!matches(returnedMeasured, returned, basis)
                        || !measured.identity().equals(returnedMeasured.identity())) {
                    return Optional.empty();
                }
                returnedAmounts = Map.of(returnedMeasured.identity(), returnedMeasured.unitMoles().multiply(remainder.getCount()));
            }
            var source = new IngredientAllocation.Source(slot, true,
                    Map.of(measured.identity(), measured.unitMoles()), returnedAmounts);
            return Optional.of(new Snapshot(source, stack));
        } catch (ArithmeticException | IllegalArgumentException error) {
            return Optional.empty();
        }
    }

    public static Optional<Snapshot> captureReference(int slot, ItemStack stack, ItemStack remainder,
                                                       UnitCalibration.MassBasis basis,
                                                       Function<ItemStack, Optional<BindingFormCalibration.Reference>> calibration) {
        if (slot<0 || stack==null || stack.isEmpty() || remainder==null || basis==null || calibration==null) {
            return Optional.empty();
        }
        var reference=calibration.apply(stack.copyWithCount(1)).orElse(null);
        if (reference==null || !basis.fingerprint().equals(reference.quantity().basisFingerprint())) {
            return Optional.empty();
        }
        try {
            var returned=Map.<SpeciesIdentity,IngredientAllocation.Amount>of();
            if (!remainder.isEmpty()) {
                var other=calibration.apply(remainder.copyWithCount(1)).orElse(null);
                if (other==null || !reference.proof().identity().equals(other.proof().identity())
                        || !basis.fingerprint().equals(other.quantity().basisFingerprint())) {
                    return Optional.empty();
                }
                returned=Map.of(other.quantity().identity(),other.quantity().unitMoles().multiply(remainder.getCount()));
            }
            var source=new IngredientAllocation.Source(slot,true,Map.of(reference.quantity().identity(),
                    reference.quantity().unitMoles()),returned);
            return Optional.of(new Snapshot(source,stack));
        } catch (ArithmeticException | IllegalArgumentException error) {
            return Optional.empty();
        }
    }

    private static boolean matches(UnitCalibration.Quantity quantity, FormMaterializer.Materialized materialized,
                                   UnitCalibration.MassBasis basis) {
        if (quantity == null || quantity.identity() == null
                || !quantity.identity().equals(materialized.material().identity())
                || !basis.fingerprint().equals(quantity.basisFingerprint())
                || quantity.unitMoles() == null || !quantity.unitMoles().positive()
                || quantity.unitMass() == null || !quantity.unitMass().positive()
                || quantity.molarMass() == null || !quantity.molarMass().positive()) {
            return false;
        }
        return UnitCalibration.calculate(quantity.identity(), quantity.unitMass(), basis)
                .filter(quantity::equals).isPresent();
    }

    public static final class Snapshot {
        private final IngredientAllocation.Source source;
        private final ItemStack before;

        private Snapshot(IngredientAllocation.Source source, ItemStack before) {
            this.source = source;
            this.before = before.copy();
        }

        public IngredientAllocation.Source source() {
            return source;
        }

        public boolean unchanged(ItemStack current) {
            return current != null && ItemStack.matches(before, current);
        }

        public boolean oneRemoved(ItemStack after) {
            if (after == null) {
                return false;
            }
            ItemStack expected = before.copy();
            expected.shrink(1);
            return ItemStack.matches(expected, after);
        }
    }
}
