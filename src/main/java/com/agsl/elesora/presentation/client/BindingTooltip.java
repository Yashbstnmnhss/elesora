package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Config;
import com.agsl.elesora.Elesora;
import com.agsl.elesora.ElesoraComponents;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.platform.network.BindingSnapshotPayload;
import com.agsl.elesora.thermo.Phase;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class BindingTooltip {
    private static volatile Map<ResourceLocation, BindingSnapshotPayload.Entry> entries = Map.of();

    private BindingTooltip() {
    }

    public static void accept(BindingSnapshotPayload payload) {
        Map<ResourceLocation, BindingSnapshotPayload.Entry> next = new HashMap<>();
        for (BindingSnapshotPayload.Entry entry : payload.entries()) {
            next.put(entry.id(), entry);
        }
        entries = Map.copyOf(next);
    }

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        if (!Config.TOOLTIP_ENABLED.get()) {
            return;
        }
        ItemStack stack = event.getItemStack();
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        BindingSnapshotPayload.Entry entry = entries.get(id);
        if (entry == null) {
            return;
        }
        CompositionData data = stack.get(ElesoraComponents.COMPOSITION.get());
        String formula = data != null && !data.empty() ? data.formula() : entry.formula();
        List<Component> tooltip = event.getToolTip();
        if (entry.artifact()) {
            addAssembly(tooltip, entry, formula);
            return;
        }
        if (formula.isEmpty()) {
            return;
        }
        int color = entry.color();
        DyedItemColor dyed = stack.get(DataComponents.DYED_COLOR);
        if (dyed != null) {
            color = dyed.rgb();
        }
        int chosenColor = color;
        Component formulaLine = Component.translatable("elesora.tooltip.formula", formula);
        tooltip.add(chosenColor >= 0
                ? formulaLine.copy().withStyle(style -> style.withColor(chosenColor & 0xFFFFFF))
                : formulaLine.copy().withStyle(ChatFormatting.GRAY));
        if (!Screen.hasShiftDown()) {
            tooltip.add(Component.translatable("elesora.tooltip.more")
                    .withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        addDetails(tooltip, entry);
        if (!entry.parts().isEmpty()) {
            tooltip.add(Component.translatable("elesora.tooltip.parts",
                    String.join(" / ", entry.parts())).withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    private static void addAssembly(List<Component> tooltip, BindingSnapshotPayload.Entry entry, String formula) {
        if (!entry.parts().isEmpty()) {
            tooltip.add(Component.translatable("elesora.tooltip.assembly",
                    String.join(" · ", entry.parts())).withStyle(ChatFormatting.GRAY));
        }
        if (!Screen.hasShiftDown()) {
            tooltip.add(Component.translatable("elesora.tooltip.more")
                    .withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        if (!formula.isEmpty()) {
            tooltip.add(Component.translatable("elesora.tooltip.ledger", formula)
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        addDetails(tooltip, entry);
        if (entry.massUnstable()) {
            tooltip.add(Component.translatable("elesora.tooltip.non_synthesis")
                    .withStyle(ChatFormatting.RED));
        }
    }

    private static void addDetails(List<Component> tooltip, BindingSnapshotPayload.Entry entry) {
        tooltip.add(Component.translatable("elesora.tooltip.mass",
                String.format("%.1f", entry.mass())).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("elesora.tooltip.melting",
                Math.round(entry.melting())).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("elesora.tooltip.boiling",
                Math.round(entry.boiling())).withStyle(ChatFormatting.GRAY));
        if (entry.phase() >= 0 && entry.phase() < Phase.values().length) {
            tooltip.add(Component.translatable("elesora.tooltip.phase",
                            Component.translatable("elesora.phase."
                                    + Phase.values()[entry.phase()].name().toLowerCase()))
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
