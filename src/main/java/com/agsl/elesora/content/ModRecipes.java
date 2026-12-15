package com.agsl.elesora.content;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.materialize.form.FormConversionRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModRecipes {
    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, Elesora.MODID);

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<FormConversionRecipe>>
            FORM_CONVERSION = SERIALIZERS.register("form_conversion",
            () -> new SimpleCraftingRecipeSerializer<>(FormConversionRecipe::new));

    private ModRecipes() {
    }

    public static void register(IEventBus bus) {
        SERIALIZERS.register(bus);
    }
}
