package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Config;
import com.agsl.elesora.Elesora;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.IngredientInventory;
import com.agsl.elesora.materialize.form.FormMaterializer;
import com.agsl.elesora.materialize.form.FormProperties;
import com.agsl.elesora.materialize.form.FormStructure;
import com.agsl.elesora.materialize.form.FormPropertiesRules;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.platform.network.BindingSnapshotPayload;
import com.agsl.elesora.presentation.text.DetailsHint;
import com.agsl.elesora.presentation.text.ContentLedger;
import com.agsl.elesora.presentation.text.FireworkPalettes;
import com.agsl.elesora.presentation.text.ElementShare;
import com.agsl.elesora.presentation.text.LiquidLayerChips;
import com.agsl.elesora.presentation.text.PartNames;
import com.agsl.elesora.presentation.text.SegmentBar;
import com.agsl.elesora.presentation.text.SubstanceNames;
import com.agsl.elesora.presentation.text.SubstanceParts;
import com.agsl.elesora.presentation.text.SubstanceText;
import com.agsl.elesora.presentation.text.SubstanceView;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.thermo.Phase;
import com.mojang.datafixers.util.Either;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.math.BigInteger;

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
        IngredientInventory inventory = stack.get(ElesoraComponents.INGREDIENT_INVENTORY.get());
        if (inventory != null) {
            DetailsSelection.remember(stack);
            event.getToolTip().addAll(ingredientLines(inventory, detailsVisible() ? 3 : 0));
            if (detailsVisible()) {
                event.getToolTip().add(Component.translatable("elesora.tooltip.ingredient.basis_unknown")
                        .withStyle(ChatFormatting.DARK_GRAY));
                if (stack.has(ElesoraComponents.CONTENT_CELL.get())
                        || stack.has(ElesoraComponents.FINISH_ASSEMBLY.get())) {
                    event.getToolTip().add(Component.translatable("elesora.tooltip.ingredient.separate_parts")
                            .withStyle(ChatFormatting.DARK_GRAY));
                }
                event.getToolTip().add(Component.translatable("elesora.tooltip.ingredient.crafting_blocked")
                        .withStyle(ChatFormatting.DARK_GRAY));
            } else {
                event.getToolTip().add(Component.translatable("elesora.tooltip.more")
                        .withStyle(ChatFormatting.DARK_GRAY));
            }
            return;
        }
        BindingSnapshotPayload.Entry entry = displayEntryOf(stack);
        CompositionData data = stack.get(ElesoraComponents.COMPOSITION.get());
        ContentCell cell = stack.get(ElesoraComponents.CONTENT_CELL.get());
        List<String> parts = partsOf(stack, entry);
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
                addCellLines(tooltip, cell);
                if (!detailsVisible()) {
                    tooltip.add(Component.translatable("elesora.tooltip.more")
                            .withStyle(ChatFormatting.DARK_GRAY));
                }
                return;
            }
            List<ElementShare> shares = sharesOf(data, null);
            tooltip.add(SubstanceText.formula(data.formula(), shares, GRAY));
            addCellLines(tooltip, cell);
            if (!detailsVisible()) {
                addPartsSummary(tooltip, parts);
                tooltip.add(Component.translatable("elesora.tooltip.more")
                        .withStyle(ChatFormatting.DARK_GRAY));
                return;
            }
            addFormLines(tooltip, stack, data);
            return;
        }
        List<ElementShare> shares = sharesOf(data, entry);
        String formula = data != null && !data.empty() ? data.formula() : entry.formula();
        if (entry.artifact() || stack.has(ElesoraComponents.FINISH_ASSEMBLY.get())) {
            addAssembly(tooltip, entry, parts, formula, shares, cell);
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
        addDetails(tooltip, entry);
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
        if (detailsVisible()) {
            int height = Minecraft.getInstance().getWindow().getGuiScaledHeight();
            tooltip.addAll(contentLines(cell, height < 180 ? 1 : 3));
        }
    }

    static List<Component> ingredientLines(IngredientInventory inventory, int limit) {
        List<Component> lines = new ArrayList<>();
        int total = inventory.parts().stream().mapToInt(part -> part.entries().size()).sum();
        lines.add(Component.translatable("elesora.tooltip.ingredient.count", total)
                .withStyle(ChatFormatting.GRAY));
        int index = 0;
        for (var part : inventory.parts()) {
            for (var entry : part.entries()) {
                if (index >= limit) {
                    break;
                }
                String source = clipped(PartNames.label(part.source().toString()), 10);
                var amount = entry.amount();
                String value = amount.denominator().equals(BigInteger.ONE)
                        ? amount.numerator().toString() : amount.numerator() + "/" + amount.denominator();
                Component line = Component.translatable("elesora.tooltip.ingredient.entry", ++index,
                        clipped(value, 20), source);
                lines.add(fitIngredientLine(line));
            }
            if (index >= limit) {
                break;
            }
        }
        if (limit > 0 && total > index) {
            lines.add(Component.translatable("elesora.tooltip.ingredient.more", total - index)
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        return List.copyOf(lines);
    }

    private static String clipped(String value, int max) {
        return value.codePointCount(0, value.length()) <= max ? value
                : value.substring(0, value.offsetByCodePoints(0, max - 1)) + "…";
    }

    private static Component fitIngredientLine(Component value) {
        var minecraft = Minecraft.getInstance();
        int width = Math.max(0, Math.min(156, minecraft.getWindow().getGuiScaledWidth() - 24));
        String text = value.getString();
        if (minecraft.font.width(text) <= width) {
            return Component.literal(text).withStyle(ChatFormatting.GRAY);
        }
        while (!text.isEmpty() && minecraft.font.width(text + "…") > width) {
            text = text.substring(0, text.offsetByCodePoints(text.length(), -1));
        }
        return Component.literal(minecraft.font.width("…") <= width ? text + "…" : "")
                .withStyle(ChatFormatting.GRAY);
    }

    static List<Component> contentLines(ContentCell cell, int limit) {
        if (cell == null || cell.empty()) {
            return List.of();
        }
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("elesora.tooltip.content.count", cell.moles().size())
                .withStyle(ChatFormatting.GRAY));
        int index = 0;
        for (var entry : ContentLedger.entries(cell, limit)) {
            String formula = entry.formula().isEmpty() ? "?" : entry.formula();
            int max = 14;
            if (formula.codePointCount(0, formula.length()) > max) {
                formula = formula.substring(0, formula.offsetByCodePoints(0, max - 1)) + "…";
            }
            lines.add(Component.translatable("elesora.tooltip.content.species", ++index, formula,
                    ContentLedger.amount(entry.amount())).withStyle(ChatFormatting.GRAY));
        }
        int remaining = cell.moles().size() - index;
        if (remaining > 0) {
            lines.add(Component.translatable("elesora.tooltip.content.more", remaining)
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        lines.add(SubstanceText.measured("elesora.tooltip.volume", cell.volume(), GRAY));
        lines.add(SubstanceText.measured("elesora.tooltip.temperature", cell.temperature(), GRAY));
        return List.copyOf(lines);
    }

    @SubscribeEvent
    public static void onGather(RenderTooltipEvent.GatherComponents event) {
        if (!Config.TOOLTIP_ENABLED.get()) {
            return;
        }
        ItemStack stack = event.getItemStack();
        if (detailsVisible()) {
            List<Either<FormattedText, TooltipComponent>> elements = event.getTooltipElements();
            int index = 1;
            for (var badge : DomainTooltips.of(stack)) {
                elements.add(Math.min(index++, elements.size()), Either.right(badge));
            }
            Fireworks fireworks = stack.get(DataComponents.FIREWORKS);
            FireworkExplosion star = stack.get(DataComponents.FIREWORK_EXPLOSION);
            List<FireworkExplosion> explosions = fireworks != null ? fireworks.explosions()
                    : star != null ? List.of(star) : List.of();
            int shown = Math.min(2, explosions.size());
            for (var palette : FireworkPalettes.of(fireworks, star, 2)) {
                elements.add(Math.min(index++, elements.size()), Either.right(palette));
            }
            if (shown < explosions.size()) {
                elements.add(Math.min(index, elements.size()), Either.left(Component.translatable(
                        "elesora.tooltip.firework.more", explosions.size() - shown)));
            }
        }
        if (stack.has(ElesoraComponents.INGREDIENT_INVENTORY.get())) {
            if (detailsVisible() && !DetailsSelection.suppressHint()) {
                event.getTooltipElements().add(Either.right(DetailsHint.INSTANCE));
            }
            return;
        }
        BindingSnapshotPayload.Entry entry = displayEntryOf(stack);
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
        SubstanceView view = SubstanceView.of(shares, partsOf(stack, entry),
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
                                    List<String> parts, String formula, List<ElementShare> shares, ContentCell cell) {
        if (!detailsVisible()) {
            addPartsSummary(tooltip, parts);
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
        addDetails(tooltip, entry);
        if (entry.massUnstable()) {
            tooltip.add(Component.translatable("elesora.tooltip.non_synthesis")
                    .withStyle(ChatFormatting.RED));
        }
    }

    private static void addPartsSummary(List<Component> tooltip, List<String> parts) {
        if (parts.isEmpty()) {
            return;
        }
        String summary = String.join(" · ", parts.stream().limit(3).map(PartNames::role).toList());
        if (parts.size() > 3) {
            summary += " +" + (parts.size() - 3);
        }
        tooltip.add(SubstanceText.labeled("elesora.tooltip.assembly", summary, GRAY));
    }

    private static void addDetails(List<Component> tooltip, BindingSnapshotPayload.Entry entry) {
        Component mass = SubstanceText.measured("elesora.tooltip.mass", entry.mass(), GRAY);
        if (entry.volume() > 0.0F) {
            Component volume = SubstanceText.measured("elesora.tooltip.volume", entry.volume(), GRAY);
            Component combined = Component.empty().append(mass).append("  ·  ").append(volume);
            Minecraft minecraft = Minecraft.getInstance();
            int available = Math.max(0, Math.min(156, minecraft.getWindow().getGuiScaledWidth() - 24));
            if (minecraft.font.width(combined) <= available) {
                tooltip.add(combined);
            } else {
                tooltip.add(mass);
                tooltip.add(volume);
            }
        } else {
            tooltip.add(mass);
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

    static BindingSnapshotPayload.Entry displayEntryOf(ItemStack stack) {
        boolean fireworkType = FireworkView.of(BuiltInRegistries.ITEM.getKey(stack.getItem())) != null;
        return FormMaterializer.extract(stack).isPresent() || stack.has(DataComponents.POTION_CONTENTS)
                || stack.has(DataComponents.FIREWORKS) || stack.has(DataComponents.FIREWORK_EXPLOSION)
                || stack.has(DataComponents.FOOD) || stack.has(ElesoraComponents.INGREDIENT_INVENTORY.get())
                || fireworkType
                ? null : entryOf(stack);
    }

    static List<String> partsOf(ItemStack stack, BindingSnapshotPayload.Entry entry) {
        return SubstanceParts.of(stack.get(ElesoraComponents.FINISH_ASSEMBLY.get()),
                entry == null ? List.of() : entry.parts());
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
