package com.agsl.elesora.materialize;

import com.agsl.elesora.binding.IngredientInventory;
import com.agsl.elesora.binding.compile.IngredientAllocation.Amount;
import com.agsl.elesora.binding.compile.UnitCalibration;
import com.agsl.elesora.binding.query.WorldMassBasis;
import com.agsl.elesora.binding.query.WorldMassBasisSavedData;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

public final class InstanceMass {
    private InstanceMass() {
    }

    public static Optional<UnitCalibration.InventoryMass> resolve(ServerLevel level, ItemStack stack) {
        if (level == null) {
            return Optional.empty();
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            return Optional.empty();
        }
        return WorldMassBasisSavedData.get(level).compatible(table)
                .flatMap(basis -> resolve(stack, table, basis));
    }

    public static Optional<UnitCalibration.InventoryMass> resolve(ItemStack stack, ElementTable table,
                                                                   WorldMassBasis worldBasis) {
        IngredientInventory inventory = inventory(stack, table, worldBasis);
        return inventory == null ? Optional.empty()
                : UnitCalibration.inventoryMass(inventory, stack.getCount(), worldBasis.basis());
    }

    public static Optional<UnitCalibration.Quantity> singleSpecies(ItemStack stack, ElementTable table,
                                                                    WorldMassBasis worldBasis) {
        IngredientInventory inventory = inventory(stack, table, worldBasis);
        if (inventory == null || !inventory.pools().isEmpty()) {
            return Optional.empty();
        }
        try {
            SpeciesIdentity identity = null;
            Amount moles = Amount.of(0, 1);
            for (var part : inventory.parts()) {
                for (var entry : part.entries()) {
                    if (!entry.traits().values().isEmpty() || identity != null && !identity.equals(entry.identity())) {
                        return Optional.empty();
                    }
                    identity = entry.identity();
                    moles = moles.add(entry.amount());
                }
            }
            var mass = UnitCalibration.inventoryMass(inventory, stack.getCount(), worldBasis.basis());
            if (identity == null || mass.isEmpty()) {
                return Optional.empty();
            }
            return UnitCalibration.fromMoles(identity, moles, worldBasis.basis())
                    .filter(quantity -> quantity.unitMass().equals(mass.get().perItem()));
        } catch (ArithmeticException | IllegalArgumentException error) {
            return Optional.empty();
        }
    }

    private static IngredientInventory inventory(ItemStack stack, ElementTable table, WorldMassBasis worldBasis) {
        if (stack == null || stack.isEmpty() || worldBasis == null || !worldBasis.compatible(table)
                || stack.has(ElesoraComponents.COMPOSITION.get())
                || stack.has(ElesoraComponents.CONTENT_CELL.get())
                || stack.has(ElesoraComponents.FINISH_ASSEMBLY.get())
                || stack.has(ElesoraComponents.OWNED_COATING.get())
                || stack.has(ElesoraComponents.HEAT.get())
                || stack.has(ElesoraComponents.STRUCTURE.get())) {
            return null;
        }
        IngredientInventory inventory = stack.get(ElesoraComponents.INGREDIENT_INVENTORY.get());
        return inventory != null && inventory.basisFingerprint().equals(worldBasis.basis().fingerprint())
                ? inventory : null;
    }
}
