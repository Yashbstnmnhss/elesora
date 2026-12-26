package com.agsl.elesora.platform.mixin;
import com.agsl.elesora.materialize.BiologicalAcquisition;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
@Mixin(BeehiveBlock.class)
public abstract class HiveAcquisitionMixin {
    @Redirect(method="dropHoneycomb",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/block/BeehiveBlock;popResource(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;)V"))
    private static void elesora$observeComb(Level level,BlockPos pos,ItemStack stack) {
        Block.popResource(level,pos,BiologicalAcquisition.hive(level,pos,stack));
    }
    @Redirect(method="useItemOn",at=@At(value="NEW",target="(Lnet/minecraft/world/level/ItemLike;)Lnet/minecraft/world/item/ItemStack;"),require=3)
    private ItemStack elesora$observeHoney(ItemLike item,ItemStack used,BlockState state,Level level,BlockPos pos,Player player,InteractionHand hand,BlockHitResult hit) {
        return BiologicalAcquisition.hive(level,pos,new ItemStack(item));
    }
}
