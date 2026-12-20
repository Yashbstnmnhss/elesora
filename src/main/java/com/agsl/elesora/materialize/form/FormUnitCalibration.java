package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.compile.IngredientAllocation.Amount;
import com.agsl.elesora.binding.compile.UnitCalibration;
import com.agsl.elesora.binding.query.WorldMassBasis;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

public final class FormUnitCalibration {
    private FormUnitCalibration() {
    }

    public static Optional<UnitCalibration.Quantity> one(ItemStack stack, ElementTable table,
                                                          WorldMassBasis basis, WorldFormUnits units) {
        if (stack == null || stack.isEmpty() || basis == null || units == null || !basis.compatible(table)
                || stack.has(ElesoraComponents.INGREDIENT_INVENTORY.get())
                || stack.has(ElesoraComponents.CONTENT_CELL.get())
                || stack.has(ElesoraComponents.FINISH_ASSEMBLY.get())
                || stack.has(ElesoraComponents.HEAT.get())
                || stack.has(ElesoraComponents.STRUCTURE.get())) {
            return Optional.empty();
        }
        var materialized = FormMaterializer.extract(stack).orElse(null);
        if (materialized == null) {
            return Optional.empty();
        }
        int count = units.units(materialized.form(), basis.basis().fingerprint());
        return count <= 0 ? Optional.empty() : UnitCalibration.fromMoles(materialized.material().identity(),
                Amount.of(count, 1), basis.basis());
    }
}
