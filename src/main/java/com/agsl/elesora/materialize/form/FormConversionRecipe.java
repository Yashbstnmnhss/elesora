package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.content.ModRecipes;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

public class FormConversionRecipe extends CustomRecipe {
    public FormConversionRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return plan(input) != null;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack output = plan(input);
        return output == null ? ItemStack.EMPTY : output;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.FORM_CONVERSION.get();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 1;
    }

    private static ItemStack plan(CraftingInput input) {
        FormMaterializer.Materialized first = null;
        int slots = 0;
        List<HeatData> samples = new ArrayList<>();
        List<Integer> weights = new ArrayList<>();
        for (int index = 0; index < input.size(); index++) {
            ItemStack stack = input.getItem(index);
            if (stack.isEmpty()) {
                continue;
            }
            FormMaterializer.Materialized materialized = FormMaterializer.extract(stack).orElse(null);
            if (materialized == null) {
                return null;
            }
            if (first == null) {
                first = materialized;
            } else if (!first.form().equals(materialized.form())
                    || !sameComposition(first.material(), materialized.material())) {
                return null;
            }
            int unit = FormConversion.units(materialized.form());
            if (unit <= 0) {
                return null;
            }
            samples.add(stack.get(ElesoraComponents.HEAT.get()));
            weights.add(unit);
            slots++;
        }
        if (first == null || slots <= 0) {
            return null;
        }
        int inputUnits = FormConversion.units(first.form()) * slots;
        if (inputUnits <= 0) {
            return null;
        }
        HeatData heat = FormHeat.merge(samples, weights);
        for (FormConversionRules.Rule rule : FormConversionRules.Holder.get().conversions()) {
            if (!rule.input().equals(first.form()) || !"crafting".equals(rule.station())) {
                continue;
            }
            ItemStack output = FormConversion.convertUnits(first.form(), first.material(), inputUnits,
                    rule.output(), "crafting", heat).orElse(null);
            if (output != null && output.getCount() <= output.getMaxStackSize()) {
                return output;
            }
        }
        return null;
    }

    private static boolean sameComposition(CompositionData first, CompositionData second) {
        return first.formula().equals(second.formula()) && first.counts().equals(second.counts());
    }
}
