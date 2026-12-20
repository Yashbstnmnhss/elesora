package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.materialize.liquid.LiquidFieldManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;

public class FormItem extends Item {
    private final ResourceLocation formId;
    private final FormLabel.Resolver naming;

    public FormItem(ResourceLocation formId, Properties properties) {
        this(formId, properties, FormLabel.DEFAULT);
    }

    public FormItem(ResourceLocation formId, Properties properties, FormLabel.Resolver naming) {
        super(properties);
        this.formId = formId;
        this.naming = naming;
    }

    public ResourceLocation formId() {
        return formId;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        ItemStack stack = context.getItemInHand();
        if (stack.has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
            return InteractionResult.FAIL;
        }
        CompositionData species = stack.get(ElesoraComponents.COMPOSITION.get());
        if (!context.isSecondaryUseActive() || species == null || species.empty()) {
            return InteractionResult.PASS;
        }
        if (!(context.getLevel() instanceof ServerLevel level)) {
            return InteractionResult.SUCCESS;
        }
        BlockPos pos = context.getClickedPos();
        double moles = FormPhysical.volume(formId) * FormKineticsRules.Holder.get().reactionMoles();
        Double stored = FormHeat.temperatureOf(stack);
        double temperature = stored == null ? LiquidFieldManager.ambient(level, pos) : stored;
        if (!LiquidFieldManager.dissolve(level, pos, species, moles, temperature)
                && !LiquidFieldManager.dissolve(level, pos.relative(context.getClickedFace()),
                species, moles, temperature)) {
            return InteractionResult.PASS;
        }
        if (context.getPlayer() == null || !context.getPlayer().isCreative()) {
            stack.shrink(1);
        }
        return InteractionResult.CONSUME;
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
