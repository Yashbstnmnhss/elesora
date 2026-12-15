package com.agsl.elesora.materialize.form;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

public class FormItem extends Item {
    private final ResourceLocation formId;

    public FormItem(ResourceLocation formId, Properties properties) {
        super(properties);
        this.formId = formId;
    }

    public ResourceLocation formId() {
        return formId;
    }
}
