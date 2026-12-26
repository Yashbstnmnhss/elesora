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
        return state.getBlock().getClass()==Block.class || state.getBlock().getClass()==PoweredBlock.class || OwnedCopperReaction.isFullCopper(state);
    }

    /** Ordinary unmarked crafting must not inadvertently create an unusable owned item. */
    public static boolean permitsAutomaticOwnership(ItemStack stack) {
        return !(stack.getItem() instanceof BlockItem block) || supports(stack,block.getBlock().defaultBlockState());
    }
}
