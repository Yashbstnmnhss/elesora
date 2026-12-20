package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.domain.Domains;
import com.agsl.elesora.binding.form.FormRules;
import com.agsl.elesora.binding.form.FormRulesHolder;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.content.ModBlocks;
import com.agsl.elesora.content.ModItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

public final class FormMaterializer {
    public record Separated(ItemStack base, ItemStack finish) {}

    public static Optional<Separated> separateOne(ItemStack source) {
        return planSeparation(source).flatMap(plan -> plan.commit(source, true));
    }

    public static final class SeparationPlan {
        private final ItemStack original;
        private final ItemStack base;
        private final ItemStack finish;
        private boolean committed;

        private SeparationPlan(ItemStack original, ItemStack base, ItemStack finish) {
            this.original = original.copy();
            this.base = base.copy();
            this.finish = finish.copy();
        }

        public Separated preview() {
            return new Separated(base.copy(), finish.copy());
        }

        public Optional<Separated> commit(ItemStack source, boolean acceptsBoth) {
            if (committed || !acceptsBoth || source == null || !ItemStack.matches(original, source)) {
                return Optional.empty();
            }
            var current = planSeparation(source);
            if (current.isEmpty() || !ItemStack.matches(base, current.get().base)
                    || !ItemStack.matches(finish, current.get().finish)) {
                return Optional.empty();
            }
            committed = true;
            source.shrink(1);
            return Optional.of(preview());
        }
    }

    public static Optional<SeparationPlan> planSeparation(ItemStack source) {
        if (source == null) {
            return Optional.empty();
        }
        if (source.isEmpty() || source.has(ElesoraComponents.CONTENT_CELL.get())
                || source.has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
            return Optional.empty();
        }
        var parts = source.get(ElesoraComponents.FINISH_ASSEMBLY.get());
        var total = source.get(ElesoraComponents.COMPOSITION.get());
        var output = BuiltInRegistries.ITEM.getKey(source.getItem());
        if (parts == null || total == null || total.identity().structureHash().isPresent()
                || !parts.counts().equals(total.counts()) || parts.inputs().size() != 2
                || parts.inputs().contains(output) || !parts.inputs().equals(Domains.assemblySlots(output))) {
            return Optional.empty();
        }
        var base = BuiltInRegistries.ITEM.getOptional(parts.inputs().getFirst()).map(ItemStack::new);
        var finish = BuiltInRegistries.ITEM.getOptional(parts.inputs().getLast()).map(ItemStack::new);
        if (base.isEmpty() || finish.isEmpty() || base.get().isEmpty() || finish.get().isEmpty()) {
            return Optional.empty();
        }
        base.get().set(ElesoraComponents.COMPOSITION.get(), parts.base());
        finish.get().set(ElesoraComponents.COMPOSITION.get(), parts.finish());
        return Optional.of(new SeparationPlan(source, base.get(), finish.get()));
    }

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
        if (stack == null || stack.isEmpty() || stack.has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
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
