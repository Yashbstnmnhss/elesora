package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.ElesoraComponents;
import com.agsl.elesora.binding.CompositionData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public class VialItem extends Item {
    public VialItem(Properties properties) {
        super(properties);
    }

    private static InteractionResult pour(ServerLevel level, BlockPos pos, ItemStack stack,
                                          CompositionData stored) {
        if (!LiquidFieldManager.canHold(level, pos)) {
            return InteractionResult.PASS;
        }
        double atoms = 0.0;
        for (var count : stored.counts()) {
            atoms += count.count();
        }
        LiquidFieldManager.add(level, pos, stored, atoms, 1.0);
        stack.remove(ElesoraComponents.COMPOSITION.get());
        level.playSound(null, pos, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 1.0F, 1.0F);
        return InteractionResult.CONSUME;
    }

    private static InteractionResult fill(ServerLevel level, BlockPos pos, ItemStack stack) {
        LiquidCell cell = LiquidFieldManager.cell(level, pos);
        if (cell.empty()) {
            return InteractionResult.PASS;
        }
        LiquidCell removed = LiquidFieldManager.remove(level, pos, LiquidVolume.FULL);
        if (removed.empty()) {
            return InteractionResult.PASS;
        }
        CompositionData species = removed.moles().keySet().iterator().next();
        stack.set(ElesoraComponents.COMPOSITION.get(), species);
        level.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 1.0F, 1.0F);
        return InteractionResult.CONSUME;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(level instanceof ServerLevel server)) {
            return InteractionResult.PASS;
        }
        ItemStack stack = context.getItemInHand();
        CompositionData stored = stack.get(ElesoraComponents.COMPOSITION.get());
        if (stored != null && !stored.empty()) {
            return pour(server, pos, stack, stored);
        }
        return fill(server, pos, stack);
    }
}
