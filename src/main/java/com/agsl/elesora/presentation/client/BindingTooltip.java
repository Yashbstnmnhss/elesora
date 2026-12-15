package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Config;
import com.agsl.elesora.Elesora;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.form.FormMaterializer;
import com.agsl.elesora.materialize.form.FormProperties;
import com.agsl.elesora.materialize.form.FormStructure;
import com.agsl.elesora.materialize.form.FormPropertiesRules;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.platform.network.BindingSnapshotPayload;
import com.agsl.elesora.presentation.text.DetailsHint;
import com.agsl.elesora.presentation.text.ElementShare;
import com.agsl.elesora.presentation.text.LiquidLayerChips;
import com.agsl.elesora.presentation.text.PartNames;
import com.agsl.elesora.presentation.text.SegmentBar;
import com.agsl.elesora.presentation.text.SubstanceNames;
import com.agsl.elesora.presentation.text.SubstanceText;
import com.agsl.elesora.presentation.text.SubstanceView;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.thermo.Phase;
import com.mojang.datafixers.util.Either;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class BindingTooltip {
    private static final int GRAY = 0xAAAAAA;
    private static final int FAINT = 0x555555;
    private static volatile Map<ResourceLocation, BindingSnapshotPayload.Entry> entries = Map.of();
    private static volatile boolean forceDetails;

    private BindingTooltip() {
    }

    public static void accept(BindingSnapshotPayload payload) {
        Map<ResourceLocation, BindingSnapshotPayload.Entry> next = new HashMap<>();
        for (BindingSnapshotPayload.Entry entry : payload.entries()) {
            next.put(entry.id(), entry);
        }
        entries = Map.copyOf(next);
    }

    public static void reset() {
        entries = Map.of();
    }

    public static void forceDetails(boolean value) {
        forceDetails = value;
    }

    static boolean detailsVisible() {
        return forceDetails || Screen.hasShiftDown();
    }

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        if (!Config.TOOLTIP_ENABLED.get()) {
            return;
        }
        ItemStack stack = event.getItemStack();
        BindingSnapshotPayload.Entry entry = FormMaterializer.extract(stack).isPresent()
                ? null : entryOf(stack);
        CompositionData data = stack.get(ElesoraComponents.COMPOSITION.get());
        ContentCell cell = stack.get(ElesoraComponents.CONTENT_CELL.get());
        List<Component> tooltip = event.getToolTip();
        if (entry == null && (data == null || data.empty()) && (cell == null || cell.empty())) {
            return;
        }
        DetailsSelection.remember(stack);
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (SubstanceNames.has(itemId)) {
            tooltip.add(Component.translatable(SubstanceNames.key(itemId))
                    .withStyle(ChatFormatting.WHITE));
        }
        if (entry == null) {
            if (data == null || data.empty()) {
                return;
            }
            List<ElementShare> shares = sharesOf(data, null);
            tooltip.add(SubstanceText.formula(data.formula(), shares, GRAY));
            addCellLines(tooltip, cell);
            if (!detailsVisible()) {
                tooltip.add(Component.translatable("elesora.tooltip.more")
                        .withStyle(ChatFormatting.DARK_GRAY));
                return;
            }
            addFormLines(tooltip, stack, data);
            return;
        }
        List<ElementShare> shares = sharesOf(data, entry);
        String formula = data != null && !data.empty() ? data.formula() : entry.formula();
        if (entry.artifact()) {
            addAssembly(tooltip, entry, formula, shares, cell);
            return;
        }
        if (formula.isEmpty() && shares.isEmpty() && (cell == null || cell.empty())) {
            return;
        }
        tooltip.add(SubstanceText.formula(formula, shares, colorOf(stack, entry)));
        addCellLines(tooltip, cell);
        if (!detailsVisible()) {
            tooltip.add(Component.translatable("elesora.tooltip.more")
                    .withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        addDetails(tooltip, entry, cell);
        if (!entry.parts().isEmpty()) {
            tooltip.add(SubstanceText.labeled("elesora.tooltip.parts",
                    String.join(" / ", entry.parts().stream().map(PartNames::line).toList()),
                    FAINT));
        }
    }

    private static void addFormLines(List<Component> tooltip, ItemStack stack, CompositionData data) {
        FormMaterializer.Materialized materialized = FormMaterializer.extract(stack).orElse(null);
        if (materialized == null || !ElementTableState.ready()) {
            return;
        }
        FormStructure structure = stack.get(ElesoraComponents.STRUCTURE.get());
        FormProperties properties = FormProperties.of(materialized.form(), data,
                ElementTableState.table(), FormPropertiesRules.Holder.get(),
                structure == null ? null : structure.kind());
        tooltip.add(SubstanceText.labeled("elesora.form.tooltip.hardness",
                SubstanceText.number(properties.hardness()), GRAY));
        tooltip.add(SubstanceText.labeled("elesora.form.tooltip.blast",
                SubstanceText.number(properties.blastResistance()), GRAY));
        tooltip.add(SubstanceText.labeled("elesora.form.tooltip.light",
                SubstanceText.number(properties.light()), GRAY));
        tooltip.add(SubstanceText.labeled("elesora.form.tooltip.thermal",
                SubstanceText.number(properties.thermalConductivity()), GRAY));
        tooltip.add(SubstanceText.labeled("elesora.form.tooltip.conductivity",
                SubstanceText.number(properties.conductivity()), GRAY));
        tooltip.add(SubstanceText.labeled("elesora.form.tooltip.flammability",
                SubstanceText.number(properties.flammability()), GRAY));
    }

    private static void addCellLines(List<Component> tooltip, ContentCell cell) {
        if (cell == null || cell.empty()) {
            return;
        }
        LiquidLayerChips layers = LiquidLayerTooltip.of(ElementTableState.table(), cell);
        if (layers.layered()) {
            tooltip.add(SubstanceText.labeled("elesora.tooltip.layers",
                    String.valueOf(layers.chips().size()), GRAY));
        }
    }

    @SubscribeEvent
    public static void onGather(RenderTooltipEvent.GatherComponents event) {
        if (!Config.TOOLTIP_ENABLED.get()) {
            return;
        }
        ItemStack stack = event.getItemStack();
        BindingSnapshotPayload.Entry entry = FormMaterializer.extract(stack).isPresent()
                ? null : entryOf(stack);
        CompositionData data = stack.get(ElesoraComponents.COMPOSITION.get());
        ContentCell cell = stack.get(ElesoraComponents.CONTENT_CELL.get());
        if (entry == null && (data == null || data.empty()) && (cell == null || cell.empty())) {
            return;
        }
        List<Either<FormattedText, TooltipComponent>> elements = event.getTooltipElements();
        if (!detailsVisible()) {
            return;
        }
        List<ElementShare> shares = sharesOf(data, entry);
        LiquidLayerChips layers = cell != null && !cell.empty() && ElementTableState.ready()
                ? LiquidLayerTooltip.of(ElementTableState.table(), cell)
                : new LiquidLayerChips(List.of());
        SubstanceView view = SubstanceView.of(shares, entry == null ? List.of() : entry.parts(),
                layers);
        int index = 2;
        for (SegmentBar bar : view.bars()) {
            elements.add(Math.min(index++, elements.size()), Either.right(bar));
        }
        if (!DetailsSelection.suppressHint()) {
            elements.add(Either.right(DetailsHint.INSTANCE));
        }
    }
    private static void addAssembly(List<Component> tooltip, BindingSnapshotPayload.Entry entry,
                                    String formula, List<ElementShare> shares, ContentCell cell) {
        if (!entry.parts().isEmpty()) {
            tooltip.add(SubstanceText.labeled("elesora.tooltip.assembly",
                    String.join(" · ", entry.parts().stream().map(PartNames::line).toList()), GRAY));
        }
        addCellLines(tooltip, cell);
        if (!detailsVisible()) {
            tooltip.add(Component.translatable("elesora.tooltip.more")
                    .withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        if (!formula.isEmpty() || !shares.isEmpty()) {
            tooltip.add(SubstanceText.labeled("elesora.tooltip.ledger",
                    SubstanceText.formula(formula, shares, GRAY), FAINT));
        }
        addDetails(tooltip, entry, cell);
        if (entry.massUnstable()) {
            tooltip.add(Component.translatable("elesora.tooltip.non_synthesis")
                    .withStyle(ChatFormatting.RED));
        }
    }

    private static void addDetails(List<Component> tooltip, BindingSnapshotPayload.Entry entry,
                                   ContentCell cell) {
        tooltip.add(SubstanceText.measured("elesora.tooltip.mass", entry.mass(), GRAY));
        if (entry.volume() > 0.0F) {
            tooltip.add(SubstanceText.measured("elesora.tooltip.volume", entry.volume(), GRAY));
        }
        tooltip.add(SubstanceText.measured("elesora.tooltip.melting", entry.melting(), GRAY));
        tooltip.add(SubstanceText.measured("elesora.tooltip.boiling", entry.boiling(), GRAY));
        if (cell != null && !cell.empty()) {
            tooltip.add(SubstanceText.measured("elesora.tooltip.volume", cell.volume(), GRAY));
            tooltip.add(SubstanceText.measured("elesora.tooltip.temperature",
                    cell.temperature(), GRAY));
        }
        if (entry.phase() >= 0 && entry.phase() < Phase.values().length) {
            Phase phase = Phase.values()[entry.phase()];
            tooltip.add(SubstanceText.phase(
                    Component.translatable("elesora.phase." + phase.name().toLowerCase()),
                    PaletteHolder.get().phaseColor(phase)));
        } else {
            tooltip.add(SubstanceText.phase(SubstanceText.unknown(), GRAY));
        }
    }

    static BindingSnapshotPayload.Entry entryOf(ItemStack stack) {
        return entries.get(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    private static int colorOf(ItemStack stack, BindingSnapshotPayload.Entry entry) {
        DyedItemColor dyed = stack.get(DataComponents.DYED_COLOR);
        if (dyed != null) {
            return dyed.rgb();
        }
        return entry.color() >= 0 ? entry.color() : GRAY;
    }

    private static List<ElementShare> sharesOf(CompositionData data,
                                               BindingSnapshotPayload.Entry entry) {
        if (!ElementTableState.ready()) {
            return List.of();
        }
        List<ElementCount> counts = data != null && !data.empty() ? data.counts()
                : entry == null ? List.of() : entry.counts();
        return ElementShares.of(ElementTableState.table(), counts);
    }
}
