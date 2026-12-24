package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.content.ModItems;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.LiquidLayers;
import com.agsl.elesora.platform.network.BindingSnapshotPayload;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class SampleTooltipProbe {
    private static int ticks;
    private static ItemStack stack;
    private static boolean details;
    private static String tooltipShot = "sample_tooltip.png";
    private static String detailsShot = "sample_details.png";

    private SampleTooltipProbe() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (System.getenv("ELESORA_SAMPLE_SCENE") == null
                && System.getenv("ELESORA_COMPOSITE_SCENE") == null) {
            return;
        }
        tooltipShot = System.getenv("ELESORA_COMPOSITE_SCENE") != null
                ? "composite_tooltip.png" : "sample_tooltip.png";
        detailsShot = System.getenv("ELESORA_COMPOSITE_SCENE") != null
                ? "composite_details.png" : "sample_details.png";
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            return;
        }
        ticks++;
        if (ticks == 20) {
            ProbeOptions.quietTooltips(minecraft);
        }
        if (ticks == 30) {
            stack = sample();
            if (stack.isEmpty()) {
                Elesora.LOGGER.warn("sample scene: no stack");
                return;
            }
            Elesora.LOGGER.info("sample scene: stack components={}",
                    stack.getComponents().keySet().stream().map(type -> type.toString()).toList());
        }
        if (ticks == 80) {
            Screenshot.grab(minecraft.gameDirectory, tooltipShot,
                    minecraft.getMainRenderTarget(), message -> {
                    });
            Elesora.LOGGER.info("sample scene: tooltip screenshot requested {}", tooltipShot);
        }
        if (ticks == 120) {
            details = true;
            DetailsSelection.Bounds bounds = DetailsSelection.bounds();
            if (bounds != null) {
                DetailsSelection.click(bounds.x() + bounds.width() / 2,
                        bounds.y() + bounds.height() / 2);
            } else {
                minecraft.setScreen(new SubstanceDetailsScreen(stack));
            }
            Elesora.LOGGER.info("sample scene: details opened by click={}", bounds != null);
        }
        if (ticks == 170) {
            Screenshot.grab(minecraft.gameDirectory, detailsShot,
                    minecraft.getMainRenderTarget(), message -> {
                    });
            Elesora.LOGGER.info("sample scene: details screenshot requested {}", detailsShot);
        }
        if (ticks == 220 && System.getenv("ELESORA_SCENE_EXIT") != null) {
            ProbeOptions.restore(minecraft);
            Elesora.LOGGER.info("sample scene: exit requested");
            Thread exitThread = new Thread(() -> {
                try {
                    Thread.sleep(300);
                } catch (InterruptedException ignored) {
                }
                Runtime.getRuntime().halt(0);
            }, "elesora-probe-exit");
            exitThread.setDaemon(true);
            exitThread.start();
        }
    }

    @SubscribeEvent
    public static void onRender(RenderGuiEvent.Post event) {
        if (stack == null || details || Minecraft.getInstance().screen != null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        GuiGraphics graphics = event.getGuiGraphics();
        int x = graphics.guiWidth() / 2 + 24;
        int y = graphics.guiHeight() / 2 - 32;
        graphics.renderTooltip(minecraft.font, stack, x, y);
    }

    private static ItemStack sample() {
        if (System.getenv("ELESORA_COMPOSITE_SCENE") != null) {
            return artifact();
        }
        ElementTable table = ElementTableState.ready() ? ElementTableState.table() : null;
        int firstIndex = 0;
        int secondIndex = table != null && table.elements().size() > 1 ? table.elements().size() - 1 : 1;
        if (table != null) {
            double best = -1.0;
            for (int left = 0; left < table.elements().size(); left++) {
                for (int right = left + 1; right < table.elements().size(); right++) {
                    double gap = Math.abs(LiquidLayers.density(table, formula(table, left))
                            - LiquidLayers.density(table, formula(table, right)));
                    if (gap > best) {
                        best = gap;
                        firstIndex = left;
                        secondIndex = right;
                    }
                }
            }
        }
        CompositionData first = formula(table, firstIndex);
        CompositionData second = formula(table, secondIndex);
        ContentCell cell = new ContentCell(1.0,
                new LinkedHashMap<>(Map.of(first, 1.0, second, 1.0)), 450.0);
        ItemStack value = new ItemStack(ModItems.COMPOUND_SAMPLE.get());
        value.set(ElesoraComponents.COMPOSITION.get(), new CompositionData(
                first.formula() + second.formula(),
                List.of(new ElementCount(firstIndex, 2), new ElementCount(secondIndex, 2))));
        value.set(ElesoraComponents.CONTENT_CELL.get(), cell);
        return value;
    }

    private static CompositionData formula(ElementTable table, int index) {
        String symbol = table == null ? "?" : table.at(index).symbol();
        return new CompositionData(symbol + "2", List.of(new ElementCount(index, 2)));
    }

    private static ItemStack artifact() {
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            ItemStack candidate = new ItemStack(BuiltInRegistries.ITEM.get(id));
            BindingSnapshotPayload.Entry entry = BindingTooltip.entryOf(candidate);
            if (entry != null && entry.artifact() && entry.parts().size() >= 2) {
                Elesora.LOGGER.info("sample scene: artifact {} parts={}", id, entry.parts());
                return candidate;
            }
        }
        return ItemStack.EMPTY;
    }
}
