package com.agsl.elesora.materialize.form;

import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.presentation.text.FormNames;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

public class FormBlockItem extends BlockItem {
    private final ResourceLocation formId;

    public FormBlockItem(Block block, ResourceLocation formId, Item.Properties properties) {
        super(block, properties);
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
