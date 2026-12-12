package com.agsl.elesora.client;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.machine.GaugeBlockEntity;

/** Create-style readout: aiming at a gauge shows its live value in a vanilla tooltip panel. */
@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class GaugeHover {
    private GaugeHover() {
    }

    @SubscribeEvent
    public static void render(RenderGuiEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null || minecraft.options.hideGui) {
            return;
        }
        if (minecraft.hitResult == null || minecraft.hitResult.getType() != HitResult.Type.BLOCK) {
            return;
        }
        BlockHitResult hit = (BlockHitResult) minecraft.hitResult;
        BlockPos pos = hit.getBlockPos();
        if (!(minecraft.level.getBlockEntity(pos) instanceof GaugeBlockEntity gauge)) {
            return;
        }
        Component title = minecraft.level.getBlockState(pos).getBlock().getName();
        GuiGraphics graphics = event.getGuiGraphics();
        int x = minecraft.getWindow().getGuiScaledWidth() / 2 + 12;
        int y = minecraft.getWindow().getGuiScaledHeight() / 2 + 8;
        graphics.renderComponentTooltip(minecraft.font, List.of(title, gauge.describe()), x, y);
    }
}
