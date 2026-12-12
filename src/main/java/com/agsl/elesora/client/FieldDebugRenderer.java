package com.agsl.elesora.client;

import java.util.List;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.field.FieldDebugPayload;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class FieldDebugRenderer {
    private static final int LIFETIME = 400;

    private static List<FieldDebugPayload.Cell> cells = List.of();
    private static List<FieldDebugPayload.Label> labels = List.of();
    private static List<FieldDebugPayload.Box> boxes = List.of();
    private static FieldDebugPayload.EnclosureView enclosure = FieldDebugPayload.EnclosureView.EMPTY;
    private static int expireAt;
    private static float scale = 1.0F;

    private FieldDebugRenderer() {
    }    public static void accept(FieldDebugPayload payload) {
        cells = payload.cells();
        labels = payload.labels();
        boxes = payload.boxes();
        enclosure = payload.enclosure() == null ? FieldDebugPayload.EnclosureView.EMPTY
                : payload.enclosure();
        scale = Math.max(1, payload.scale());
        Minecraft minecraft = Minecraft.getInstance();
        expireAt = minecraft.level == null ? 0 : (int) minecraft.level.getGameTime() + LIFETIME;
    }

    public static void setScale(float value) {
        scale = Math.max(1.0F, Math.min(16.0F, value));
    }

    @SubscribeEvent
    public static void onRenderStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        if (!cells.isEmpty() && minecraft.level.getGameTime() > expireAt) {
            cells = List.of();
            enclosure = FieldDebugPayload.EnclosureView.EMPTY;
        }
        if (cells.isEmpty() && (enclosure == null || enclosure.walls().isEmpty())) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        poseStack.translate(-camera.x, -camera.y, -camera.z);
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        RenderSystem.lineWidth(1.0F);
        drawCells(poseStack, lines);
        drawEnclosure(poseStack, lines);
        buffers.endBatch(RenderType.lines());
        poseStack.popPose();
    }

    private static void drawLabels(PoseStack poseStack, Minecraft minecraft) {
        if (labels.isEmpty()) {
            return;
        }
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        RenderSystem.disableDepthTest();
        for (FieldDebugPayload.Label label : labels) {
            poseStack.pushPose();
            poseStack.translate(label.pos().getX() + 0.5, label.pos().getY() + 1.0,
                    label.pos().getZ() + 0.5);
            poseStack.mulPose(minecraft.getEntityRenderDispatcher().cameraOrientation());
            poseStack.scale(-0.045F, -0.045F, 0.045F);
            minecraft.font.drawInBatch(label.text(), 0.0F, 0.0F,
                    0xFF000000 | label.color(), true, poseStack.last().pose(), buffers,
                    net.minecraft.client.gui.Font.DisplayMode.SEE_THROUGH, 0x66000000, 0xF000F0);
            poseStack.popPose();
        }
        buffers.endBatch();
        RenderSystem.enableDepthTest();
    }

    public static List<FieldDebugPayload.Label> labels() {
        return labels;
    }

    private static void drawCells(PoseStack poseStack, VertexConsumer lines) {
        for (FieldDebugPayload.Cell cell : cells) {
            double x = cell.pos().getX();
            double y = cell.pos().getY();
            double z = cell.pos().getZ();
            AABB box = new AABB(x, y, z, x + scale, y + scale, z + scale);
            float[] color = cell.color() != 0
                    ? gasColor(cell.color(), cell.gas())
                    : colorOf(cell.temperature(), cell.gas());
            LevelRenderer.renderLineBox(poseStack, lines, box,
                    color[0], color[1], color[2], color[3]);
        }
    }

    private static void drawBoxes(PoseStack poseStack, VertexConsumer lines) {
        for (FieldDebugPayload.Box box : boxes) {
            float red = ((box.color() >> 16) & 0xFF) / 255.0F;
            float green = ((box.color() >> 8) & 0xFF) / 255.0F;
            float blue = (box.color() & 0xFF) / 255.0F;
            AABB bounds = new AABB(box.min().getX(), box.min().getY(), box.min().getZ(),
                    box.max().getX() + 1.0, box.max().getY() + 1.0, box.max().getZ() + 1.0);
            LevelRenderer.renderLineBox(poseStack, lines, bounds, red, green, blue, 0.45F);
        }
    }

    private static void drawEnclosure(PoseStack poseStack, VertexConsumer lines) {
        if (enclosure == null) {
            return;
        }
        float red = enclosure.sealed() ? 0.2F : 0.95F;
        float green = enclosure.sealed() ? 0.9F : 0.55F;
        float blue = enclosure.sealed() ? 0.85F : 0.15F;
        for (BlockPos wall : enclosure.walls()) {
            AABB box = new AABB(wall.getX(), wall.getY(), wall.getZ(),
                    wall.getX() + 1.0, wall.getY() + 1.0, wall.getZ() + 1.0);
            LevelRenderer.renderLineBox(poseStack, lines, box, red, green, blue, 0.85F);
        }
        AABB bounds = new AABB(enclosure.min().getX(), enclosure.min().getY(), enclosure.min().getZ(),
                enclosure.max().getX() + 1.0, enclosure.max().getY() + 1.0, enclosure.max().getZ() + 1.0);
        LevelRenderer.renderLineBox(poseStack, lines, bounds, 0.35F, 0.35F, 0.35F, 0.45F);
        for (BlockPos container : enclosure.containers()) {
            AABB box = new AABB(container.getX(), container.getY(), container.getZ(),
                    container.getX() + 1.0, container.getY() + 1.0, container.getZ() + 1.0);
            LevelRenderer.renderLineBox(poseStack, lines, box, 0.95F, 0.3F, 0.95F, 0.9F);
        }
    }

    private static float[] gasColor(int rgb, float gas) {
        float red = ((rgb >> 16) & 0xFF) / 255.0F;
        float green = ((rgb >> 8) & 0xFF) / 255.0F;
        float blue = (rgb & 0xFF) / 255.0F;
        float alpha = Math.min(1.0F, 0.55F + gas * 0.4F);
        return new float[]{red, green, blue, alpha};
    }

    private static float[] colorOf(float temperature, float gas) {
        float heat = Math.max(0.0F, Math.min(1.0F, (temperature - 250.0F) / 750.0F));
        float red = Math.min(1.0F, heat * 1.6F);
        float blue = Math.min(1.0F, (1.0F - heat) * 1.6F);
        float green = 0.25F * (1.0F - Math.abs(heat - 0.5F) * 2.0F);
        float alpha = gas > 0.005F
                ? Math.min(0.9F, 0.25F + gas * 0.5F)
                : 0.35F;
        return new float[]{red, green, blue, alpha};
    }
}
