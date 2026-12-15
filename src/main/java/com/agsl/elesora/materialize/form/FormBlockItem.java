package com.agsl.elesora.materialize.form;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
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
}
