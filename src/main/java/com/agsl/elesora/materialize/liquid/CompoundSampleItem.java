package com.agsl.elesora.materialize.liquid;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.materialize.PlayerFluidExchange;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.binding.CompositionData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public class CompoundSampleItem extends Item implements ContentCarrier {
    public CompoundSampleItem(Properties properties) {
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
        if (context.getItemInHand().getCount() != 1 || !server.hasChunkAt(pos)
                || context.getItemInHand().has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
            return InteractionResult.FAIL;
        }
        if (!FluidServerRuntime.active(server)) {
            NativeLiquidBridge.prepareInteraction(server, pos);
        }
        if (server.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity) {
            return PlayerFluidExchange.fromBlock(server, server.getChunkAt(pos), context.getPlayer(),
                    ElesoraComponents.EXCHANGES.get(), context.getItemInHand(), () -> exchange(context, server, pos));
        }
        return PlayerFluidExchange.execute(server, context.getPlayer(), context.getHand(),
                () -> exchange(context, server, pos));
    }

    private InteractionResult exchange(UseOnContext context, ServerLevel server, BlockPos pos) {
        ItemStack stack = context.getItemInHand();
        CompositionData stored = stack.get(ElesoraComponents.COMPOSITION.get());
        ContentCell cell = stack.get(ElesoraComponents.CONTENT_CELL.get());
        if ((stored != null && !stored.empty()) || (cell != null && !cell.empty())) {
            return LiquidCarrier.pour(server, pos, stack);
        }
        double localY = context.getClickLocation().y - pos.getY();
        ContentCell taken = LiquidAccess.takeLayer(server, pos, localY,
                LiquidVolume.FULL, false);
        if (!taken.empty()) {
            stack.set(ElesoraComponents.COMPOSITION.get(), LiquidCarrier.sampleOf(taken));
            stack.set(ElesoraComponents.CONTENT_CELL.get(), taken);
            server.playSound(null, pos, SoundEvents.BOTTLE_FILL,
                    SoundSource.BLOCKS, 1.0F, 1.0F);
            return InteractionResult.CONSUME;
        }
        return LiquidCarrier.fill(server, pos, stack);
    }
}
