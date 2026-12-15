package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.agsl.elesora.thermo.Phase;
import com.agsl.elesora.thermo.ThermoHolder;
import net.minecraft.core.BlockPos;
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
            BlockPos position = player.blockPosition();
            for (ItemStack stack : player.getInventory().items) {
                changed |= tickStack(level, table, stack, ambient, position);
            }
            for (ItemStack stack : player.getInventory().armor) {
                changed |= tickStack(level, table, stack, ambient, position);
            }
            for (ItemStack stack : player.getInventory().offhand) {
                changed |= tickStack(level, table, stack, ambient, position);
            }
            changed |= tickStack(level, table, player.containerMenu.getCarried(), ambient, position);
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
            BlockPos position = itemEntity.blockPosition();
            double ambient = FieldManager.temperatureAt(level, position);
            if (tickStack(level, table, stack, ambient, position)) {
                itemEntity.setItem(stack);
                if (stack.isEmpty()) {
                    itemEntity.discard();
                }
            }
        }
    }

    private static boolean tickStack(ServerLevel level, ElementTable table, ItemStack stack,
                                     double ambient, BlockPos pos) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        boolean changed = FormHeat.exchangeItem(level, table, stack, ambient) != 0.0;
        if (FormThermal.overheatItem(level, table, stack, pos, ambient)) {
            return true;
        }
        FormStructure structure = stack.get(ElesoraComponents.STRUCTURE.get());
        if (structure == null) {
            return changed;
        }
        CompositionData material = stack.get(ElesoraComponents.COMPOSITION.get());
        if (material == null || material.empty()) {
            stack.remove(ElesoraComponents.STRUCTURE.get());
            return true;
        }
        Double stored = FormHeat.temperatureOf(stack);
        double temperature = stored == null ? ambient : stored;
        FormThermal.State state = FormThermal.state(table, material, temperature,
                ThermoHolder.get().standardPressure());
        if (temperature > state.meltingPoint() || state.phase() != Phase.SOLID) {
            stack.remove(ElesoraComponents.STRUCTURE.get());
            changed = true;
        }
        return changed;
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
