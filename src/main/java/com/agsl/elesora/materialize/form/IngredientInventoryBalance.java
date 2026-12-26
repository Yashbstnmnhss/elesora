package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.IngredientInventory;
import com.agsl.elesora.binding.BindingIdentity;
import com.agsl.elesora.binding.compile.IngredientAllocation.Amount;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class IngredientInventoryBalance {
    private static final int MAX_STACKS = 256;
    private static final int MAX_KEYS = 1024;

    public enum Status {
        BALANCED, MISMATCH, UNKNOWN
    }

    private record Key(ResourceLocation source, BindingIdentity identity) {
    }

    private IngredientInventoryBalance() {
    }

    public static Status check(List<ItemStack> inputs, List<ItemStack> outputs, String basisFingerprint) {
        if (inputs == null || outputs == null || inputs.isEmpty() || outputs.isEmpty()
                || inputs.size() > MAX_STACKS || outputs.size() > MAX_STACKS
                || basisFingerprint == null || basisFingerprint.isBlank()) {
            return Status.UNKNOWN;
        }
        try {
            Map<Key, Amount> incoming = collect(inputs, basisFingerprint);
            Map<Key, Amount> outgoing = collect(outputs, basisFingerprint);
            if (incoming == null || outgoing == null || incoming.isEmpty() || outgoing.isEmpty()) {
                return Status.UNKNOWN;
            }
            return incoming.equals(outgoing) ? Status.BALANCED : Status.MISMATCH;
        } catch (ArithmeticException | IllegalArgumentException error) {
            return Status.UNKNOWN;
        }
    }

    private static Map<Key, Amount> collect(List<ItemStack> stacks, String basisFingerprint) {
        Map<Key, Amount> totals = new HashMap<>();
        for (ItemStack stack : stacks) {
            if (stack == null) {
                return null;
            }
            if (stack.isEmpty()) {
                continue;
            }
            IngredientInventory inventory = stack.get(ElesoraComponents.INGREDIENT_INVENTORY.get());
            if (inventory == null || !inventory.basisFingerprint().equals(basisFingerprint)
                    || stack.has(ElesoraComponents.COMPOSITION.get())
                    || stack.has(ElesoraComponents.CONTENT_CELL.get())
                    || stack.has(ElesoraComponents.FINISH_ASSEMBLY.get())
                    || stack.has(ElesoraComponents.HEAT.get())
                    || stack.has(ElesoraComponents.STRUCTURE.get())) {
                return null;
            }
            for (var part : inventory.parts()) {
                for (var entry : part.entries()) {
                    totals.merge(new Key(part.source(), entry.bindingIdentity()), entry.amount().multiply(stack.getCount()),
                            Amount::add);
                    if (totals.size() > MAX_KEYS) {
                        return null;
                    }
                }
            }
            for (var pool : inventory.pools()) {
                totals.merge(new Key(pool.source(), null), pool.mass().multiply(stack.getCount()), Amount::add);
                if (totals.size() > MAX_KEYS) {
                    return null;
                }
            }
        }
        return totals;
    }
}
