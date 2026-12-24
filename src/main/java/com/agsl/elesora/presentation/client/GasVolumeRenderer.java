package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.List;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class GasVolumeRenderer {
    /**
     * The sprite family vanilla uses for campfire smoke: the softest round puffs in the atlas.
     */
    private static TextureAtlasSprite[] sprites;
    private static TextureAtlasSprite flame;
    private static TextureAtlasSprite soulFlame;

    private GasVolumeRenderer() {
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        float deltaTicks = event.getPartialTick().getRealtimeDeltaTicks();
        GasVolumeState.update(deltaTicks);
        List<GasVolumeState.Cell> cells = GasVolumeState.cells();
        if (cells.isEmpty()) {
            return;
        }
        if (sprites == null) {
            TextureAtlas atlas = (TextureAtlas) Minecraft.getInstance().getTextureManager()
                    .getTexture(TextureAtlas.LOCATION_PARTICLES);
            sprites = new TextureAtlasSprite[12];
            for (int i = 0; i < sprites.length; i++) {
                sprites[i] = atlas.getSprite(ResourceLocation.fromNamespaceAndPath("minecraft",
                        "big_smoke_" + i));
            }
            flame = atlas.getSprite(ResourceLocation.fromNamespaceAndPath("minecraft", "flame"));
            soulFlame = atlas.getSprite(ResourceLocation.fromNamespaceAndPath("minecraft", "soul_fire_flame"));
        }
        Minecraft minecraft = Minecraft.getInstance();
        Vec3 camera = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        poseStack.translate(-camera.x, -camera.y, -camera.z);
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityTranslucentEmissive(
                TextureAtlas.LOCATION_PARTICLES));
        for (GasVolumeState.Cell cell : cells) {
            float alpha = cell.alpha();
            if (alpha <= 0.004F) {
                continue;
            }
            poseStack.pushPose();
            double jitterX = (hash(cell, 0x9E37) - 0.5) * 0.7;
            double jitterY = (hash(cell, 0x85EB) - 0.5) * 0.7;
            double jitterZ = (hash(cell, 0xC2B2) - 0.5) * 0.7;
            poseStack.translate(cell.x() + 0.5 + jitterX, cell.y() + 0.5 + jitterY,
                    cell.z() + 0.5 + jitterZ);
            poseStack.mulPose(event.getCamera().rotation());
            float size = cell.size() * 0.35F;
            int color = cell.color();
            float red = ((color >> 16) & 0xFF) / 255.0F;
            float green = ((color >> 8) & 0xFF) / 255.0F;
            float blue = (color & 0xFF) / 255.0F;
            TextureAtlasSprite sprite = sprites[(int) (hash(cell, 0x1B873) * sprites.length)
                    % sprites.length];
            float ionized = Math.max(0.0F, Math.min(1.0F, cell.ionized()));
            int light = minecraft.level == null ? LightTexture.FULL_BRIGHT
                    : LevelRenderer.getLightColor(minecraft.level,
                    new BlockPos(cell.x(), cell.y(), cell.z()));
            if (ionized > 0.02F) {
                TextureAtlasSprite glow = blue > red * 1.15F ? soulFlame : flame;
                float glowSize = size * (0.28F + ionized * 0.22F);
                float glowAlpha = Math.min(0.7F, alpha * 1.4F + ionized * 0.35F);
                quad(consumer, poseStack.last(), glow, glowSize, glowAlpha,
                        0.7F + red * 0.3F, 0.7F + green * 0.3F, 0.7F + blue * 0.3F, light);
            } else {
                quad(consumer, poseStack.last(), sprite, size, alpha, red, green, blue, light);
            }
            poseStack.popPose();
        }
        buffers.endBatch();
        poseStack.popPose();
    }

    private static void quad(VertexConsumer consumer, PoseStack.Pose pose,
                             TextureAtlasSprite sprite, float size, float alpha,
                             float red, float green, float blue, int light) {
        float min = -size;
        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float v0 = sprite.getV0();
        float v1 = sprite.getV1();
        consumer.addVertex(pose, min, min, 0.0F)
                .setColor(red, green, blue, alpha)
                .setUv(u0, v1)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(0.0F, 0.0F, 1.0F);
        consumer.addVertex(pose, size, min, 0.0F)
                .setColor(red, green, blue, alpha)
                .setUv(u1, v1)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(0.0F, 0.0F, 1.0F);
        consumer.addVertex(pose, size, size, 0.0F)
                .setColor(red, green, blue, alpha)
                .setUv(u1, v0)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(0.0F, 0.0F, 1.0F);
        consumer.addVertex(pose, min, size, 0.0F)
                .setColor(red, green, blue, alpha)
                .setUv(u0, v0)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(0.0F, 0.0F, 1.0F);
    }

    private static double hash(GasVolumeState.Cell cell, int salt) {
        int value = cell.x() * 73856093 ^ cell.y() * 19349663 ^ cell.z() * 83492791 ^ salt;
        value ^= value >>> 13;
        value *= 0x5bd1e995;
        value ^= value >>> 15;
        return ((value & 0xFFFF) / 65535.0);
    }
}
