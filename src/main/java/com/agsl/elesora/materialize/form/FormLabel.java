package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.CompositionData;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

public final class FormLabel {
    public interface Resolver {
        String key(ResourceLocation formId);

        MutableComponent form(ResourceLocation formId);

        Component name(ResourceLocation formId, CompositionData material);
    }

    public static final Resolver DEFAULT = new Resolver() {
        @Override
        public String key(ResourceLocation formId) {
            return "elesora.form." + formId.getPath();
        }

        @Override
        public MutableComponent form(ResourceLocation formId) {
            return Component.translatable(key(formId));
        }

        @Override
        public Component name(ResourceLocation formId, CompositionData material) {
            MutableComponent form = form(formId);
            if (material == null || material.empty() || material.formula().isEmpty()) {
                return form;
            }
            return Component.translatable("elesora.form.named", material.formula(), form);
        }
    };

    private FormLabel() {
    }

    public static String key(ResourceLocation formId) {
        return DEFAULT.key(formId);
    }

    public static MutableComponent form(ResourceLocation formId) {
        return DEFAULT.form(formId);
    }

    public static Component name(ResourceLocation formId, CompositionData material) {
        return DEFAULT.name(formId, material);
    }
}
