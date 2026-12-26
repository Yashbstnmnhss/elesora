package com.agsl.elesora.platform.mixin;

import com.agsl.elesora.materialize.form.StonecuttingInventoryOutput;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.entity.player.Player;
import com.agsl.elesora.content.ElesoraComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(StonecutterMenu.class)
public abstract class StonecutterInventoryMixin {
    @Shadow @Final private Level level;

    @Inject(method = "setupResultSlot", at = @At("TAIL"))
    private void elesora$transferOwnedInput(CallbackInfo callback) {
        if(!(level instanceof ServerLevel server))return;
        var menu=(StonecutterMenu)(Object)this;
        var input=menu.getSlot(0).getItem();
        if(!input.has(ElesoraComponents.INGREDIENT_INVENTORY.get()))return;
        int index=menu.getSelectedRecipeIndex();
        var recipes=menu.getRecipes();
        var recipe=index>=0 && index<recipes.size()?recipes.get(index):null;
        ItemStack attached=StonecuttingInventoryOutput.attach(server,recipe,input,menu.getSlot(1).getItem());
        menu.getSlot(1).set(attached);
        menu.broadcastChanges();
    }

    @Inject(method="quickMoveStack",at=@At("HEAD"),cancellable=true)
    private void elesora$requireCapacityForOwnedOutput(Player player,int index,CallbackInfoReturnable<ItemStack> callback) {
        if(!(level instanceof ServerLevel) || index!=1)return;
        var menu=(StonecutterMenu)(Object)this;
        var result=menu.getSlot(1).getItem();
        if(!result.has(ElesoraComponents.INGREDIENT_INVENTORY.get()))return;
        int remaining=result.getCount();
        // Vanilla consumes one input even when only part of a shift-click result fits.
        for(int i=2;i<38 && remaining>0;i++) {
            var slot=menu.getSlot(i);
            if(!slot.mayPlace(result))continue;
            var current=slot.getItem();
            if(current.isEmpty() || ItemStack.isSameItemSameComponents(current,result))
                remaining-=Math.max(0,slot.getMaxStackSize(result)-current.getCount());
        }
        if(remaining>0)callback.setReturnValue(ItemStack.EMPTY);
    }
}
