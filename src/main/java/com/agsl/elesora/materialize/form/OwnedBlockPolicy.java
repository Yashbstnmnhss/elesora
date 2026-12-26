package com.agsl.elesora.materialize.form;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PoweredBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Native single-cell forms with either inert states or a verified owned-state transfer. */
public final class OwnedBlockPolicy {
    private OwnedBlockPolicy() {}

    public static boolean supports(ItemStack stack,BlockState state) {
        if (stack==null || stack.isEmpty() || stack.getItem().getClass()!=BlockItem.class || state==null
                || state.hasBlockEntity() || !state.getValues().isEmpty() || state.getBlock().asItem()!=stack.getItem()) return false;
        // PoweredBlock has constant redstone output, not a material/state conversion.
        return state.getBlock().getClass()==Block.class || state.getBlock().getClass()==PoweredBlock.class || OwnedCopperReaction.isFullCopper(state) || supportsTextile(stack,state);
    }

    public static boolean supportsTextile(ItemStack stack,BlockState state) {
        return stack.is(net.minecraft.tags.ItemTags.WOOL) && state.getBlock().getClass()==Block.class
                || stack.is(net.minecraft.tags.ItemTags.WOOL_CARPETS) && state.getBlock().getClass()==net.minecraft.world.level.block.WoolCarpetBlock.class;
    }

    /** Only already measured native fiber/dye sources, never infer a quantity from the block form. */
    public static boolean textileSources(com.agsl.elesora.binding.IngredientInventory inventory) {
        boolean fiber=false;
        for(var part:inventory.parts()) {
            var item=net.minecraft.core.registries.BuiltInRegistries.ITEM.get(part.source());var stack=item.getDefaultInstance();
            if(stack.is(net.minecraft.tags.ItemTags.WOOL)||stack.is(net.minecraft.tags.ItemTags.WOOL_CARPETS)||stack.is(net.minecraft.world.item.Items.STRING))fiber=true;
            else if(!(item instanceof net.minecraft.world.item.DyeItem))return false;
        }
        return fiber && inventory.pools().isEmpty();
    }

    /** Ordinary unmarked crafting must not inadvertently create an unusable owned item. */
    public static boolean permitsAutomaticOwnership(ItemStack stack) {
        return !(stack.getItem() instanceof BlockItem block) || supports(stack,block.getBlock().defaultBlockState());
    }
}
