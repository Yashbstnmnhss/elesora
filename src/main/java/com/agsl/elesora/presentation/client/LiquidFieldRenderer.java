package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.materialize.liquid.AbsorbentSpec;
import com.agsl.elesora.materialize.liquid.ContentCapacity;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.LiquidVolume;
import com.agsl.elesora.materialize.liquid.Wetting;
import com.agsl.elesora.materialize.liquid.presentation.LiquidFieldPayload;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class LiquidFieldRenderer {
    private static final ResourceLocation STILL =
            ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "block/fluid_still_cool");
    private static final double FILM = 0.003;
    private static final int GRID = 16;
    private static final double WATER_SURFACE =
            LiquidVolume.LEVELS / (double) (LiquidVolume.LEVELS + 1);
    private static final Map<BlockState, List<AABB>> VOIDS = new ConcurrentHashMap<>();
    private static int light = LightTexture.FULL_BRIGHT;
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
        if (level == null) {
            return;
        }
        if (sprite == null) {
            sprite = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS)
                    .apply(STILL);
        }
        RenderSystem.disableCull();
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
            if (Math.floor(camera.x) == cell.x() && Math.floor(camera.y) == cell.y()
                    && Math.floor(camera.z) == cell.z()) {
                continue;
            }
            BlockPos pos = new BlockPos(cell.x(), cell.y(), cell.z());
            BlockState state = level.getBlockState(pos);
            VoxelShape shape = state.getShape(level, pos);
            if (shape.isEmpty()) {
                continue;
            }
            light = LevelRenderer.getLightColor(level, pos);
            int tint = cell.tint();
            double voidFraction = ContentCapacity.voidFraction(level, pos, state);
            boolean partial = voidFraction > 0.0 && voidFraction < 0.999;
            boolean contained = (state.hasProperty(BlockStateProperties.WATERLOGGED)
                    && state.getValue(BlockStateProperties.WATERLOGGED)) || partial;
            boolean absorbent = AbsorbentSpec.Holder.match(state.getBlock()) != null;
            if (contained || absorbent) {
                if (contained) {
                    List<AABB> voids = voidBoxes(state, shape);
                    double capacity = Math.max(1.0e-9,
                            ContentCapacity.of(level, pos));
                    double fill = Math.max(0.0, Math.min(1.0, cell.volume() / capacity));
                    List<LiquidFieldPayload.Layer> stacked = cell.layers();
                    if (stacked.isEmpty()) {
                        stacked = List.of(new LiquidFieldPayload.Layer(cell.volume(), tint));
                    }
                    double cellVolume = Math.max(1.0e-6, cell.volume());
                    double voidMinY = 1.0;
                    double voidMaxY = 0.0;
                    for (AABB box : voids) {
                        voidMinY = Math.min(voidMinY, box.minY);
                        voidMaxY = Math.max(voidMaxY, box.maxY);
                    }
                    double spanY = Math.max(1.0e-6, voidMaxY - voidMinY);
                    double surfaceY = Math.min(voidMaxY, WATER_SURFACE);
                    double cursor = 0.0;
                    for (LiquidFieldPayload.Layer layer : stacked) {
                        double from = cursor;
                        cursor += layer.height();
                        double top = Math.min(surfaceY, voidMinY + Math.min(1.0,
                                cursor / cellVolume * fill) * spanY);
                        double bottom = Math.min(top, voidMinY + Math.min(1.0,
                                from / cellVolume * fill) * spanY);
                        if (top - bottom <= 1.0e-4) {
                            continue;
                        }
                        int color = waterTint(level, pos, layer.tint());
                        float red = ((color >> 16) & 0xFF) / 255.0F;
                        float green = ((color >> 8) & 0xFF) / 255.0F;
                        float blue = (color & 0xFF) / 255.0F;
                        for (AABB box : voids) {
                            double y0 = Math.max(box.minY, bottom);
                            double y1 = Math.min(box.maxY, top);
                            if (y1 - y0 <= 1.0e-4) {
                                continue;
                            }
                            waterBox(consumer, poseStack.last(), pos, shape, voids, box, y0, y1,
                                    red, green, blue, 0.55F);
                        }
                    }
                }
                double wet = Math.max(Wetting.of(state), contained ? 0.6 : 0.0);
                if (wet > 0.0) {
                    shell(consumer, poseStack.last(), level, pos, shape, tint, wet);
                }
                continue;
            }
            List<LiquidFieldPayload.Layer> layers = cell.layers();
            if (layers.isEmpty()) {
                layers = List.of(new LiquidFieldPayload.Layer(cell.volume(), tint));
            }
            double cellVolume = Math.max(1.0e-6, cell.volume());
            double bottom = 0.0;
            for (LiquidFieldPayload.Layer layer : layers) {
                int color = layer.tint();
                float red = ((color >> 16) & 0xFF) / 255.0F;
                float green = ((color >> 8) & 0xFF) / 255.0F;
                float blue = (color & 0xFF) / 255.0F;
                double from = bottom / cellVolume;
                double span = layer.height() / cellVolume;
                for (AABB box : shape.toAabbs()) {
                    double localBottom = box.minY + from * (box.maxY - box.minY);
                    double localHeight = span * (box.maxY - box.minY);
                    box(consumer, poseStack.last(), pos, box.minX - 0.002, box.minZ - 0.002,
                            box.maxX + 0.002, box.maxZ + 0.002,
                            localBottom, localHeight, red, green, blue, 0.75F);
                }
                bottom += layer.height();
            }
        }
        drawNatural(consumer, poseStack.last(), level, camera);
        buffers.endBatch();
        poseStack.popPose();
        RenderSystem.enableCull();
    }

    private static void drawNatural(VertexConsumer consumer, PoseStack.Pose pose,
                                    ClientLevel level, Vec3 camera) {
        for (BlockPos pos : NaturalWaterlogged.positions()) {
            int tint = waterTint(level, pos, FluidRules.get().anchor("neutral").tint());
            float red = ((tint >> 16) & 0xFF) / 255.0F;
            float green = ((tint >> 8) & 0xFF) / 255.0F;
            float blue = (tint & 0xFF) / 255.0F;            if (LiquidFieldState.has(pos)
                    || camera.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)
                    > 48.0 * 48.0
                    || (Math.floor(camera.x) == pos.getX() && Math.floor(camera.y) == pos.getY()
                    && Math.floor(camera.z) == pos.getZ())) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (!ContentCapacity.containedVoid(state, level, pos)) {
                continue;
            }
            VoxelShape shape = state.getShape(level, pos);
            if (shape.isEmpty()) {
                continue;
            }
            for (AABB box : voidBoxes(state, shape)) {                double top = Math.min(box.maxY, WATER_SURFACE);
                if (top - box.minY <= 1.0e-4) {
                    continue;
                }
                box(consumer, pose, pos, box.minX, box.minZ, box.maxX, box.maxZ,
                        box.minY, top - box.minY, red, green, blue, 0.78F);
            }
            shell(consumer, pose, level, pos, shape, tint, 1.0);
        }
    }

    private static List<AABB> voidBoxes(BlockState state, VoxelShape shape) {
        return VOIDS.computeIfAbsent(state, ignored -> complement(shape));
    }

    static List<AABB> complement(VoxelShape shape) {
        boolean[][][] solid = new boolean[GRID][GRID][GRID];
        boolean[][][] used = new boolean[GRID][GRID][GRID];
        double step = 1.0 / GRID;
        for (int x = 0; x < GRID; x++) {
            for (int y = 0; y < GRID; y++) {
                for (int z = 0; z < GRID; z++) {
                    solid[x][y][z] = inside(shape, (x + 0.5) * step, (y + 0.5) * step,
                            (z + 0.5) * step);
                }
            }
        }
        List<AABB> boxes = new ArrayList<>();
        for (int y = 0; y < GRID; y++) {
            for (int z = 0; z < GRID; z++) {
                for (int x = 0; x < GRID; x++) {
                    if (solid[x][y][z] || used[x][y][z]) {
                        continue;
                    }
                    int width = 1;
                    while (x + width < GRID && !solid[x + width][y][z]
                            && !used[x + width][y][z]) {
                        width++;
                    }
                    int depth = 1;
                    boolean grow = true;
                    while (z + depth < GRID && grow) {
                        for (int offset = 0; offset < width; offset++) {
                            if (solid[x + offset][y][z + depth]
                                    || used[x + offset][y][z + depth]) {
                                grow = false;
                                break;
                            }
                        }
                        if (grow) {
                            depth++;
                        }
                    }
                    int height = 1;
                    grow = true;
                    while (y + height < GRID && grow) {
                        for (int dz = 0; dz < depth && grow; dz++) {
                            for (int dx = 0; dx < width; dx++) {
                                if (solid[x + dx][y + height][z + dz]
                                        || used[x + dx][y + height][z + dz]) {
                                    grow = false;
                                    break;
                                }
                            }
                        }
                        if (grow) {
                            height++;
                        }
                    }
                    for (int dy = 0; dy < height; dy++) {
                        for (int dz = 0; dz < depth; dz++) {
                            for (int dx = 0; dx < width; dx++) {
                                used[x + dx][y + dy][z + dz] = true;
                            }
                        }
                    }
                    boxes.add(new AABB(x * step, y * step, z * step,
                            (x + width) * step, (y + height) * step, (z + depth) * step));
                }
            }
        }
        return List.copyOf(boxes);
    }

    private static void waterBox(VertexConsumer consumer, PoseStack.Pose pose, BlockPos pos,
                                 VoxelShape shape, List<AABB> voids, AABB box,
                                 double low, double high,
                                 float red, float green, float blue, float alpha) {
        if (high - low <= 1.0e-4) {
            return;
        }
        double centerX = (box.minX + box.maxX) / 2.0;
        double centerZ = (box.minZ + box.maxZ) / 2.0;
        double centerY = (low + high) / 2.0;
        if (!covered(shape, voids, box, centerX, high + 0.001, centerZ)) {
            quad(consumer, pose, pos,
                    box.minX, high, box.maxZ,
                    box.maxX, high, box.maxZ,
                    box.maxX, high, box.minZ,
                    box.minX, high, box.minZ,
                    0.0F, 1.0F, 0.0F, red, green, blue, alpha);
        }
        if (!covered(shape, voids, box, centerX, centerY, box.maxZ + 0.001)) {
            quad(consumer, pose, pos,
                    box.minX, low, box.maxZ,
                    box.maxX, low, box.maxZ,
                    box.maxX, high, box.maxZ,
                    box.minX, high, box.maxZ,
                    0.0F, 0.0F, 1.0F, red, green, blue, alpha);
        }
        if (!covered(shape, voids, box, centerX, centerY, box.minZ - 0.001)) {
            quad(consumer, pose, pos,
                    box.minX, low, box.minZ,
                    box.maxX, low, box.minZ,
                    box.maxX, high, box.minZ,
                    box.minX, high, box.minZ,
                    0.0F, 0.0F, -1.0F, red, green, blue, alpha);
        }
        if (!covered(shape, voids, box, box.maxX + 0.001, centerY, centerZ)) {
            quad(consumer, pose, pos,
                    box.maxX, low, box.minZ,
                    box.maxX, low, box.maxZ,
                    box.maxX, high, box.maxZ,
                    box.maxX, high, box.minZ,
                    1.0F, 0.0F, 0.0F, red, green, blue, alpha);
        }
        if (!covered(shape, voids, box, box.minX - 0.001, centerY, centerZ)) {
            quad(consumer, pose, pos,
                    box.minX, low, box.maxZ,
                    box.minX, low, box.minZ,
                    box.minX, high, box.minZ,
                    box.minX, high, box.maxZ,
                    -1.0F, 0.0F, 0.0F, red, green, blue, alpha);
        }
    }

    private static int waterTint(ClientLevel level, BlockPos pos, int fallback) {
        int neutral = FluidRules.get().anchor("neutral").tint();
        if (fallback != neutral) {
            return fallback;
        }
        int biome = BiomeColors.getAverageWaterColor(level, pos);
        return biome < 0 ? neutral : biome;
    }

    private static boolean covered(VoxelShape shape, List<AABB> voids, AABB self,
                                   double x, double y, double z) {        if (inside(shape, x, y, z)) {
            return true;
        }
        for (AABB box : voids) {
            if (box != self && x >= box.minX && x <= box.maxX && y >= box.minY
                    && y <= box.maxY && z >= box.minZ && z <= box.maxZ) {
                return true;
            }
        }
        return false;
    }

    private static void shell(VertexConsumer consumer, PoseStack.Pose pose, ClientLevel level,
                              BlockPos pos, VoxelShape shape, int tint, double wetness) {
        float red = ((tint >> 16) & 0xFF) / 255.0F;
        float green = ((tint >> 8) & 0xFF) / 255.0F;
        float blue = (tint & 0xFF) / 255.0F;
        float alpha = (float) Math.min(0.32, 0.12 + 0.2 * wetness);
        for (AABB box : shape.toAabbs()) {
            double minX = box.minX;
            double minY = box.minY;
            double minZ = box.minZ;
            double maxX = box.maxX;
            double maxY = box.maxY;
            double maxZ = box.maxZ;
            if (!inside(shape, (minX + maxX) / 2.0, maxY + 0.01, (minZ + maxZ) / 2.0)) {
                quad(consumer, pose, pos,
                        minX - FILM, maxY + FILM, maxZ + FILM,
                        maxX + FILM, maxY + FILM, maxZ + FILM,
                        maxX + FILM, maxY + FILM, minZ - FILM,
                        minX - FILM, maxY + FILM, minZ - FILM,
                        0.0F, 1.0F, 0.0F, red, green, blue, alpha);
            }
            if (!inside(shape, (minX + maxX) / 2.0, minY - 0.01, (minZ + maxZ) / 2.0)) {
                quad(consumer, pose, pos,
                        minX - FILM, minY - FILM, minZ - FILM,
                        maxX + FILM, minY - FILM, minZ - FILM,
                        maxX + FILM, minY - FILM, maxZ + FILM,
                        minX - FILM, minY - FILM, maxZ + FILM,
                        0.0F, -1.0F, 0.0F, red, green, blue, alpha);
            }
            if (!inside(shape, (minX + maxX) / 2.0, (minY + maxY) / 2.0, maxZ + 0.01)) {
                quad(consumer, pose, pos,
                        minX - FILM, minY - FILM, maxZ + FILM,
                        maxX + FILM, minY - FILM, maxZ + FILM,
                        maxX + FILM, maxY + FILM, maxZ + FILM,
                        minX - FILM, maxY + FILM, maxZ + FILM,
                        0.0F, 0.0F, 1.0F, red, green, blue, alpha);
            }
            if (!inside(shape, (minX + maxX) / 2.0, (minY + maxY) / 2.0, minZ - 0.01)) {
                quad(consumer, pose, pos,
                        minX - FILM, minY - FILM, minZ - FILM,
                        maxX + FILM, minY - FILM, minZ - FILM,
                        maxX + FILM, maxY + FILM, minZ - FILM,
                        minX - FILM, maxY + FILM, minZ - FILM,
                        0.0F, 0.0F, -1.0F, red, green, blue, alpha);
            }
            if (!inside(shape, maxX + 0.01, (minY + maxY) / 2.0, (minZ + maxZ) / 2.0)) {
                quad(consumer, pose, pos,
                        maxX + FILM, minY - FILM, minZ - FILM,
                        maxX + FILM, minY - FILM, maxZ + FILM,
                        maxX + FILM, maxY + FILM, maxZ + FILM,
                        maxX + FILM, maxY + FILM, minZ - FILM,
                        1.0F, 0.0F, 0.0F, red, green, blue, alpha);
            }
            if (!inside(shape, minX - 0.01, (minY + maxY) / 2.0, (minZ + maxZ) / 2.0)) {
                quad(consumer, pose, pos,
                        minX - FILM, minY - FILM, minZ - FILM,
                        minX - FILM, minY - FILM, maxZ + FILM,
                        minX - FILM, maxY + FILM, maxZ + FILM,
                        minX - FILM, maxY + FILM, minZ - FILM,
                        -1.0F, 0.0F, 0.0F, red, green, blue, alpha);
            }
        }
    }

    private static boolean inside(VoxelShape shape, double x, double y, double z) {
        for (AABB box : shape.toAabbs()) {
            if (x >= box.minX && x <= box.maxX && y >= box.minY && y <= box.maxY
                    && z >= box.minZ && z <= box.maxZ) {
                return true;
            }
        }
        return false;
    }

    private static void box(VertexConsumer consumer, PoseStack.Pose pose, BlockPos pos,
                            double minX, double minZ, double maxX, double maxZ,
                            double bottom, double height,
                            float red, float green, float blue, float alpha) {
        quad(consumer, pose, pos,
                minX, bottom + height + 0.002, maxZ,
                maxX, bottom + height + 0.002, maxZ,
                maxX, bottom + height + 0.002, minZ,
                minX, bottom + height + 0.002, minZ,
                0.0F, 1.0F, 0.0F, red, green, blue, alpha);
        quad(consumer, pose, pos,
                minX, bottom, minZ,
                maxX, bottom, minZ,
                maxX, bottom + height, minZ,
                minX, bottom + height, minZ,
                0.0F, 0.0F, -1.0F, red, green, blue, alpha);
        quad(consumer, pose, pos,
                maxX, bottom, maxZ,
                minX, bottom, maxZ,
                minX, bottom + height, maxZ,
                maxX, bottom + height, maxZ,
                0.0F, 0.0F, 1.0F, red, green, blue, alpha);
        quad(consumer, pose, pos,
                minX, bottom, maxZ,
                minX, bottom, minZ,
                minX, bottom + height, minZ,
                minX, bottom + height, maxZ,
                -1.0F, 0.0F, 0.0F, red, green, blue, alpha);
        quad(consumer, pose, pos,
                maxX, bottom, minZ,
                maxX, bottom, maxZ,
                maxX, bottom + height, maxZ,
                maxX, bottom + height, minZ,
                1.0F, 0.0F, 0.0F, red, green, blue, alpha);
    }

    private static void quad(VertexConsumer consumer, PoseStack.Pose pose, BlockPos pos,
                             double xa, double ya, double za, double xb, double yb, double zb,
                             double xc, double yc, double zc, double xd, double yd, double zd,
                             float nx, float ny, float nz, float red, float green, float blue,
                             float alpha) {
        double ox = pos.getX();
        double oy = pos.getY();
        double oz = pos.getZ();
        emit(consumer, pose, xa + ox, ya + oy, za + oz, xb + ox, yb + oy, zb + oz,
                xc + ox, yc + oy, zc + oz, xd + ox, yd + oy, zd + oz,
                nx, ny, nz, red, green, blue, alpha);
        emit(consumer, pose, xd + ox, yd + oy, zd + oz, xc + ox, yc + oy, zc + oz,
                xb + ox, yb + oy, zb + oz, xa + ox, ya + oy, za + oz,
                -nx, -ny, -nz, red, green, blue, alpha);
    }

    private static void emit(VertexConsumer consumer, PoseStack.Pose pose,
                             double xa, double ya, double za, double xb, double yb, double zb,
                             double xc, double yc, double zc, double xd, double yd, double zd,
                             float nx, float ny, float nz, float red, float green, float blue,
                             float alpha) {
        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float v0 = sprite.getV0();
        float v1 = sprite.getV1();
        consumer.addVertex(pose, (float) xa, (float) ya, (float) za)
                .setColor(red, green, blue, alpha).setUv(u0, v1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose, nx, ny, nz);
        consumer.addVertex(pose, (float) xb, (float) yb, (float) zb)
                .setColor(red, green, blue, alpha).setUv(u1, v1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose, nx, ny, nz);
        consumer.addVertex(pose, (float) xc, (float) yc, (float) zc)
                .setColor(red, green, blue, alpha).setUv(u1, v0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose, nx, ny, nz);
        consumer.addVertex(pose, (float) xd, (float) yd, (float) zd)
                .setColor(red, green, blue, alpha).setUv(u0, v0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose, nx, ny, nz);
    }
}
