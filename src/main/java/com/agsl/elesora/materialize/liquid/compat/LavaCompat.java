package com.agsl.elesora.materialize.liquid.compat;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.conversion.ConversionHolder;
import com.agsl.elesora.binding.conversion.ConversionSpec;
import com.agsl.elesora.materialize.liquid.ContentLedger;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.FluidProperties;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.equilibrium.AqueousView;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.liquid.world.LiquidGeometry;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public final class LavaCompat {
    private LavaCompat() {
    }

    public static int tick(ServerLevel level, ElementTable table, Iterable<BlockPos> positions) {
        if (level == null || table == null || positions == null) {
            return 0;
        }
        Set<BlockPos> candidates = new TreeSet<>();
        for (BlockPos pos : positions) {
            if (pos == null) {
                continue;
            }
            BlockPos base = pos.immutable();
            candidates.add(base);
            for (Direction direction : Direction.values()) {
                candidates.add(base.relative(direction));
            }
        }
        int changed = 0;
        for (BlockPos pos : candidates) {
            if (react(level, table, pos)) {
                changed++;
            }
        }
        return changed;
    }

    private static boolean react(ServerLevel level, ElementTable table, BlockPos pos) {
        if (!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos)) {
            return false;
        }
        FluidContent content = FluidServerRuntime.cell(level, pos);
        if (content.empty()) {
            return false;
        }
        FluidProperties properties = FluidProperties.of(table, content);
        AqueousView view = AqueousView.of(table, content,
                FluidServerRuntime.waterLikeSpecies(level), FluidServerRuntime.primaryWater(level),
                FluidRules.get().v1().aqueous());
        if (properties.hot()) {
            return coolHot(level, table, pos, content);
        }
        if (view.aqueous()) {
            return coolVanillaLava(level, table, pos);
        }
        return false;
    }

    private static boolean coolHot(ServerLevel level, ElementTable table, BlockPos pos,
                                   FluidContent content) {
        double full = LiquidGeometry.fullVolume();
        double hotVolume = hotSpeciesVolume(table, content);
        double hotCapacity = Math.max(full, LiquidGeometry.capacity(level.getBlockState(pos), level, pos));
        if (hotVolume < hotCapacity * 0.5 - 1.0e-9) {
            return false;
        }
        BlockPos waterBelow = null;
        boolean waterAround = false;
        for (Direction direction : Direction.values()) {
            BlockPos neighbor = pos.relative(direction);
            if (!level.hasChunkAt(neighbor) || level.isOutsideBuildHeight(neighbor)) {
                continue;
            }
            if (!isWater(level, table, neighbor)) {
                continue;
            }
            double waterVolume = isWaterAmountEnough(level, table, neighbor, full);
            if (waterVolume < full * 0.25 - 1.0e-9) {
                continue;
            }
            if (direction == Direction.DOWN) {
                waterBelow = neighbor.immutable();
            } else {
                waterAround = true;
            }
        }
        if (waterBelow != null) {
            String waterFluid = FluidRules.get().anchor("neutral").fluid();
            Block target = coolingTarget("lava_above", waterFluid, fluidBlockState(waterFluid));
            if (target == null) {
                return false;
            }
            FluidContent belowContent = FluidServerRuntime.cell(level, waterBelow);
            recordConsumed(level, table, content);
            if (!belowContent.empty()) {
                recordConsumed(level, table, belowContent);
                FluidServerRuntime.clearCell(level, waterBelow);
            }
            FluidServerRuntime.clearCell(level, pos);
            level.setBlock(waterBelow, target.defaultBlockState(), 3);
            return true;
        }
        if (!waterAround) {
            return false;
        }
        String method = VolumeModel.volume(table, content) >= LiquidGeometry.fullVolume() - 1.0e-9
                ? "water" : "water_flow";
        String lavaFluid = FluidRules.get().anchor("hot").fluid();
        Block target = coolingTarget(method, lavaFluid, fluidBlockState(lavaFluid));
        if (target == null) {
            return false;
        }
        recordConsumed(level, table, content);
        FluidServerRuntime.clearCell(level, pos);
        level.setBlock(pos, target.defaultBlockState(), 3);
        return true;
    }

    private static boolean coolVanillaLava(ServerLevel level, ElementTable table, BlockPos pos) {
        double full = LiquidGeometry.fullVolume();
        for (Direction direction : Direction.values()) {
            BlockPos neighbor = pos.relative(direction);
            if (!level.hasChunkAt(neighbor) || level.isOutsideBuildHeight(neighbor)) {
                continue;
            }
            BlockState state = level.getBlockState(neighbor);
            if (!state.getFluidState().is(FluidTags.LAVA)) {
                continue;
            }
            FluidContent neighborCell = FluidServerRuntime.cell(level, neighbor);
            if (!neighborCell.empty()
                    && hotSpeciesVolume(table, neighborCell) < full * 0.5 - 1.0e-9) {
                continue;
            }
            String method = state.getFluidState().isSource() ? "water" : "water_flow";
            String lavaFluid = FluidRules.get().anchor("hot").fluid();
            Block target = coolingTarget(method, lavaFluid, state);
            if (target == null) {
                continue;
            }
            if (!neighborCell.empty()) {
                recordConsumed(level, table, neighborCell);
                FluidServerRuntime.clearCell(level, neighbor);
            }
            level.setBlock(neighbor, target.defaultBlockState(), 3);
            return true;
        }
        return false;
    }

    private static void recordConsumed(ServerLevel level, ElementTable table, FluidContent content) {
        if (content == null || content.empty()) {
            return;
        }
        for (Map.Entry<CompositionData, Double> entry : content.amounts().entrySet()) {
            double volume = VolumeModel.volume(table, Map.of(entry.getKey(), entry.getValue()));
            ContentLedger.addEnvironment(level, entry.getKey(), entry.getValue(), volume);
        }
    }

    private static double hotSpeciesVolume(ElementTable table, FluidContent content) {
        double total = 0.0;
        for (Map.Entry<com.agsl.elesora.binding.CompositionData, Double> entry
                : content.amounts().entrySet()) {
            FluidContent single = new FluidContent(Map.of(entry.getKey(), entry.getValue()),
                    content.temperature());
            if (FluidProperties.of(table, single).hot()) {
                total += VolumeModel.volume(table, single);
            }
        }
        return total;
    }

    private static double isWaterAmountEnough(ServerLevel level, ElementTable table, BlockPos pos,
                                               double full) {
        FluidContent content = FluidServerRuntime.cell(level, pos);
        if (!content.empty()) {
            return VolumeModel.volume(table, content);
        }
        return isWater(level, table, pos) ? full : 0.0;
    }

    private static boolean isWater(ServerLevel level, ElementTable table, BlockPos pos) {
        FluidContent content = FluidServerRuntime.cell(level, pos);
        if (!content.empty()) {
            return AqueousView.of(table, content, FluidServerRuntime.waterLikeSpecies(level),
                    FluidServerRuntime.primaryWater(level), FluidRules.get().v1().aqueous()).aqueous();
        }
        return level.getBlockState(pos).getFluidState().is(FluidTags.WATER);
    }

    private static BlockState fluidBlockState(String fluidId) {
        ResourceLocation id = ResourceLocation.tryParse(fluidId);
        Block block = id == null ? null : BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
        return block == null ? Blocks.AIR.defaultBlockState() : block.defaultBlockState();
    }

    private static Block coolingTarget(String method, String sourceId, BlockState sourceState) {
        ResourceLocation source = ResourceLocation.tryParse(sourceId);
        if (source == null) {
            return null;
        }
        for (ConversionSpec spec : ConversionHolder.all()) {
            if (!"cooling".equals(spec.kind()) || !method.equals(spec.method())) {
                continue;
            }
            for (ConversionSpec.Pair pair : spec.pairs()) {
                if (!matches(pair.from(), source, sourceState)) {
                    continue;
                }
                ResourceLocation targetId = pair.to().location();
                Block target = BuiltInRegistries.BLOCK.getOptional(targetId).orElse(null);
                if (target != null) {
                    return target;
                }
            }
        }
        return null;
    }

    private static boolean matches(ConversionSpec.Selector selector, ResourceLocation sourceId,
                                   BlockState sourceState) {
        if (!selector.tag()) {
            return sourceId.equals(selector.location());
        }
        return sourceState.is(TagKey.create(Registries.BLOCK, selector.location()));
    }
}
