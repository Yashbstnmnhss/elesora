package com.agsl.elesora.platform;

import com.agsl.elesora.content.ElesoraComponents;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.AbstractContainerMenu;

public final class CraftingInventoryGuard {
    private CraftingInventoryGuard() {
    }

    public static boolean containsInventory(Container container) {
        if (container == null) {
            return false;
        }
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            if (ownsInventory(container.getItem(slot))) {
                return true;
            }
        }
        return false;
    }

    public static boolean ownsInventory(ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && stack.has(ElesoraComponents.INGREDIENT_INVENTORY.get());
    }

    public static boolean containsSlots(AbstractContainerMenu menu, int count) {
        for (int slot = 0; slot < count; slot++) {
            if (ownsInventory(menu.getSlot(slot).getItem())) {
                return true;
            }
        }
        return false;
    }

    public static void clearResult(AbstractContainerMenu menu, int resultSlot) {
        menu.getSlot(resultSlot).set(ItemStack.EMPTY);
        menu.broadcastChanges();
    }
}
