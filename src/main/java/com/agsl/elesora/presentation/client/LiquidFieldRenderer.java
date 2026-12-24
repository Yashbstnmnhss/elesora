package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.materialize.liquid.AbsorbentSpec;
import com.agsl.elesora.materialize.liquid.ContentCapacity;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.LiquidVolume;
import com.agsl.elesora.materialize.liquid.Wetting;
import com.agsl.elesora.materialize.liquid.SubstanceLiquidBlock;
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
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.CauldronBlock;
import net.minecraft.world.level.block.LiquidBlock;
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
    private static final double FILM = 0.003;
    private static final double SURFACE_OFFSET = 0.006;
    private static final double RIM = 0.05;
    private static final float SIDE_SHADE = 0.8F;
    private static final int GRID = 16;
    private static final double WATER_SURFACE =
            LiquidVolume.LEVELS / (double) (LiquidVolume.LEVELS + 1);
    private static final double RENDER_DISTANCE = 256.0;
    private static final double CLIFF_EPSILON = 0.02;
    private static final Map<BlockState, List<AABB>> VOIDS = new ConcurrentHashMap<>();
    private static int light = LightTexture.FULL_BRIGHT;
    private static TextureAtlasSprite sprite;
    private static TextureAtlasSprite sideSprite;
    private static TextureAtlasSprite stillSprite;
    private static TextureAtlasSprite stillHotSprite;
    private static TextureAtlasSprite flowHotSprite;
    private static TextureAtlasSprite waterSprite;
    private static TextureAtlasSprite waterFlowSprite;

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
        if (stillSprite == null || stillHotSprite == null
                || flowHotSprite == null || waterSprite == null || waterFlowSprite == null) {
            var atlas = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS);
            waterSprite = atlas.apply(FluidTextureUv.top(false));
            waterFlowSprite = atlas.apply(FluidTextureUv.side(false));
            stillSprite = waterSprite;
            stillHotSprite = atlas.apply(FluidTextureUv.top(true));
            flowHotSprite = atlas.apply(FluidTextureUv.side(true));
        }
        sprite = stillSprite;
        sideSprite = null;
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
                    > RENDER_DISTANCE * RENDER_DISTANCE) {
                continue;
            }
            if (Math.floor(camera.x) == cell.x() && Math.floor(camera.y) == cell.y()
                    && Math.floor(camera.z) == cell.z()) {
                continue;
            }
            BlockPos pos = new BlockPos(cell.x(), cell.y(), cell.z());
            BlockState state = level.getBlockState(pos);
            VoxelShape shape = state.getShape(level, pos);
            boolean hot = cell.hot();
            sprite = hot ? stillHotSprite : waterSprite;
            sideSprite = hot ? flowHotSprite : waterFlowSprite;
            float cellAlpha = cell.water() || hot ? 1.0F : 0.75F;
            if (shape.isEmpty() && !state.hasProperty(BlockStateProperties.WATERLOGGED)) {
                if (state.isAir() || state.getBlock() instanceof LiquidBlock
                        && !(state.getBlock() instanceof SubstanceLiquidBlock)) {
                    light = hot ? LightTexture.FULL_BRIGHT : LevelRenderer.getLightColor(level, pos);
                    freeLiquid(consumer, poseStack.last(), level, pos, cell, cellAlpha);
                }
                continue;
            }
            light = hot ? LightTexture.FULL_BRIGHT : LevelRenderer.getLightColor(level, pos);
            int tint = cell.tint();
            boolean waterloggable = state.hasProperty(BlockStateProperties.WATERLOGGED)
                    && !(state.getBlock() instanceof LiquidBlock);
            boolean absorbent = AbsorbentSpec.Holder.match(state.getBlock()) != null;
            boolean cauldron = state.getBlock() instanceof CauldronBlock;
            double capacity = Math.max(1.0e-9,
                    cauldron || absorbent ? LiquidVolume.FULL : ContentCapacity.of(level, pos));
            double fill = Math.max(0.0, Math.min(1.0, cell.volume() / capacity));
            boolean contained = waterloggable && capacity < LiquidVolume.FULL - 1.0e-9;
            if (contained || absorbent) {
                double displayVolume = LiquidFieldState.displayVolume(pos, cell.volume());
                if (contained) {
                    List<AABB> voids = voidBoxes(state, shape);
                    List<LiquidFieldPayload.Layer> stacked = cell.layers();
                    if (stacked.isEmpty()) {
                        stacked = List.of(new LiquidFieldPayload.Layer(cell.volume(), tint));
                    }
                    double cellVolume = Math.max(1.0e-6, cell.volume());
                    double displayRatio = Math.max(0.0,
                            Math.min(1.0, displayVolume / cellVolume));
                    double cursor = 0.0;
                    for (int index = 0; index < stacked.size(); index++) {
                        LiquidFieldPayload.Layer layer = stacked.get(index);
                        boolean uppermost = index == stacked.size() - 1;
                        List<Integer> rims = uppermost ? rims(stacked, index, cellVolume)
                                : List.of();
                        double from = cursor / capacity * displayRatio;
                        cursor += layer.height();
                        double to = Math.min(1.0, cursor / capacity * displayRatio);
                        if (to - from <= 1.0e-6) {
                            continue;
                        }
                        int color = layerColor(level, pos, hot, cell.water(), tint,
                                layer.tint(), stacked.size());
                        float red = ((color >> 16) & 0xFF) / 255.0F;
                        float green = ((color >> 8) & 0xFF) / 255.0F;
                        float blue = (color & 0xFF) / 255.0F;
                        boolean waterAbove = coveredAbove(level, pos);
                        for (AABB box : voids) {
                            double ceiling = waterAbove ? box.maxY : Math.min(box.maxY, WATER_SURFACE);
                            double span = box.maxY - box.minY;
                            if (ceiling - box.minY <= 1.0e-4 || span <= 1.0e-4) {
                                continue;
                            }
                            double y0 = box.minY + Math.min(1.0, from) * span;
                            double y1 = Math.min(ceiling, box.minY + to * span);
                            if (y1 - y0 <= 1.0e-4) {
                                continue;
                            }
                            waterBox(consumer, poseStack.last(), level, pos, shape, voids, box,
                                    y0, y1, red, green, blue, cellAlpha, rims);
                        }
                    }
                }
                double wet = Wetting.of(state, capacity, displayVolume);
                if (wet > 0.0 && !contained) {
                    int shellTint = hot ? FluidTextureUv.HOT_COLOR
                            : waterTint(level, pos, tint, cell.water());
                    shell(consumer, poseStack.last(), level, pos, shape, shellTint, wet);
                }
                continue;
            }
            List<LiquidFieldPayload.Layer> layers = cell.layers();
            if (layers.isEmpty()) {
                layers = List.of(new LiquidFieldPayload.Layer(cell.volume(), tint));
            }
            double cellVolume = Math.max(1.0e-6, cell.volume());
            double consumed = 0.0;
            for (int index = 0; index < layers.size(); index++) {
                LiquidFieldPayload.Layer layer = layers.get(index);
                boolean uppermost = index == layers.size() - 1;
                List<Integer> rims = uppermost ? rims(layers, index, cellVolume)
                        : List.of();
                int color = FluidTextureUv.color(hot, layer.tint());
                float red = ((color >> 16) & 0xFF) / 255.0F;
                float green = ((color >> 8) & 0xFF) / 255.0F;
                float blue = (color & 0xFF) / 255.0F;
                double from = consumed / cellVolume * fill;
                double to = (consumed + layer.height()) / cellVolume * fill;
                for (AABB box : shape.toAabbs()) {
                    double range = box.maxY - box.minY;
                    double localBottom = box.minY + Math.min(1.0, from) * range;
                    double localTop = box.minY + Math.min(1.0, to) * range;
                    box(consumer, poseStack.last(), pos, box.minX - 0.002, box.minZ - 0.002,
                            box.maxX + 0.002, box.maxZ + 0.002, localBottom,
                            localTop - localBottom, box.maxY, red, green, blue, cellAlpha, rims);
                }
                consumed += layer.height();
            }
        }
        drawNatural(consumer, poseStack.last(), level, camera);
        buffers.endBatch();
        poseStack.popPose();
        RenderSystem.enableCull();
    }

    private static void freeLiquid(VertexConsumer consumer, PoseStack.Pose pose, ClientLevel level,
                                   BlockPos pos, LiquidFieldPayload.Cell cell, float alpha) {
        List<LiquidFieldPayload.Layer> layers = cell.layers();
        if (layers.isEmpty()) {
            layers = List.of(new LiquidFieldPayload.Layer(cell.volume(), cell.tint()));
        }
        double bottom = 0.0;
        double volume = Math.max(1.0e-6, cell.volume());
        double displayVolume = LiquidFieldState.displayVolume(pos, cell.volume());
        boolean hot = cell.hot();
        double ceiling = cell.water() ? WATER_SURFACE : 1.0;
        double totalTop = Math.min(ceiling,
                LiquidVolume.renderSurfaceHeight(displayVolume));
        double scale = totalTop / volume;
        boolean bottomOpen = freeBottom(level, pos);
        boolean coveredAbove = coveredAbove(level, pos);
        double baseTop = coveredAbove ? 1.0 : totalTop;
        double[] sideBottoms = new double[4];
        int[] sideModes = {
                sideModeFor(level, pos.north(), baseTop, sideBottoms, 0, cell.water(), hot),
                sideModeFor(level, pos.south(), baseTop, sideBottoms, 1, cell.water(), hot),
                sideModeFor(level, pos.west(), baseTop, sideBottoms, 2, cell.water(), hot),
                sideModeFor(level, pos.east(), baseTop, sideBottoms, 3, cell.water(), hot)
        };
        if (coveredAbove) {
            int color = hot ? FluidTextureUv.HOT_COLOR
                    : waterTint(level, pos, layers.getLast().tint(), cell.water());
            float red = ((color >> 16) & 0xFF) / 255.0F;
            float green = ((color >> 8) & 0xFF) / 255.0F;
            float blue = (color & 0xFF) / 255.0F;
            freeBox(consumer, pose, pos, 0.0, 0.0, 1.0, 1.0, 0.0, 1.0, 1.0,
                    red, green, blue, alpha, List.of(), null, sideModes, sideBottoms,
                    false, cell.water(), hot, false);
            return;
        }
        for (int index = 0; index < layers.size(); index++) {
            var layer = layers.get(index);
            double top = Math.min(ceiling, bottom + layer.height() * scale);
            int color = layerColor(level, pos, hot, cell.water(), cell.tint(),
                    layer.tint(), layers.size());
            float red = ((color >> 16) & 0xFF) / 255.0F;
            float green = ((color >> 8) & 0xFF) / 255.0F;
            float blue = (color & 0xFF) / 255.0F;
            boolean uppermost = index == layers.size() - 1;
            List<Integer> rims = uppermost ? rims(layers, index, volume) : List.of();
            boolean drawBottom = index == 0 && bottom <= 1.0e-9 && bottomOpen;
            double layerOffset = Math.min(SURFACE_OFFSET, Math.max(0.0, top - bottom) * 0.25);
            double cornerFallback = Math.min(ceiling, top + layerOffset);
            double[] corners = uppermost && cell.water()
                    ? corners(level, pos, cornerFallback, bottom, ceiling) : null;
            freeBox(consumer, pose, pos, 0.0, 0.0, 1.0, 1.0, bottom, top - bottom, ceiling,
                    red, green, blue, alpha, rims, corners, sideModes, sideBottoms,
                    !coveredAbove, cell.water(), hot, drawBottom);
            bottom = top;
        }
    }

    private static int sideModeFor(ClientLevel level, BlockPos neighbor, double ownTop,
                                   double[] bottoms, int index, boolean water, boolean hot) {
        LiquidFieldPayload.Cell neighborCell = LiquidFieldState.cellAt(neighbor);
        if (neighborCell != null) {
            if (neighborCell.water() == water && neighborCell.hot() == hot) {
                return 1;
            }
            double neighborTop = cellSurfaceHeight(level, neighbor, neighborCell);
            if (neighborTop >= ownTop - CLIFF_EPSILON) {
                return 1;
            }
            bottoms[index] = Math.max(0.0, Math.min(ownTop, neighborTop));
            return 4;
        }
        BlockState state = level.getBlockState(neighbor);
        if (state.getBlock() instanceof LiquidBlock && !(state.getBlock() instanceof SubstanceLiquidBlock)) {
            return 1;
        }
        if (state.hasProperty(BlockStateProperties.WATERLOGGED)
                && state.getValue(BlockStateProperties.WATERLOGGED)) {
            return 1;
        }
        if (state.isAir()) {
            return 0;
        }
        var shape = state.getShape(level, neighbor);
        if (shape.isEmpty()) {
            return 0;
        }
        if (!fullCube(shape)) {
            return 0;
        }
        return state.isSolidRender(level, neighbor) ? 2 : 3;
    }

    private static double cellSurfaceHeight(ClientLevel level, BlockPos pos,
                                            LiquidFieldPayload.Cell cell) {
        if (coveredAbove(level, pos)) {
            return 1.0;
        }
        BlockState state = level.getBlockState(pos);
        double capacity = state.getBlock() instanceof LiquidBlock
                && !(state.getBlock() instanceof SubstanceLiquidBlock)
                ? 1.0 : Math.max(1.0e-9, ContentCapacity.of(state, level, pos));
        double display = LiquidFieldState.displayVolume(pos, cell.volume());
        double ratio = Math.max(0.0, Math.min(1.0, display / capacity));
        if (state.hasProperty(BlockStateProperties.WATERLOGGED)
                && !(state.getBlock() instanceof LiquidBlock)) {
            VoxelShape shape = state.getShape(level, pos);
            if (!shape.isEmpty()) {
                double best = 0.0;
                for (AABB box : voidBoxes(state, shape)) {
                    double span = box.maxY - box.minY;
                    if (span <= 1.0e-4) {
                        continue;
                    }
                    double ceiling = Math.min(box.maxY, WATER_SURFACE);
                    best = Math.max(best, Math.min(ceiling, box.minY + ratio * span));
                }
                if (best > 0.0) {
                    return best;
                }
            }
        }
        return ratio * WATER_SURFACE;
    }

    private static boolean fullCube(VoxelShape shape) {
        var boxes = shape.toAabbs();
        if (boxes.size() != 1) {
            return false;
        }
        AABB box = boxes.getFirst();
        return box.minX <= 1.0e-4 && box.minY <= 1.0e-4 && box.minZ <= 1.0e-4
                && box.maxX >= 1.0 - 1.0e-4 && box.maxY >= 1.0 - 1.0e-4
                && box.maxZ >= 1.0 - 1.0e-4;
    }

    private static boolean freeBottom(ClientLevel level, BlockPos pos) {
        BlockPos below = pos.below();
        if (!level.hasChunkAt(below)) {
            return true;
        }
        if (LiquidFieldState.cellAt(below) != null) {
            return false;
        }
        BlockState state = level.getBlockState(below);
        if (state.getBlock() instanceof LiquidBlock
                && !(state.getBlock() instanceof SubstanceLiquidBlock)) {
            return false;
        }
        return state.isAir() || state.getShape(level, below).isEmpty();
    }

    private static double waterTop(ClientLevel level, BlockPos pos) {
        LiquidFieldPayload.Cell neighbor = LiquidFieldState.cellAt(pos);
        if (neighbor != null) {
            if (!neighbor.water()) {
                return Double.NaN;
            }
            double height = cellSurfaceHeight(level, pos, neighbor);
            return height + Math.min(SURFACE_OFFSET, height * 0.25);
        }
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof LiquidBlock && !(state.getBlock() instanceof SubstanceLiquidBlock)) {
            return Math.max(0.0, Math.min(1.0, state.getFluidState().getOwnHeight()));
        }
        return Double.NaN;
    }

    private static double corner(ClientLevel level, BlockPos a, BlockPos b, BlockPos c, BlockPos d,
                                 double fallback, double bottom, double ceiling) {
        double sum = 0.0;
        int count = 0;
        for (BlockPos pos : new BlockPos[]{a, b, c, d}) {
            double height = waterTop(level, pos);
            if (Double.isFinite(height)) {
                sum += height;
                count++;
            }
        }
        if (count == 0) {
            return fallback;
        }
        return Math.max(bottom, Math.min(ceiling, sum / count));
    }

    private static double[] corners(ClientLevel level, BlockPos pos, double fallback,
                                    double bottom, double ceiling) {
        return new double[]{
                corner(level, pos, pos.north(), pos.west(), pos.offset(-1, 0, -1), fallback, bottom, ceiling),
                corner(level, pos, pos.north(), pos.east(), pos.offset(1, 0, -1), fallback, bottom, ceiling),
                corner(level, pos, pos.south(), pos.west(), pos.offset(-1, 0, 1), fallback, bottom, ceiling),
                corner(level, pos, pos.south(), pos.east(), pos.offset(1, 0, 1), fallback, bottom, ceiling)
        };
    }

    private static boolean coveredAbove(ClientLevel level, BlockPos pos) {
        BlockPos above = pos.above();
        BlockState state = level.getBlockState(above);
        boolean open = state.isAir() || state.getBlock() instanceof LiquidBlock
                && !(state.getBlock() instanceof SubstanceLiquidBlock);
        return open && LiquidFieldState.cellAt(above) != null;
    }

    private static double neighborTop(ClientLevel level, BlockPos pos, double ownTop) {
        BlockState state = level.getBlockState(pos);
        if (!state.isAir() && !(state.getBlock() instanceof LiquidBlock)) {
            return 0.0;
        }
        LiquidFieldPayload.Cell neighbor = LiquidFieldState.cellAt(pos);
        if (neighbor != null) {
            if (neighbor.water() && coveredAbove(level, pos)) {
                return 1.0;
            }
            double display = LiquidFieldState.displayVolume(pos, neighbor.volume());
            double capacity = Math.max(1.0e-9, ContentCapacity.of(state, level, pos));
            double ratio = Math.min(1.0, display / capacity);
            return neighbor.water()
                    ? LiquidVolume.renderSurfaceHeight(ratio)
                    : ratio;
        }
        if (state.getBlock() instanceof LiquidBlock
                && !(state.getBlock() instanceof SubstanceLiquidBlock)) {
            return Math.max(0.0, Math.min(ownTop,
                    state.getFluidState().getOwnHeight()));
        }
        return 0.0;
    }

    private static void freeBox(VertexConsumer consumer, PoseStack.Pose pose, BlockPos pos,
                                double minX, double minZ, double maxX, double maxZ,
                                double bottom, double height, double ceiling,
                                float red, float green, float blue, float alpha,
                                List<Integer> rims, double[] corners, int[] sideModes,
                                double[] sideBottoms, boolean drawTop, boolean water,
                                boolean hot, boolean drawBottom) {
        if (height <= 1.0e-4) {
            return;
        }
        double offset = Math.min(SURFACE_OFFSET, height * 0.25);
        double top = Math.min(ceiling + FILM, bottom + height + offset);
        if (!drawTop) {
            top = Math.min(ceiling, bottom + height);
        }
        if (top - bottom <= 1.0e-4) {
            return;
        }
        double nw = corners == null ? top : corners[0];
        double ne = corners == null ? top : corners[1];
        double sw = corners == null ? top : corners[2];
        double se = corners == null ? top : corners[3];
        boolean slope = Math.abs(nw - top) > 0.002 || Math.abs(ne - top) > 0.002
                || Math.abs(sw - top) > 0.002 || Math.abs(se - top) > 0.002;
        if (drawTop) {
            if (slope) {
                quad(consumer, pose, pos,
                        minX, sw, maxZ,
                        maxX, se, maxZ,
                        maxX, ne, minZ,
                        minX, nw, minZ,
                        0.0F, 1.0F, 0.0F, red, green, blue, alpha);
            } else {
                surface(consumer, pose, pos, minX, minZ, maxX, maxZ, top,
                        red, green, blue, alpha, rims);
            }
        }
        if (drawBottom) {
            quad(consumer, pose, pos,
                    minX, bottom, maxZ,
                    maxX, bottom, maxZ,
                    maxX, bottom, minZ,
                    minX, bottom, minZ,
                    0.0F, -1.0F, 0.0F, red, green, blue, alpha);
        }
        float shade = water || hot ? 0.92F : SIDE_SHADE;
        float sideRed = red * shade;
        float sideGreen = green * shade;
        float sideBlue = blue * shade;
        int northMode = sideModes == null ? 0 : sideModes[0];
        int southMode = sideModes == null ? 0 : sideModes[1];
        int westMode = sideModes == null ? 0 : sideModes[2];
        int eastMode = sideModes == null ? 0 : sideModes[3];
        double northZ = northMode == 3 ? minZ + 0.001 : minZ;
        double southZ = southMode == 3 ? maxZ - 0.001 : maxZ;
        double westX = westMode == 3 ? minX + 0.001 : minX;
        double eastX = eastMode == 3 ? maxX - 0.001 : maxX;
        double northBottom = northMode == 4 && sideBottoms != null ? sideBottoms[0] : bottom;
        double southBottom = southMode == 4 && sideBottoms != null ? sideBottoms[1] : bottom;
        double westBottom = westMode == 4 && sideBottoms != null ? sideBottoms[2] : bottom;
        double eastBottom = eastMode == 4 && sideBottoms != null ? sideBottoms[3] : bottom;
        if (northMode == 0 || northMode == 3 || northMode == 4) {
            if (Math.max(nw, ne) > northBottom + 0.002) {
                quad(consumer, pose, pos,
                        minX, northBottom, northZ,
                        maxX, northBottom, northZ,
                        maxX, Math.max(northBottom, ne), northZ,
                        minX, Math.max(northBottom, nw), northZ,
                        0.0F, 0.0F, -1.0F, sideRed, sideGreen, sideBlue, alpha);
            }
        }
        if (southMode == 0 || southMode == 3 || southMode == 4) {
            if (Math.max(sw, se) > southBottom + 0.002) {
                quad(consumer, pose, pos,
                        maxX, southBottom, southZ,
                        minX, southBottom, southZ,
                        minX, Math.max(southBottom, sw), southZ,
                        maxX, Math.max(southBottom, se), southZ,
                        0.0F, 0.0F, 1.0F, sideRed, sideGreen, sideBlue, alpha);
            }
        }
        if (westMode == 0 || westMode == 3 || westMode == 4) {
            if (Math.max(nw, sw) > westBottom + 0.002) {
                quad(consumer, pose, pos,
                        westX, westBottom, maxZ,
                        westX, westBottom, minZ,
                        westX, Math.max(westBottom, nw), minZ,
                        westX, Math.max(westBottom, sw), maxZ,
                        -1.0F, 0.0F, 0.0F, sideRed, sideGreen, sideBlue, alpha);
            }
        }
        if (eastMode == 0 || eastMode == 3 || eastMode == 4) {
            if (Math.max(ne, se) > eastBottom + 0.002) {
                quad(consumer, pose, pos,
                        eastX, eastBottom, minZ,
                        eastX, eastBottom, maxZ,
                        eastX, Math.max(eastBottom, se), maxZ,
                        eastX, Math.max(eastBottom, ne), minZ,
                        1.0F, 0.0F, 0.0F, sideRed, sideGreen, sideBlue, alpha);
            }
        }
    }

    private static void drawNatural(VertexConsumer consumer, PoseStack.Pose pose,
                                    ClientLevel level, Vec3 camera) {
        sprite = waterSprite;
        sideSprite = waterFlowSprite;
        for (BlockPos pos : NaturalWaterlogged.positions()) {
            int tint = waterTint(level, pos, FluidRules.get().anchor("neutral").tint(), true);
            float red = ((tint >> 16) & 0xFF) / 255.0F;
            float green = ((tint >> 8) & 0xFF) / 255.0F;
            float blue = (tint & 0xFF) / 255.0F;            if (LiquidFieldState.has(pos)
                    || camera.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)
                    > RENDER_DISTANCE * RENDER_DISTANCE
                    || (Math.floor(camera.x) == pos.getX() && Math.floor(camera.y) == pos.getY()
                    && Math.floor(camera.z) == pos.getZ())) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (!ContentCapacity.containedVoid(state, level, pos)) {
                continue;
            }
            light = LevelRenderer.getLightColor(level, pos);
            VoxelShape shape = state.getShape(level, pos);
            if (shape.isEmpty()) {
                continue;
            }
            List<AABB> voids = voidBoxes(state, shape);
            for (AABB box : voids) {
                double top = Math.min(box.maxY, WATER_SURFACE);
                if (top - box.minY <= 1.0e-4) {
                    continue;
                }
                waterBox(consumer, pose, level, pos, shape, voids, box,
                        box.minY, top, red, green, blue, 0.78F, List.of());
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

    private static void waterBox(VertexConsumer consumer, PoseStack.Pose pose, ClientLevel level,
                                 BlockPos pos, VoxelShape shape, List<AABB> voids, AABB box,
                                 double low, double high,
                                 float red, float green, float blue, float alpha,
                                 List<Integer> rims) {
        if (high - low <= 1.0e-4) {
            return;
        }
        double centerX = (box.minX + box.maxX) / 2.0;
        double centerZ = (box.minZ + box.maxZ) / 2.0;
        double centerY = (low + high) / 2.0;
        double cap = high > WATER_SURFACE + 1.0e-6
                ? box.maxY - 1.0e-4
                : Math.min(box.maxY - 1.0e-4, WATER_SURFACE + FILM);
        double top = Math.min(cap, high + Math.min(SURFACE_OFFSET, (high - low) * 0.25));
        if (!covered(shape, voids, box, centerX, high + 0.001, centerZ)
                && !hiddenByNeighbor(level, pos, Direction.UP, box, centerX, high, centerZ)) {
            surface(consumer, pose, pos, box.minX, box.minZ, box.maxX, box.maxZ, top,
                    red, green, blue, alpha, rims);
        }
        float sideRed = red * SIDE_SHADE;
        float sideGreen = green * SIDE_SHADE;
        float sideBlue = blue * SIDE_SHADE;
        double southLow = sideBottom(level, pos, Direction.SOUTH, shape, voids, box,
                low, high, centerX, centerY, box.maxZ + 0.001);
        if (!Double.isNaN(southLow)) {
            quad(consumer, pose, pos,
                    box.minX, southLow, box.maxZ,
                    box.maxX, southLow, box.maxZ,
                    box.maxX, top, box.maxZ,
                    box.minX, top, box.maxZ,
                    0.0F, 0.0F, 1.0F, sideRed, sideGreen, sideBlue, alpha);
        }
        double northLow = sideBottom(level, pos, Direction.NORTH, shape, voids, box,
                low, high, centerX, centerY, box.minZ - 0.001);
        if (!Double.isNaN(northLow)) {
            quad(consumer, pose, pos,
                    box.minX, northLow, box.minZ,
                    box.maxX, northLow, box.minZ,
                    box.maxX, top, box.minZ,
                    box.minX, top, box.minZ,
                    0.0F, 0.0F, -1.0F, sideRed, sideGreen, sideBlue, alpha);
        }
        double eastLow = sideBottom(level, pos, Direction.EAST, shape, voids, box,
                low, high, box.maxX + 0.001, centerY, centerZ);
        if (!Double.isNaN(eastLow)) {
            quad(consumer, pose, pos,
                    box.maxX, eastLow, box.minZ,
                    box.maxX, eastLow, box.maxZ,
                    box.maxX, top, box.maxZ,
                    box.maxX, top, box.minZ,
                    1.0F, 0.0F, 0.0F, sideRed, sideGreen, sideBlue, alpha);
        }
        double westLow = sideBottom(level, pos, Direction.WEST, shape, voids, box,
                low, high, box.minX - 0.001, centerY, centerZ);
        if (!Double.isNaN(westLow)) {
            quad(consumer, pose, pos,
                    box.minX, westLow, box.maxZ,
                    box.minX, westLow, box.minZ,
                    box.minX, top, box.minZ,
                    box.minX, top, box.maxZ,
                    -1.0F, 0.0F, 0.0F, sideRed, sideGreen, sideBlue, alpha);
        }
    }

    private static double sideBottom(ClientLevel level, BlockPos pos, Direction direction,
                                     VoxelShape shape, List<AABB> voids, AABB box,
                                     double low, double high, double sampleX, double sampleY,
                                     double sampleZ) {
        if (covered(shape, voids, box, sampleX, sampleY, sampleZ)) {
            return Double.NaN;
        }
        BlockPos neighbor = pos.relative(direction);
        if (!level.hasChunkAt(neighbor)) {
            return low;
        }
        LiquidFieldPayload.Cell cell = LiquidFieldState.cellAt(neighbor);
        if (cell != null) {
            double neighborTop = cellSurfaceHeight(level, neighbor, cell);
            if (neighborTop >= high - CLIFF_EPSILON) {
                return Double.NaN;
            }
            return Math.max(low, neighborTop - 0.0005);
        }
        if (hiddenByNeighbor(level, pos, direction, box, sampleX, sampleY, sampleZ)) {
            return Double.NaN;
        }
        return low;
    }

    private static boolean hiddenByNeighbor(ClientLevel level, BlockPos pos, Direction direction,
                                            AABB box, double faceX, double faceY, double faceZ) {
        boolean atEdge = switch (direction) {
            case EAST -> box.maxX >= 1.0 - 1.0e-4;
            case WEST -> box.minX <= 1.0e-4;
            case SOUTH -> box.maxZ >= 1.0 - 1.0e-4;
            case NORTH -> box.minZ <= 1.0e-4;
            case UP -> box.maxY >= 1.0 - 1.0e-4;
            case DOWN -> box.minY <= 1.0e-4;
        };
        if (!atEdge) {
            return false;
        }
        BlockPos neighborPos = pos.relative(direction);
        if (!level.hasChunkAt(neighborPos)) {
            return false;
        }
        if (LiquidFieldState.cellAt(neighborPos) != null) {
            return true;
        }
        BlockState neighborState = level.getBlockState(neighborPos);
        if (neighborState.isAir() || neighborState.getBlock() instanceof LiquidBlock) {
            return false;
        }
        if (!neighborState.isSolidRender(level, neighborPos)) {
            return false;
        }
        double sampleX = direction == Direction.WEST ? 0.999
                : direction == Direction.EAST ? 0.001 : faceX;
        double sampleZ = direction == Direction.NORTH ? 0.999
                : direction == Direction.SOUTH ? 0.001 : faceZ;
        double sampleY = direction == Direction.UP ? 0.001
                : direction == Direction.DOWN ? 0.999
                : Math.max(box.minY + 0.001, Math.min(box.maxY - 0.001, faceY));
        VoxelShape neighborShape = neighborState.getShape(level, neighborPos);
        if (inside(neighborShape, sampleX, sampleY, sampleZ)) {
            return true;
        }
        return direction.getAxis().isHorizontal()
                && ContentCapacity.containedVoid(neighborState, level, neighborPos);
    }

    private static int layerColor(ClientLevel level, BlockPos pos, boolean hot, boolean water,
                                  int cellTint, int layerTint, int layerCount) {
        if (hot) {
            return FluidTextureUv.HOT_COLOR;
        }
        if (water && (layerCount <= 1 || layerTint == cellTint)) {
            return waterTint(level, pos, layerTint, true);
        }
        return layerTint;
    }

    private static int waterTint(ClientLevel level, BlockPos pos, int fallback, boolean water) {
        if (!water) {
            return fallback;
        }
        int neutral = FluidRules.get().anchor("neutral").tint();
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
                            double bottom, double height, double ceiling,
                            float red, float green, float blue, float alpha,
                            List<Integer> rims) {
        if (height <= 1.0e-4) {
            return;
        }
        double offset = Math.min(SURFACE_OFFSET, height * 0.25);
        double top = Math.min(ceiling + FILM, bottom + height + offset);
        if (top - bottom <= 1.0e-4) {
            return;
        }
        surface(consumer, pose, pos, minX, minZ, maxX, maxZ, top,
                red, green, blue, alpha, rims);
        float sideRed = red * SIDE_SHADE;
        float sideGreen = green * SIDE_SHADE;
        float sideBlue = blue * SIDE_SHADE;
        quad(consumer, pose, pos,
                minX, bottom, minZ,
                maxX, bottom, minZ,
                maxX, top, minZ,
                minX, top, minZ,
                0.0F, 0.0F, -1.0F, sideRed, sideGreen, sideBlue, alpha);
        quad(consumer, pose, pos,
                maxX, bottom, maxZ,
                minX, bottom, maxZ,
                minX, top, maxZ,
                maxX, top, maxZ,
                0.0F, 0.0F, 1.0F, sideRed, sideGreen, sideBlue, alpha);
        quad(consumer, pose, pos,
                minX, bottom, maxZ,
                minX, bottom, minZ,
                minX, top, minZ,
                minX, top, maxZ,
                -1.0F, 0.0F, 0.0F, sideRed, sideGreen, sideBlue, alpha);
        quad(consumer, pose, pos,
                maxX, bottom, minZ,
                maxX, bottom, maxZ,
                maxX, top, maxZ,
                maxX, top, minZ,
                1.0F, 0.0F, 0.0F, sideRed, sideGreen, sideBlue, alpha);
    }

    private static void surface(VertexConsumer consumer, PoseStack.Pose pose, BlockPos pos,
                                double minX, double minZ, double maxX, double maxZ, double y,
                                float red, float green, float blue, float alpha,
                                List<Integer> rims) {
        quad(consumer, pose, pos,
                minX, y, maxZ,
                maxX, y, maxZ,
                maxX, y, minZ,
                minX, y, minZ,
                0.0F, 1.0F, 0.0F, red, green, blue, alpha);
        double inset = 0.0;
        for (int rim : rims) {
            if (Math.min(maxX - minX, maxZ - minZ) <= (inset + RIM) * 2.0) {
                break;
            }
            ring(consumer, pose, pos, minX + inset, minZ + inset, maxX - inset, maxZ - inset,
                    y, rim, alpha);
            inset += RIM;
        }
    }

    private static List<Integer> rims(List<LiquidFieldPayload.Layer> layers, int uppermost,
                                      double volume) {
        if (layers.size() <= 1) {
            return List.of();
        }
        if (uppermost == 0 && layers.getFirst().height() >= volume * 0.9) {
            return List.of();
        }
        int[] tints = new int[layers.size()];
        for (int index = 0; index < layers.size(); index++) {
            tints[index] = layers.get(index).tint();
        }
        return LiquidSurfaceColors.rims(tints, uppermost);
    }

    private static void ring(VertexConsumer consumer, PoseStack.Pose pose, BlockPos pos,
                             double minX, double minZ, double maxX, double maxZ, double y,
                             int rim, float alpha) {
        if (rim < 0) {
            return;
        }
        double width = Math.min(RIM, Math.min(maxX - minX, maxZ - minZ) * 0.25);
        if (width <= 1.0e-4) {
            return;
        }
        double insetX0 = minX + width;
        double insetX1 = maxX - width;
        double insetZ0 = minZ + width;
        double insetZ1 = maxZ - width;
        double lifted = y + 0.0005;
        float red = ((rim >> 16) & 0xFF) / 255.0F;
        float green = ((rim >> 8) & 0xFF) / 255.0F;
        float blue = (rim & 0xFF) / 255.0F;
        float rimAlpha = Math.min(1.0F, alpha + 0.2F);
        quad(consumer, pose, pos,
                minX, lifted, minZ,
                minX, lifted, insetZ0,
                maxX, lifted, insetZ0,
                maxX, lifted, minZ,
                0.0F, 1.0F, 0.0F, red, green, blue, rimAlpha);
        quad(consumer, pose, pos,
                minX, lifted, insetZ1,
                minX, lifted, maxZ,
                maxX, lifted, maxZ,
                maxX, lifted, insetZ1,
                0.0F, 1.0F, 0.0F, red, green, blue, rimAlpha);
        quad(consumer, pose, pos,
                minX, lifted, insetZ0,
                minX, lifted, insetZ1,
                insetX0, lifted, insetZ1,
                insetX0, lifted, insetZ0,
                0.0F, 1.0F, 0.0F, red, green, blue, rimAlpha);
        quad(consumer, pose, pos,
                insetX1, lifted, insetZ0,
                insetX1, lifted, insetZ1,
                maxX, lifted, insetZ1,
                maxX, lifted, insetZ0,
                0.0F, 1.0F, 0.0F, red, green, blue, rimAlpha);
    }

    private static void quad(VertexConsumer consumer, PoseStack.Pose pose, BlockPos pos,
                             double xa, double ya, double za, double xb, double yb, double zb,
                             double xc, double yc, double zc, double xd, double yd, double zd,
                             float nx, float ny, float nz, float red, float green, float blue,
                             float alpha) {
        double ox = pos.getX();
        double oy = pos.getY();
        double oz = pos.getZ();
        TextureAtlasSprite tex = FluidTextureUv.verticalFace(ny) && sideSprite != null
                ? sideSprite : sprite;
        float u0 = tex.getU0();
        float u1 = tex.getU1();
        float v0 = tex.getV0();
        float v1 = tex.getV1();
        double[] xs = {xa, xb, xc, xd};
        double[] ys = {ya, yb, yc, yd};
        double[] zs = {za, zb, zc, zd};
        float[] us = new float[4];
        float[] vs = new float[4];
        for (int index = 0; index < 4; index++) {
            double[] uv = FluidTextureUv.map(u0, u1, v0, v1, nx, ny, nz,
                    xs[index], ys[index], zs[index]);
            us[index] = (float) uv[0];
            vs[index] = (float) uv[1];
        }
        emit(consumer, pose, xa + ox, ya + oy, za + oz, xb + ox, yb + oy, zb + oz,
                xc + ox, yc + oy, zc + oz, xd + ox, yd + oy, zd + oz,
                nx, ny, nz, red, green, blue, alpha, us, vs);
    }

    private static void emit(VertexConsumer consumer, PoseStack.Pose pose,
                             double xa, double ya, double za, double xb, double yb, double zb,
                             double xc, double yc, double zc, double xd, double yd, double zd,
                             float nx, float ny, float nz, float red, float green, float blue,
                             float alpha, float[] us, float[] vs) {
        consumer.addVertex(pose, (float) xa, (float) ya, (float) za)
                .setColor(red, green, blue, alpha).setUv(us[0], vs[0])
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose, nx, ny, nz);
        consumer.addVertex(pose, (float) xb, (float) yb, (float) zb)
                .setColor(red, green, blue, alpha).setUv(us[1], vs[1])
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose, nx, ny, nz);
        consumer.addVertex(pose, (float) xc, (float) yc, (float) zc)
                .setColor(red, green, blue, alpha).setUv(us[2], vs[2])
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose, nx, ny, nz);
        consumer.addVertex(pose, (float) xd, (float) yd, (float) zd)
                .setColor(red, green, blue, alpha).setUv(us[3], vs[3])
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose, nx, ny, nz);
    }
}
