package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Config;
import com.agsl.elesora.Elesora;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.trait.TraitValue;
import com.agsl.elesora.binding.IngredientInventory;
import com.agsl.elesora.binding.CraftingWitness;
import com.agsl.elesora.binding.query.NativeStorageContents;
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

    static List<Component> acquisitionLines(ItemStack stack) {
        var result=new ArrayList<Component>();
        var acquired=stack.get(ElesoraComponents.BIOLOGICAL_ACQUISITION.get());
        if(acquired!=null)result.add(Component.translatable("elesora.tooltip.acquisition",acquired.source().toString(),acquired.action()).withStyle(ChatFormatting.GRAY));
        var coating=stack.get(ElesoraComponents.COATING_ACQUISITION.get());
        if(coating!=null)result.add(Component.translatable("elesora.tooltip.coating_acquisition",coating.source().toString()).withStyle(ChatFormatting.GRAY));
        return result;
    }

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        if (!Config.TOOLTIP_ENABLED.get()) {
            return;
        }
        ItemStack stack = event.getItemStack();
        event.getToolTip().addAll(acquisitionLines(stack));
        var storage=storageLines(stack,detailsVisible()?5:0);
        if(!storage.isEmpty()) {
            DetailsSelection.remember(stack);
            event.getToolTip().addAll(storage);
        }
        IngredientInventory inventory = stack.get(ElesoraComponents.INGREDIENT_INVENTORY.get());
        if (inventory != null) {
            DetailsSelection.remember(stack);
            event.getToolTip().addAll(ingredientLines(inventory, detailsVisible() ? 3 : 0));
            if(stack.has(ElesoraComponents.OWNED_COATING.get()))event.getToolTip().add(Component.translatable("elesora.tooltip.ingredient.coating_unmeasured").withStyle(ChatFormatting.YELLOW));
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
        var witness = craftingWitness(stack);
        if (witness != null) {
            DetailsSelection.remember(stack);
            event.getToolTip().addAll(witnessLines(witness, detailsVisible() ? 6 : 0));
        }
        BindingSnapshotPayload.Entry entry = displayEntryOf(stack);
        CompositionData data = stack.get(ElesoraComponents.COMPOSITION.get());
        ContentCell cell = stack.get(ElesoraComponents.CONTENT_CELL.get());
        List<String> parts = partsOf(stack, entry);
        List<Component> tooltip = event.getToolTip();
        var staticEvidence=entryOf(stack);
        if(entry==null && functionalModelEntry(staticEvidence) && (data==null || data.empty())) {
            var warning=materialEvidenceLine(staticEvidence,data);
            if(warning!=null) tooltip.add(warning);
        }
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
        if ("PARTIAL_CONTAINER_REFERENCE".equals(entry.materialEvidence())) {
            tooltip.add(Component.translatable("elesora.tooltip.material.partial").withStyle(ChatFormatting.YELLOW));
            addPartsSummary(tooltip, parts);
            if (detailsVisible()) addTraitDetails(tooltip,entry);
            return;
        }
        var materialWarning=materialEvidenceLine(entry,data);
        if(materialWarning!=null) tooltip.add(materialWarning);
        if(unknownEntry(entry) && (data==null || data.empty()) && (cell==null || cell.empty())) {
            tooltip.add(Component.literal("?").withStyle(ChatFormatting.GRAY));
            return;
        }
        List<ElementShare> shares = sharesOf(data, entry);
        String formula = data != null && !data.empty() ? data.formula() : entry.formula();
        if (entry.artifact() || stack.has(ElesoraComponents.FINISH_ASSEMBLY.get())) {
            addAssembly(tooltip, entry, parts, formula, shares, cell);
            if (snapshotTraitsVisible(stack, data, cell)) {
                addTraitDetails(tooltip, entry);
            }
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
        if (snapshotTraitsVisible(stack, data, cell)) {
            addTraitDetails(tooltip, entry);
        }
    }

    static Component materialEvidenceLine(BindingSnapshotPayload.Entry entry,CompositionData data) {
        if(entry==null || data!=null && !data.empty()) return null;
        String label=switch(entry.materialEvidence()) {
            case "ACQUISITION_ONLY" -> "elesora.tooltip.material.provisional";
            case "PROVISIONAL_DEPENDENCY" -> "elesora.tooltip.material.provisional_dependency";
            case "DECLARED_FUNCTIONAL_MODEL", "RECIPE_FUNCTIONAL_MODEL", "ASSEMBLY_FUNCTIONAL_MODEL" -> "elesora.tooltip.material.functional_model";
            case "REPAIR_MATRIX_ONLY" -> "elesora.tooltip.material.repair_matrix";
            case "REPLICA_COMMON_SUPPORT" -> "elesora.tooltip.material.common_support";
            case "PARTIAL_CONTAINER_REFERENCE" -> "elesora.tooltip.material.partial";
            case "UNRESOLVED" -> "elesora.tooltip.material.unresolved";
            case "FEATURE_DISABLED" -> "elesora.tooltip.material.feature_disabled";
            default -> "";
        };
        return label.isEmpty()?null:Component.translatable(label).withStyle(ChatFormatting.YELLOW);
    }

    static boolean functionalModelEntry(BindingSnapshotPayload.Entry entry) {
        return entry!=null && ("DECLARED_FUNCTIONAL_MODEL".equals(entry.materialEvidence())
                || "RECIPE_FUNCTIONAL_MODEL".equals(entry.materialEvidence()) || "ASSEMBLY_FUNCTIONAL_MODEL".equals(entry.materialEvidence()));
    }

    static boolean unknownEntry(BindingSnapshotPayload.Entry entry) {
        return entry!=null && ("UNRESOLVED".equals(entry.materialEvidence()) || "FEATURE_DISABLED".equals(entry.materialEvidence()));
    }

    static List<Component> storageLines(ItemStack stack,int limit) {
        var actual=NativeStorageContents.of(stack);
        if(actual.isEmpty()) return List.of();
        var lines=new ArrayList<Component>();
        lines.add(Component.translatable("elesora.tooltip.storage.separate",actual.size()).withStyle(ChatFormatting.YELLOW));
        actual.stream().limit(Math.max(0,limit)).forEach(held->lines.add(Component.translatable(
                "elesora.tooltip.storage.stack",held.count(),PartNames.label(held.item().toString())).withStyle(ChatFormatting.GRAY)));
        if(limit>0 && actual.size()>limit) lines.add(Component.translatable("elesora.tooltip.storage.remaining",actual.size()-limit)
                .withStyle(ChatFormatting.DARK_GRAY));
        return List.copyOf(lines);
    }

    private static boolean snapshotTraitsVisible(ItemStack stack, CompositionData data, ContentCell cell) {
        return detailsVisible() && (data == null || data.empty()) && (cell == null || cell.empty())
                && !stack.has(ElesoraComponents.FINISH_ASSEMBLY.get());
    }

    private static String traitValue(TraitValue value) {
        return switch (value) {
            case TraitValue.Symbol symbol -> symbol.value().toString();
            case TraitValue.Scalar scalar -> Double.toString(scalar.value());
            case TraitValue.Vector vector -> vector.values().toString();
        };
    }

    private static void addTraitDetails(List<Component> tooltip, BindingSnapshotPayload.Entry entry) {
        entry.identity().traits().values().forEach((key, value) -> tooltip.add(Component.translatable(
                "elesora.tooltip.trait", key.toString(), traitValue(value)).withStyle(ChatFormatting.GRAY)));
        for (var part : entry.partIdentities()) {
            String label = PartNames.label(part.role()) + " " + PartNames.label(part.source()) + " ×" + part.count()
                    + (part.denominator() == 1 ? "" : "/" + part.denominator());
            Component name = part.witness() ? Component.translatable("elesora.tooltip.trait_witness", label)
                    : Component.literal(label);
            if (part.identity().isEmpty()) {
                tooltip.add(Component.translatable("elesora.tooltip.trait_part_unknown", name).withStyle(ChatFormatting.DARK_GRAY));
                continue;
            }
            part.identity().get().traits().values().forEach((key, value) -> tooltip.add(Component.translatable(
                    "elesora.tooltip.trait_part", name, key.toString(), traitValue(value)).withStyle(ChatFormatting.GRAY)));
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
        if (detailsVisible()) {
            int height = Minecraft.getInstance().getWindow().getGuiScaledHeight();
            tooltip.addAll(contentLines(cell, height < 180 ? 1 : 3));
        }
    }

    static CraftingWitness craftingWitness(ItemStack stack) {
        var witness = stack.get(ElesoraComponents.CRAFTING_WITNESS.get());
        return witness != null && witness.output().equals(BuiltInRegistries.ITEM.getKey(stack.getItem())) ? witness : null;
    }

    static List<Component> witnessLines(CraftingWitness witness, int limit) {
        var lines = new ArrayList<Component>();
        lines.add(Component.translatable("elesora.tooltip.witness.summary", witness.inputs().size(), witness.outputCount())
                .withStyle(ChatFormatting.YELLOW));
        if (limit <= 0) {
            return List.copyOf(lines);
        }
        lines.add(Component.translatable("elesora.tooltip.witness.unquantified").withStyle(ChatFormatting.DARK_GRAY));
        int index = 0;
        for (var observation : witness.outputObservations()) {
            if (index >= limit) break;
            lines.add(fitIngredientLine(Component.translatable("elesora.tooltip.witness.observation",
                    observation.key(), clipped(observation.value(), 38)).withStyle(ChatFormatting.GRAY)));
            index++;
        }
        for (var part : witness.inputs()) {
            if (index++ >= limit) {
                break;
            }
            lines.add(fitIngredientLine(Component.translatable("elesora.tooltip.witness.input", part.count(),
                    PartNames.label(part.item().toString()),
                    Component.translatable("elesora.tooltip.witness." + part.evidence().name().toLowerCase(java.util.Locale.ROOT)))));
        }
        for (var inferred : witness.inferredTraits().values().entrySet()) {
            if (index++ >= limit) {
                break;
            }
            String value = inferred.getValue() instanceof TraitValue.Symbol symbol ? PartNames.label(symbol.value().toString())
                    : inferred.getValue().key();
            lines.add(fitIngredientLine(Component.translatable("elesora.tooltip.witness.trait", inferred.getKey().getPath(),
                    clipped(value,24)).withStyle(ChatFormatting.GRAY)));
        }
        for (var part : witness.returns()) {
            if (index++ >= limit) {
                break;
            }
            lines.add(fitIngredientLine(Component.translatable("elesora.tooltip.witness.return", part.count(),
                    PartNames.label(part.item().toString()))));
        }
        return List.copyOf(lines);
    }

    static List<Component> ingredientLines(IngredientInventory inventory, int limit) {
        List<Component> lines = new ArrayList<>();
        int total = inventory.parts().stream().mapToInt(part -> part.entries().size()).sum();
        lines.add(Component.translatable("elesora.tooltip.ingredient.count", total)
                .withStyle(ChatFormatting.GRAY));
        if (!inventory.pools().isEmpty()) {
            var mass = inventory.poolMassPerItem();
            String amount = mass.denominator().equals(BigInteger.ONE) ? mass.numerator().toString()
                    : mass.numerator() + "/" + mass.denominator();
            lines.add(fitIngredientLine(Component.translatable("elesora.tooltip.ingredient.pool_mass",
                    clipped(amount, 20), inventory.pools().size()).withStyle(ChatFormatting.YELLOW)));
        }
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
                if (!entry.traits().values().isEmpty()) {
                    var trait = entry.traits().values().entrySet().iterator().next();
                    var observed = trait.getValue() instanceof TraitValue.Symbol symbol ? PartNames.label(symbol.value().toString())
                            : trait.getValue().key();
                    lines.add(fitIngredientLine(Component.translatable("elesora.tooltip.witness.trait",
                            trait.getKey().getPath(), clipped(observed, 24)).withStyle(ChatFormatting.GRAY)));
                }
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
        if (entry.massUnstable()) {
            tooltip.add(Component.translatable("elesora.tooltip.non_synthesis")
                    .withStyle(ChatFormatting.RED));
        }
    }

    static BindingSnapshotPayload.Entry entryOf(ItemStack stack) {
        return entries.get(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    static BindingSnapshotPayload.Entry displayEntryOf(ItemStack stack) {
        var staticEntry=entryOf(stack);
        if (unknownEntry(staticEntry) && !stack.has(ElesoraComponents.COMPOSITION.get())
                && !stack.has(ElesoraComponents.CONTENT_CELL.get()) && craftingWitness(stack)==null) return staticEntry;
        boolean fireworkType = FireworkView.of(BuiltInRegistries.ITEM.getKey(stack.getItem())) != null;
        return FormMaterializer.extract(stack).isPresent() || stack.has(DataComponents.POTION_CONTENTS)
                || stack.has(DataComponents.FIREWORKS) || stack.has(DataComponents.FIREWORK_EXPLOSION)
                || stack.has(DataComponents.FOOD) || stack.has(ElesoraComponents.INGREDIENT_INVENTORY.get())
                || fireworkType
                ? null : entryOf(stack);
    }

    static List<String> partsOf(ItemStack stack, BindingSnapshotPayload.Entry entry) {
        var witness = craftingWitness(stack);
        if (witness != null && !stack.has(ElesoraComponents.FINISH_ASSEMBLY.get())) {
            return witness.inputs().stream().map(part -> part.item() + " ×" + part.count()).toList();
        }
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
