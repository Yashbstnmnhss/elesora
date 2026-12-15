package com.agsl.elesora.presentation.client;

import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.platform.network.BindingSnapshotPayload;
import com.agsl.elesora.presentation.text.ElementShare;
import com.agsl.elesora.presentation.text.LiquidLayerChips;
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
    private final List<ElementShare> shares;
    private final SubstanceView view;
    private final BindingSnapshotPayload.Entry entry;

    public SubstanceDetailsScreen(ItemStack stack) {
        super(Component.translatable("elesora.details.title"));
        this.stack = stack.copy();
        this.data = stack.get(ElesoraComponents.COMPOSITION.get());
        this.cell = stack.get(ElesoraComponents.CONTENT_CELL.get());
        this.shares = ElementTableState.ready() && data != null && !data.empty()
                ? ElementShares.of(ElementTableState.table(), data.counts())
                : List.of();
        LiquidLayerChips layers = ElementTableState.ready() && cell != null && !cell.empty()
                ? LiquidLayerTooltip.of(ElementTableState.table(), cell)
                : new LiquidLayerChips(List.of());
        this.entry = BindingTooltip.entryOf(stack);
        this.view = SubstanceView.of(shares, entry == null ? List.of() : entry.parts(), layers);
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0x70000000);
        List<Either<FormattedText, TooltipComponent>> elements = new ArrayList<>();
        elements.add(Either.left(Component.translatable("elesora.details.title")));
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (SubstanceNames.has(itemId)) {
            elements.add(Either.left(Component.translatable(SubstanceNames.key(itemId))));
        }
        String formula = data != null && !data.empty() ? data.formula()
                : entry != null ? entry.formula() : "";
        elements.add(Either.left(SubstanceText.formula(formula, shares, 0xFFFFFF)));
        if (cell != null && !cell.empty()) {
            elements.add(Either.left(SubstanceText.measured("elesora.tooltip.volume",
                    cell.volume(), GRAY)));
            elements.add(Either.left(SubstanceText.measured("elesora.tooltip.temperature",
                    cell.temperature(), GRAY)));
        }
        elements.add(Either.left(Component.translatable(
                "elesora.form." + view.compositionForm().name().toLowerCase())));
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
