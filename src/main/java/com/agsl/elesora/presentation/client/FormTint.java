package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.content.ModBlocks;
import com.agsl.elesora.content.ModItems;
import com.agsl.elesora.materialize.form.FormBlockEntity;
import com.agsl.elesora.presentation.SubstanceTint;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class FormTint {
    private FormTint() {
    }

    @SubscribeEvent
    public static void itemColors(RegisterColorHandlersEvent.Item event) {
        event.register(FormTint::itemColor, ModItems.formItems());
        event.register(FormTint::itemColor, ModBlocks.formBlockItems());
    }

    @SubscribeEvent
    public static void blockColors(RegisterColorHandlersEvent.Block event) {
        event.register(FormTint::blockColor, ModBlocks.formBlocks());
    }

    private static int itemColor(ItemStack stack, int tintIndex) {
        if (tintIndex != 0) {
            return -1;
        }
        CompositionData data = stack.get(ElesoraComponents.COMPOSITION.get());
        if (data == null || data.empty()) {
            return opaque(SubstanceTint.NEUTRAL);
        }
        return tint(data);
    }

    private static int blockColor(BlockState state, BlockAndTintGetter level, BlockPos pos, int tintIndex) {
        if (tintIndex != 0 || level == null || pos == null) {
            return -1;
        }
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof FormBlockEntity form) || form.composition().empty()) {
            return opaque(SubstanceTint.NEUTRAL);
        }
        return tint(form.composition());
    }

    private static int tint(CompositionData data) {
        ElementTable table = ElementTableState.table();
        if (table == null || table.elements().isEmpty()) {
            return opaque(SubstanceTint.NEUTRAL);
        }
        return opaque(SubstanceTint.of(table, data.counts()));
    }

    private static int opaque(int rgb) {
        return 0xFF000000 | (rgb & 0xFFFFFF);
    }
}
