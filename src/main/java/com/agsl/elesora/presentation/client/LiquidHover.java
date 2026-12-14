package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.materialize.liquid.presentation.LiquidFieldPayload;
import com.agsl.elesora.presentation.text.LiquidLayerChips;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class LiquidHover {
    private static long lastPos = Long.MIN_VALUE;

    private LiquidHover() {
    }

    @SubscribeEvent
    public static void onRender(RenderGuiEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen != null || minecraft.level == null || minecraft.player == null) {
            return;
        }
        if (!(minecraft.hitResult instanceof BlockHitResult hit)) {
            return;
        }
        BlockPos pos = hit.getBlockPos();
        LiquidFieldPayload.Cell cell = LiquidFieldState.cellAt(pos);
        if (!LiquidLayerTooltip.layered(cell)) {
            lastPos = Long.MIN_VALUE;
            return;
        }
        LiquidLayerChips chips = LiquidLayerTooltip.of(cell);
        if (!chips.layered()) {
            return;
        }
        if (lastPos != pos.asLong()) {
            lastPos = pos.asLong();
            Elesora.LOGGER.info("liquid hover: {} layers={} tints={}", pos,
                    chips.chips().size(),
                    chips.chips().stream().map(chip -> Integer.toHexString(chip.color())).toList());
        }
        ClientSegmentBar renderer = new ClientSegmentBar(chips);
        GuiGraphics graphics = event.getGuiGraphics();
        int x = (graphics.guiWidth() - renderer.getWidth(minecraft.font)) / 2;
        int y = graphics.guiHeight() / 2 - 26;
        renderer.renderImage(minecraft.font, x, y, graphics);
    }
}
