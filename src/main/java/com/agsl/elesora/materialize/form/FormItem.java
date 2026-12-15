package com.agsl.elesora.materialize.form;

import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.presentation.text.FormNames;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public class FormItem extends Item {
    private final ResourceLocation formId;

    public FormItem(ResourceLocation formId, Properties properties) {
        super(properties);
        this.formId = formId;
    }

    public ResourceLocation formId() {
        return formId;
    }

    @Override
    public String getDescriptionId() {
        return FormNames.key(formId);
    }

    @Override
    public String getDescriptionId(ItemStack stack) {
        return FormNames.key(formId);
    }

    @Override
    public Component getName(ItemStack stack) {
        return FormNames.name(formId, stack.get(ElesoraComponents.COMPOSITION.get()));
    }
}
