package com.agsl.elesora.presentation.text;

import com.agsl.elesora.binding.CompositionData;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

public final class FormNames {
    private FormNames() {
    }

    public static String key(ResourceLocation formId) {
        return "elesora.form." + formId.getPath();
    }

    public static MutableComponent form(ResourceLocation formId) {
        return Component.translatable(key(formId));
    }

    public static Component name(ResourceLocation formId, CompositionData material) {
        MutableComponent form = form(formId);
        if (material == null || material.empty() || material.formula().isEmpty()) {
            return form;
        }
        return Component.translatable("elesora.form.named", material.formula(), form);
    }
}
