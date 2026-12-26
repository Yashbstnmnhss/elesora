package com.agsl.elesora.platform.mixin;

import com.agsl.elesora.platform.CraftingInventoryGuard;
import com.agsl.elesora.materialize.PlayerIngestion;
import com.agsl.elesora.content.ElesoraComponents;
import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SuspiciousStewItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.slf4j.Logger;

@Mixin(ItemStack.class)
public abstract class ItemStackInventoryMixin {
    @Unique private static final Logger elesora$log = LogUtils.getLogger();
    @Redirect(method = "finishUsingItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/Item;finishUsingItem(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack elesora$transferFood(Item item, ItemStack stack, Level level, LivingEntity entity) {
        if (!CraftingInventoryGuard.ownsInventory(stack)) {
            var observed=stack.copyWithCount(1);int count=stack.getCount();
            boolean nativeFood=stack.getFoodProperties(entity)!=null;
            var result=item.finishUsingItem(stack,level,entity);
            if(nativeFood && entity instanceof ServerPlayer player && !player.hasInfiniteMaterials() && stack.getCount()==count-1)
                com.agsl.elesora.materialize.FoodAcquisitionObservation.record(player,observed);
            return result;
        }
        if (!(entity instanceof Player player)
                || item.getClass() != Item.class && item.getClass() != SuspiciousStewItem.class
                || player.getMainHandItem() != stack && player.getOffhandItem() != stack
                || stack.has(ElesoraComponents.COMPOSITION.get())
                || stack.has(ElesoraComponents.CONTENT_CELL.get())
                || stack.has(ElesoraComponents.FINISH_ASSEMBLY.get())
                || stack.has(ElesoraComponents.HEAT.get()) || stack.has(ElesoraComponents.STRUCTURE.get())) {
            return stack;
        }
        var food = stack.getFoodProperties(entity);
        if (food == null) {
            return stack;
        }
        var consumed = PlayerIngestion.consumed(stack.get(ElesoraComponents.INGREDIENT_INVENTORY.get()),
                food.usingConvertsTo().orElse(ItemStack.EMPTY));
        if (consumed.isEmpty()) {
            return stack;
        }
        if (level.isClientSide || player.hasInfiniteMaterials()) {
            return item.finishUsingItem(stack, level, entity);
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return stack;
        }
        var plan = PlayerIngestion.prepare(serverPlayer, consumed.get());
        if (plan.isEmpty()) {
            return stack;
        }
        int count = stack.getCount();
        ItemStack result = item.finishUsingItem(stack, level, entity);
        if (stack.getCount() == count - 1 && !plan.get().commit()) {
            if (food.usingConvertsTo().isEmpty()) {
                stack.grow(1);
            } else {
                elesora$log.error("Could not commit food inventory after a container return for {}", player.getUUID());
            }
        }
        return result;
    }
}
