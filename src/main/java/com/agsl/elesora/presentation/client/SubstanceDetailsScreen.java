package com.agsl.elesora.presentation.client;

import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.IngredientInventory;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.platform.network.BindingSnapshotPayload;
import com.agsl.elesora.presentation.text.ElementShare;
import com.agsl.elesora.presentation.text.LiquidLayerChips;
import com.agsl.elesora.presentation.text.PartNames;
import com.agsl.elesora.presentation.text.SubstanceNames;
import com.agsl.elesora.presentation.text.SubstanceText;
import com.agsl.elesora.presentation.text.SubstanceView;
import com.mojang.datafixers.util.Either;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public class SubstanceDetailsScreen extends Screen {
    private static final int GRAY = 0xAAAAAA;

    private final ItemStack stack;
    private final CompositionData data;
    private final ContentCell cell;
    private final IngredientInventory inventory;
    private final List<ElementShare> shares;
    private final SubstanceView view;
    private final BindingSnapshotPayload.Entry entry;
    private final List<String> parts;

    public SubstanceDetailsScreen(ItemStack stack) {
        super(Component.translatable("elesora.details.title"));
        this.stack = stack.copy();
        this.data = stack.get(ElesoraComponents.COMPOSITION.get());
        this.cell = stack.get(ElesoraComponents.CONTENT_CELL.get());
        this.inventory = stack.get(ElesoraComponents.INGREDIENT_INVENTORY.get());
        this.entry = BindingTooltip.displayEntryOf(stack);
        this.parts = BindingTooltip.partsOf(stack, entry);
        this.shares = ElementTableState.ready()
                ? ElementShares.of(ElementTableState.table(), data != null && !data.empty()
                ? data.counts() : entry == null ? List.of() : entry.counts()) : List.of();
        LiquidLayerChips layers = ElementTableState.ready() && cell != null && !cell.empty()
                ? LiquidLayerTooltip.of(ElementTableState.table(), cell)
                : new LiquidLayerChips(List.of());
        this.view = SubstanceView.of(shares, parts, layers);
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0x70000000);
        List<Either<FormattedText, TooltipComponent>> elements = new ArrayList<>();
        elements.add(Either.left(Component.translatable("elesora.details.title")));
        for(var line:BindingTooltip.storageLines(stack,8)) elements.add(Either.left(line));
        for(var line:BindingTooltip.acquisitionLines(stack))elements.add(Either.left(line));
        var staticEvidence=BindingTooltip.entryOf(stack);
        var materialWarning=BindingTooltip.materialEvidenceLine(entry==null && BindingTooltip.functionalModelEntry(staticEvidence)?staticEvidence:entry,data);
        if(materialWarning!=null) elements.add(Either.left(materialWarning));
        if (inventory != null) {
            for (Component line : BindingTooltip.ingredientLines(inventory, 5)) {
                elements.add(Either.left(line));
            }
            elements.add(Either.left(Component.translatable("elesora.tooltip.ingredient.basis_unknown")));
            if(stack.has(ElesoraComponents.OWNED_COATING.get()))elements.add(Either.left(Component.translatable("elesora.tooltip.ingredient.coating_unmeasured")));
            if (cell != null || stack.has(ElesoraComponents.FINISH_ASSEMBLY.get()) || stack.has(ElesoraComponents.OWNED_COATING.get())) {
                elements.add(Either.left(Component.translatable("elesora.tooltip.ingredient.separate_parts")));
            }
            DetailsSelection.suppressHint(true);
            try {
                graphics.renderComponentTooltipFromElements(font, elements, width / 2 + 8,
                        height / 2 - 30, stack);
            } finally {
                DetailsSelection.suppressHint(false);
            }
            return;
        }
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (SubstanceNames.has(itemId)) {
            elements.add(Either.left(Component.translatable(SubstanceNames.key(itemId))));
        }
        String formula = data != null && !data.empty() ? data.formula()
                : entry != null ? entry.formula() : "";
        if (!formula.isEmpty() || !shares.isEmpty()) {
            elements.add(Either.left(SubstanceText.formula(formula, shares, 0xFFFFFF)));
        }
        for (String part : parts) {
            elements.add(Either.left(Component.literal(PartNames.line(part))));
        }
        if(BindingTooltip.unknownEntry(entry) && (data==null || data.empty())) elements.add(Either.left(Component.literal("?")));
        if (entry != null && !BindingTooltip.unknownEntry(entry)) {
            elements.add(Either.left(SubstanceText.measured("elesora.tooltip.melting", entry.melting(), GRAY)));
            elements.add(Either.left(SubstanceText.measured("elesora.tooltip.boiling", entry.boiling(), GRAY)));
        }
        if (cell != null && !cell.empty()) {
            for (Component line : BindingTooltip.contentLines(cell, 5)) {
                elements.add(Either.left(line));
            }
        }
        SubstanceView.CompositionForm form = parts.isEmpty() && cell != null && cell.moles().size() > 1
                ? SubstanceView.CompositionForm.MIXTURE : view.compositionForm();
        elements.add(Either.left(Component.translatable(
                "elesora.form." + form.name().toLowerCase())));
        DetailsSelection.suppressHint(true);
        try {
            graphics.renderComponentTooltipFromElements(font, elements, width / 2 + 8,
                    height / 2 - 30, stack);
        } finally {
            DetailsSelection.suppressHint(false);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
