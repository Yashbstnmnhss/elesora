package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.binding.CompositionData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public class VialItem extends Item implements ContentCarrier {
    public VialItem(Properties properties) {
        super(properties);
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
        ContentCell cell = stack.get(ElesoraComponents.CONTENT_CELL.get());
        if ((stored != null && !stored.empty()) || (cell != null && !cell.empty())) {
            return LiquidCarrier.pour(server, pos, stack);
        }
        return LiquidCarrier.fill(server, pos, stack);
    }
}
