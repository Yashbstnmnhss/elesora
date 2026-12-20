package com.agsl.elesora.materialize.form;

import com.agsl.elesora.content.ElesoraComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;

public class FormBlockItem extends BlockItem {
    private final ResourceLocation formId;
    private final FormLabel.Resolver naming;

    public FormBlockItem(Block block, ResourceLocation formId, Item.Properties properties) {
        this(block, formId, properties, FormLabel.DEFAULT);
    }

    public FormBlockItem(Block block, ResourceLocation formId, Item.Properties properties,
                         FormLabel.Resolver naming) {
        super(block, properties);
        this.formId = formId;
        this.naming = naming;
    }

    public ResourceLocation formId() {
        return formId;
    }

    @Override
    public InteractionResult place(BlockPlaceContext context) {
        if (context.getItemInHand().has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
            return InteractionResult.FAIL;
        }
        return super.place(context);
    }

    @Override
    public String getDescriptionId() {
        return naming.key(formId);
    }

    @Override
    public String getDescriptionId(ItemStack stack) {
        return naming.key(formId);
    }

    @Override
    public Component getName(ItemStack stack) {
        return naming.name(formId, stack.get(ElesoraComponents.COMPOSITION.get()));
    }
}
