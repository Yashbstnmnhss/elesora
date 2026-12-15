package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.form.FormRules;
import com.agsl.elesora.binding.form.FormRulesHolder;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.content.ModBlocks;
import com.agsl.elesora.content.ModItems;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

public final class FormMaterializer {
    public record Materialized(ResourceLocation form, CompositionData material, ItemStack stack) {
    }

    private FormMaterializer() {
    }

    public static Optional<ItemStack> item(ResourceLocation formId, CompositionData material) {
        FormRules.Rule rule = FormRulesHolder.get().byId(formId);
        if (rule == null || rule.placement() != FormRules.Placement.ITEM
                || material == null || material.empty()
                || !FormProperties.of(formId, material).formValid()) {
            return Optional.empty();
        }
        Item item = ModItems.formItem(formId);
        if (item == null) {
            return Optional.empty();
        }
        ItemStack stack = new ItemStack(item);
        stack.set(ElesoraComponents.COMPOSITION.get(), material);
        return Optional.of(stack);
    }

    public static Optional<ItemStack> blockItem(ResourceLocation formId, CompositionData material) {
        FormRules.Rule rule = FormRulesHolder.get().byId(formId);
        if (rule == null || rule.placement() != FormRules.Placement.BLOCK
                || material == null || material.empty()
                || !FormProperties.of(formId, material).formValid()) {
            return Optional.empty();
        }
        Item item = ModBlocks.formBlockItem(formId);
        if (item == null) {
            return Optional.empty();
        }
        ItemStack stack = new ItemStack(item);
        stack.set(ElesoraComponents.COMPOSITION.get(), material);
        return Optional.of(stack);
    }

    public static Optional<Materialized> extract(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return Optional.empty();
        }
        ResourceLocation form;
        if (stack.getItem() instanceof FormItem item) {
            form = item.formId();
        } else if (stack.getItem() instanceof FormBlockItem item) {
            form = item.formId();
        } else {
            return Optional.empty();
        }
        CompositionData material = stack.get(ElesoraComponents.COMPOSITION.get());
        if (material == null || material.empty()) {
            return Optional.empty();
        }
        return Optional.of(new Materialized(form, material, stack.copy()));
    }
}
