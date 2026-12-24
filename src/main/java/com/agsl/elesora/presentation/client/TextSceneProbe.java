package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.presentation.text.CompositionBar;
import com.agsl.elesora.presentation.text.ElementShare;
import com.agsl.elesora.presentation.text.LiquidLayerChips;
import com.agsl.elesora.presentation.text.SubstanceText;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.mojang.datafixers.util.Either;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class TextSceneProbe {
    private static final ElementTable DEMO = new ElementTable(7L, List.of(
            new Element(0, 1, 1, "Ab", "ab", 2, 5, 1.0, 4, 2.0, List.of(), false),
            new Element(1, 1, 2, "Cd", "cd", 3, 5, 9.0, 6, 9.0, List.of(), false)));

    private static int ticks;
    private static List<Either<FormattedText, TooltipComponent>> elements;

    private TextSceneProbe() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (System.getenv("ELESORA_TEXT_SCENE") == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            return;
        }
        ticks++;
        if (ticks == 20) {
            ProbeOptions.quietTooltips(minecraft);
        }
        if (ticks == 30) {
            elements = build();
            Elesora.LOGGER.info("text scene: tooltip elements={}", elements.size());
        }
        if (ticks == 80) {
            Screenshot.grab(minecraft.gameDirectory, "text_scene.png",
                    minecraft.getMainRenderTarget(), message -> {
                    });
            Elesora.LOGGER.info("text scene: screenshot requested");
        }
        if (ticks == 240 && System.getenv("ELESORA_SCENE_EXIT") != null) {
            ProbeOptions.restore(minecraft);
            Elesora.LOGGER.info("text scene: exit requested");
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
        if (elements == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        int x = event.getGuiGraphics().guiWidth() / 2 + 30;
        int y = event.getGuiGraphics().guiHeight() / 2 - 40;
        event.getGuiGraphics().renderComponentTooltipFromElements(minecraft.font, elements, x, y,
                ItemStack.EMPTY);
    }

    private static List<Either<FormattedText, TooltipComponent>> build() {
        List<ElementShare> shares = List.of(
                new ElementShare("Ab", 2, 0x66B0AF, 2.0 / 3.0, true),
                new ElementShare("Cd", 1, 0x9D5357, 1.0 / 3.0, true));
        CompositionData light = new CompositionData("Ab2", List.of(new ElementCount(0, 2)));
        CompositionData heavy = new CompositionData("Cd2", List.of(new ElementCount(1, 2)));
        ContentCell cell = new ContentCell(2.0,
                new LinkedHashMap<>(Map.of(light, 1.0, heavy, 1.0)));

        List<Either<FormattedText, TooltipComponent>> list = new ArrayList<>();
        list.add(Either.left(Component.literal("Elesora demo")));
        list.add(Either.left(SubstanceText.formula("Ab2Cd", shares, 0xFFFFFF)));
        list.add(Either.right(new CompositionBar(shares)));
        list.add(Either.right(LiquidLayerTooltip.of(DEMO, cell)));
        list.add(Either.left(SubstanceText.measured("elesora.tooltip.mass", 12.5, 0xAAAAAA)));
        list.add(Either.left(SubstanceText.phase(SubstanceText.unknown(), 0xAAAAAA)));
        return list;
    }
}
