package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.content.ModItems;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.FluidProperties;
import com.agsl.elesora.materialize.liquid.world.WaterSpecies;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

import java.util.Map;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class FluidItemTint {
    private FluidItemTint() {
    }

    @SubscribeEvent
    public static void itemColors(RegisterColorHandlersEvent.Item event) {
        event.register(FluidItemTint::milkColor, ModItems.MILK_BUCKET.get());
    }

    private static int milkColor(ItemStack stack, int tintIndex) {
        if (tintIndex != 1) {
            return -1;
        }
        return 0xFF000000 | (fluidTint(stack) & 0xFFFFFF);
    }

    private static int fluidTint(ItemStack stack) {
        ElementTable table = ElementTableState.table();
        ContentCell cell = stack.get(ElesoraComponents.CONTENT_CELL.get());
        if (table != null && cell != null && !cell.empty()) {
            for (String role : FluidRules.get().anchors().keySet()) {
                FluidRules.Anchor anchor = FluidRules.get().anchor(role);
                if (anchor == null) {
                    continue;
                }
                ResourceLocation item = ResourceLocation.tryParse(anchor.item());
                if (item == null) {
                    continue;
                }
                CompositionData species = WaterSpecies.fromItem(item, table);
                if (!species.empty() && cell.moles().containsKey(species)) {
                    return anchor.tint();
                }
            }
            FluidContent content = new FluidContent(cell.moles(), cell.temperature());
            return FluidProperties.of(table, content).tint();
        }
        FluidRules.Anchor milk = FluidRules.get().anchor("milk");
        return milk == null ? 0xFFFFFF : milk.tint();
    }
}
