package com.agsl.elesora.materialize.form;

import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

public final class FormItemHeat {
    private FormItemHeat() {
    }

    public static void tick(ServerLevel level) {
        if (level == null) {
            return;
        }
        FormKineticsRules rules = FormKineticsRules.Holder.get();
        if (rules.relaxIntervalTicks() <= 0
                || level.getGameTime() % rules.relaxIntervalTicks() != 0) {
            return;
        }
        tickNow(level);
    }

    public static void tickNow(ServerLevel level) {
        if (level == null) {
            return;
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            return;
        }
        for (ServerPlayer player : level.players()) {
            double ambient = FieldManager.temperatureAt(level, player.blockPosition());
            boolean changed = false;
            for (ItemStack stack : player.getInventory().items) {
                changed |= FormHeat.exchangeItem(level, table, stack, ambient) != 0.0;
            }
            for (ItemStack stack : player.getInventory().armor) {
                changed |= FormHeat.exchangeItem(level, table, stack, ambient) != 0.0;
            }
            for (ItemStack stack : player.getInventory().offhand) {
                changed |= FormHeat.exchangeItem(level, table, stack, ambient) != 0.0;
            }
            changed |= FormHeat.exchangeItem(level, table,
                    player.containerMenu.getCarried(), ambient) != 0.0;
            if (changed) {
                player.getInventory().setChanged();
                player.containerMenu.broadcastChanges();
            }
        }
        for (Entity entity : level.getAllEntities()) {
            if (!(entity instanceof ItemEntity itemEntity)) {
                continue;
            }
            ItemStack stack = itemEntity.getItem();
            double ambient = FieldManager.temperatureAt(level, itemEntity.blockPosition());
            if (FormHeat.exchangeItem(level, table, stack, ambient) != 0.0) {
                itemEntity.setItem(stack);
            }
        }
    }

    public static double heat(ServerLevel level, ElementTable table) {
        if (level == null || table == null || table.elements().isEmpty()) {
            return 0.0;
        }
        double total = 0.0;
        for (ServerPlayer player : level.players()) {
            double ambient = FieldManager.temperatureAt(level, player.blockPosition());
            for (ItemStack stack : player.getInventory().items) {
                total += FormHeat.excessHeat(table, stack, ambient);
            }
            for (ItemStack stack : player.getInventory().armor) {
                total += FormHeat.excessHeat(table, stack, ambient);
            }
            for (ItemStack stack : player.getInventory().offhand) {
                total += FormHeat.excessHeat(table, stack, ambient);
            }
            total += FormHeat.excessHeat(table, player.containerMenu.getCarried(), ambient);
        }
        for (Entity entity : level.getAllEntities()) {
            if (!(entity instanceof ItemEntity itemEntity)) {
                continue;
            }
            double ambient = FieldManager.temperatureAt(level, itemEntity.blockPosition());
            total += FormHeat.excessHeat(table, itemEntity.getItem(), ambient);
        }
        return total;
    }
}
