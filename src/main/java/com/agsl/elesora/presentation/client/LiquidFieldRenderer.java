package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.materialize.liquid.presentation.LiquidFieldPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.List;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class LiquidFieldRenderer {
    private static final ResourceLocation STILL =
            ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "block/fluid_still_cool");
    private static TextureAtlasSprite sprite;

    private LiquidFieldRenderer() {
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        List<LiquidFieldPayload.Cell> cells = LiquidFieldState.cells();
        ClientLevel level = Minecraft.getInstance().level;
        if (cells.isEmpty() || level == null) {
            return;
        }
        if (sprite == null) {
            sprite = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS)
                    .apply(STILL);
        }
        com.mojang.blaze3d.systems.RenderSystem.disableDepthTest();
        try {
        Vec3 camera = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        poseStack.translate(-camera.x, -camera.y, -camera.z);
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers()
                .bufferSource();
        VertexConsumer consumer = buffers.getBuffer(RenderType.translucent());
        for (LiquidFieldPayload.Cell cell : cells) {
            if (camera.distanceToSqr(cell.x() + 0.5, cell.y() + 0.5, cell.z() + 0.5)
                    > 48.0 * 48.0) {
                continue;
            }
            BlockPos pos = new BlockPos(cell.x(), cell.y(), cell.z());
            BlockState state = level.getBlockState(pos);
            VoxelShape shape = state.getShape(level, pos);
            if (shape.isEmpty()) {
                continue;
            }
            boolean waterlogged = state.hasProperty(
                    net.minecraft.world.level.block.state.properties.BlockStateProperties
                            .WATERLOGGED)
                    && state.getValue(net.minecraft.world.level.block.state.properties
                    .BlockStateProperties.WATERLOGGED);
            float alpha = waterlogged ? 0.92F : 0.75F;
            List<LiquidFieldPayload.Layer> layers = cell.layers();
            if (layers.isEmpty()) {
                layers = List.of(new LiquidFieldPayload.Layer(cell.volume(), cell.tint()));
            }
            double cellVolume = Math.max(1.0e-6, cell.volume());
            double bottom = 0.0;
            for (LiquidFieldPayload.Layer layer : layers) {
                int tint = layer.tint();
                float red = ((tint >> 16) & 0xFF) / 255.0F;
                float green = ((tint >> 8) & 0xFF) / 255.0F;
                float blue = (tint & 0xFF) / 255.0F;
                double from = bottom / cellVolume;
                double span = layer.height() / cellVolume;
                for (AABB box : shape.toAabbs()) {
                    double localBottom = box.minY + from * (box.maxY - box.minY);
                    double localHeight = span * (box.maxY - box.minY);
                    box(consumer, poseStack.last(), pos, box.minX - 0.002, box.minZ - 0.002,
                            box.maxX + 0.002, box.maxZ + 0.002,
                            localBottom, localHeight, red, green, blue, alpha);
                }
                bottom += layer.height();
            }
        }
        buffers.endBatch();
        poseStack.popPose();
        } finally {
            com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
        }
    }

    private static void box(VertexConsumer consumer, PoseStack.Pose pose, BlockPos pos,
                            double minX, double minZ, double maxX, double maxZ,
                            double bottom, double height,
                            float red, float green, float blue, float alpha) {
        float x0 = (float) (pos.getX() + minX);
        float x1 = (float) (pos.getX() + maxX);
        float z0 = (float) (pos.getZ() + minZ);
        float z1 = (float) (pos.getZ() + maxZ);
        float y0 = (float) (pos.getY() + bottom);
        float y1 = (float) (pos.getY() + bottom + height + 0.002);
        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float v0 = sprite.getV0();
        float v1 = sprite.getV1();
        quad(consumer, pose, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, u0, u1, v0, v1,
                0.0F, 1.0F, 0.0F, red, green, blue, alpha);
        quad(consumer, pose, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, u0, u1, v0, v1,
                0.0F, 0.0F, -1.0F, red, green, blue, alpha);
        quad(consumer, pose, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1, u0, u1, v0, v1,
                0.0F, 0.0F, 1.0F, red, green, blue, alpha);
        quad(consumer, pose, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, u0, u1, v0, v1,
                -1.0F, 0.0F, 0.0F, red, green, blue, alpha);
        quad(consumer, pose, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, u0, u1, v0, v1,
                1.0F, 0.0F, 0.0F, red, green, blue, alpha);
    }

    private static void quad(VertexConsumer consumer, PoseStack.Pose pose,
                             float xa, float ya, float za, float xb, float yb, float zb,
                             float xc, float yc, float zc, float xd, float yd, float zd,
                             float u0, float u1, float v0, float v1,
                             float nx, float ny, float nz, float red, float green, float blue,
                             float alpha) {
        emit(consumer, pose, xa, ya, za, xb, yb, zb, xc, yc, zc, xd, yd, zd, u0, u1, v0, v1,
                nx, ny, nz, red, green, blue, alpha);
        emit(consumer, pose, xd, yd, zd, xc, yc, zc, xb, yb, zb, xa, ya, za, u0, u1, v0, v1,
                -nx, -ny, -nz, red, green, blue, alpha);
    }

    private static void emit(VertexConsumer consumer, PoseStack.Pose pose,
                             float xa, float ya, float za, float xb, float yb, float zb,
                             float xc, float yc, float zc, float xd, float yd, float zd,
                             float u0, float u1, float v0, float v1,
                             float nx, float ny, float nz, float red, float green, float blue,
                             float alpha) {
        consumer.addVertex(pose, xa, ya, za).setColor(red, green, blue, alpha).setUv(u0, v1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, nx, ny, nz);
        consumer.addVertex(pose, xb, yb, zb).setColor(red, green, blue, alpha).setUv(u1, v1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, nx, ny, nz);
        consumer.addVertex(pose, xc, yc, zc).setColor(red, green, blue, alpha).setUv(u1, v0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, nx, ny, nz);
        consumer.addVertex(pose, xd, yd, zd).setColor(red, green, blue, alpha).setUv(u0, v0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, nx, ny, nz);
    }
}
