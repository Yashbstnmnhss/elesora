package com.agsl.elesora.platform.mixin;

import com.agsl.elesora.platform.CraftingInventoryGuard;
import com.agsl.elesora.materialize.form.CraftingInventoryOutput;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CraftingMenu.class)
public abstract class CraftingMenuInventoryMixin {
    @Inject(method = "slotChangedCraftingGrid", at = @At("TAIL"))
    private static void elesora$attachInventory(AbstractContainerMenu menu, Level level, Player player,
                                                CraftingContainer grid, ResultContainer result,
                                                RecipeHolder<CraftingRecipe> recipe, CallbackInfo callback) {
        if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        ItemStack original = result.getItem(0);
        ItemStack attached = CraftingInventoryOutput.attach(server, grid, result.getRecipeUsed(), original);
        if (attached == original) {
            if (!CraftingInventoryGuard.containsInventory(grid) || original.isEmpty()) {
                return;
            }
            attached = ItemStack.EMPTY;
        }
        result.setItem(0, attached);
        menu.setRemoteSlot(0, attached);
        serverPlayer.connection.send(new ClientboundContainerSetSlotPacket(menu.containerId,
                menu.incrementStateId(), 0, attached));
    }
}
