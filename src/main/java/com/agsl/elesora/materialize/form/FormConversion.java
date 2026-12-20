package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.form.FormRules;
import com.agsl.elesora.binding.form.FormRulesHolder;
import com.agsl.elesora.content.ElesoraComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

public final class FormConversion {
    private record WorldUnits(WorldFormUnits data, String basis) {
    }

    private static volatile WorldUnits worldUnits;

    private FormConversion() {
    }

    public static int units(ResourceLocation form) {
        if (form == null) {
            return 0;
        }
        WorldUnits current = worldUnits;
        if (current != null) {
            return current.data().units(form, current.basis());
        }
        return FormConversionRules.Holder.get().units().getOrDefault(form, 0);
    }

    public static void installWorldUnits(WorldFormUnits data, String basis) {
        if (data == null || !data.compatible(basis)) {
            throw new IllegalArgumentException("Incompatible world form units");
        }
        worldUnits = new WorldUnits(data, basis);
    }

    public static void clearWorldUnits() {
        worldUnits = null;
    }

    public static int totalUnits(ItemStack stack) {
        FormMaterializer.Materialized materialized = FormMaterializer.extract(stack).orElse(null);
        if (materialized == null) {
            return 0;
        }
        return units(materialized.form()) * stack.getCount();
    }

    public static Optional<ItemStack> convert(ItemStack input, ResourceLocation outputForm) {
        return convertStack(input, outputForm, null);
    }

    public static Optional<ItemStack> convertStack(ItemStack input, ResourceLocation outputForm,
                                                  String station) {
        FormMaterializer.Materialized materialized = FormMaterializer.extract(input).orElse(null);
        if (materialized == null) {
            return Optional.empty();
        }
        int total = units(materialized.form()) * input.getCount();
        return convertUnits(materialized.form(), materialized.material(), total,
                outputForm, station, input.get(ElesoraComponents.HEAT.get()));
    }

    public static Optional<ItemStack> convertOne(ItemStack input, ResourceLocation outputForm,
                                                String station) {
        FormMaterializer.Materialized materialized = FormMaterializer.extract(input).orElse(null);
        if (materialized == null) {
            return Optional.empty();
        }
        return convertUnits(materialized.form(), materialized.material(), units(materialized.form()),
                outputForm, station, input.get(ElesoraComponents.HEAT.get()));
    }

    public record Plan(ResourceLocation form, CompositionData material, int count) {
    }

    public static Optional<Plan> plan(ResourceLocation inputForm, CompositionData material,
                                      int inputUnits, ResourceLocation outputForm, String station) {
        if (inputForm == null || outputForm == null || material == null || material.empty() || inputUnits <= 0) {
            return Optional.empty();
        }
        FormConversionRules.Rule rule = findRule(inputForm, outputForm, station);
        if (rule == null) {
            return Optional.empty();
        }
        int outputUnit = units(outputForm);
        if (outputUnit <= 0 || inputUnits % outputUnit != 0) {
            return Optional.empty();
        }
        int count = inputUnits / outputUnit;
        if (count <= 0 || count > 64) {
            return Optional.empty();
        }
        return Optional.of(new Plan(outputForm, material, count));
    }

    public static Optional<ItemStack> convertUnits(ResourceLocation inputForm, CompositionData material,
                                                   int inputUnits, ResourceLocation outputForm,
                                                   String station, HeatData heat) {
        Plan plan = plan(inputForm, material, inputUnits, outputForm, station).orElse(null);
        if (plan == null) {
            return Optional.empty();
        }
        FormRules.Rule outputRule = FormRulesHolder.get().byId(plan.form());
        if (outputRule == null) {
            return Optional.empty();
        }
        Optional<ItemStack> output = outputRule.placement() == FormRules.Placement.BLOCK
                ? FormMaterializer.blockItem(plan.form(), plan.material())
                : FormMaterializer.item(plan.form(), plan.material());
        if (output.isEmpty()) {
            return Optional.empty();
        }
        ItemStack stack = output.get();
        stack.setCount(plan.count());
        if (heat != null) {
            FormHeat.apply(stack, heat.temperature(), FormHeat.ambient());
        }
        return Optional.of(stack);
    }

    public static FormConversionRules.Rule findRule(ResourceLocation inputForm,
                                                    ResourceLocation outputForm, String station) {
        for (FormConversionRules.Rule rule : FormConversionRules.Holder.get().conversions()) {
            if (!rule.input().equals(inputForm) || !rule.output().equals(outputForm)) {
                continue;
            }
            if (station != null && !rule.station().equals(station)) {
                continue;
            }
            return rule;
        }
        return null;
    }
}
