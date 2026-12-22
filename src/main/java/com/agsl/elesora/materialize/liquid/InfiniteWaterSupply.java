package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.content.ModFluids;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.neoforge.event.EventHooks;

import java.util.IdentityHashMap;
import java.util.Map;

public final class InfiniteWaterSupply {
    private InfiniteWaterSupply() {
    }

    public static boolean refill(ServerLevel level, BlockPos pos, SubstanceLiquidBlockEntity holder) {
        return !holder.recovering() && fill(level, pos, holder);
    }

    static void tickField(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) {
            return;
        }
        ContentField field = ContentField.get(level);
        BlockState state = level.getBlockState(pos);
        if (!state.isAir() && (!field.nativeOwned(pos) || !(state.getBlock() instanceof LiquidBlock)
                || state.getBlock() instanceof SubstanceLiquidBlock)) {
            return;
        }
        ContentCell cell = field.cell(pos);
        ResourceLocation item = ResourceLocation.tryParse(FluidRules.get().anchor("neutral").item());
        CompositionData water = item == null ? CompositionData.EMPTY : ReservoirHeat.compositionOf(item);
        if (cell.empty() || water.empty() || cell.moles().size() != 1 || !cell.moles().containsKey(water)) {
            return;
        }
        if (!pureSource(cell, water)) {
            fill(level, pos, null);
            cell = ContentField.get(level).cell(pos);
        }
        if (pureSource(cell, water)) {
            createAdjacent(level, pos);
        }
    }

    public static boolean createAdjacent(ServerLevel level, BlockPos origin) {
        boolean created = false;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos target = origin.relative(direction);
            if (level.hasChunkAt(target) && !level.isOutsideBuildHeight(target)
                    && level.getBlockState(target).isAir()
                    && ContentField.get(level).cell(target).empty()) {
                created |= fill(level, target, null);
            }
        }
        return created;
    }

    public static boolean promoteLegacy(ServerLevel level, BlockPos pos) {
        return fill(level, pos, null);
    }

    static boolean promoteNative(ServerLevel level, BlockPos pos) {
        return fill(level, pos, null);
    }

    public static boolean interceptNativeCreation(ServerLevel level, BlockPos pos, FluidState state) {
        if (!state.isSource()) {
            return false;
        }
        var anchor = FluidRules.get().anchor("neutral");
        ResourceLocation item = ResourceLocation.tryParse(anchor.item());
        if (item == null) {
            return false;
        }
        boolean water = ReservoirRules.Holder.get().reservoirs().stream()
                .anyMatch(entry -> entry.composition().equals(item) && Reservoir.matches(state, entry.fluid()));
        BlockState target = level.getBlockState(pos);
        if (!water || !(target.isAir() || target.getBlock() instanceof LiquidBlock
                && !(target.getBlock() instanceof SubstanceLiquidBlock))) {
            return false;
        }
        fill(level, pos, null);
        return true;
    }

    private static boolean fill(ServerLevel level, BlockPos pos, SubstanceLiquidBlockEntity holder) {
        var table = ElementTableHolder.get();
        ContentField field = ContentField.get(level);
        ContentCell current = holder == null ? field.cell(pos) : holder.cell();
        if (table == null || holder != null && current.empty() || current.volume() >= LiquidVolume.FULL) {
            return false;
        }
        var anchor = FluidRules.get().anchor("neutral");
        ResourceLocation fluidId = ResourceLocation.tryParse(anchor.fluid());
        ResourceLocation itemId = ResourceLocation.tryParse(anchor.item());
        if (fluidId == null || itemId == null) {
            return false;
        }
        var fluid = BuiltInRegistries.FLUID.getOptional(fluidId).orElse(null);
        if (fluid == null) {
            return false;
        }
        ReservoirRules.Entry rule = null;
        for (var entry : ReservoirRules.Holder.get().reservoirs()) {
            if (entry.composition().equals(itemId)
                    && Reservoir.matches(fluid.defaultFluidState(), entry.fluid())) {
                rule = entry;
                break;
            }
        }
        if (rule == null) {
            return false;
        }
        BlockState targetBefore = level.getBlockState(pos);
        boolean projection = holder == null && field.nativeOwned(pos) && !current.empty()
                && targetBefore.getBlock() instanceof LiquidBlock
                && !(targetBefore.getBlock() instanceof SubstanceLiquidBlock);
        boolean nativeFlow = holder == null && !targetBefore.isAir()
                && targetBefore.getBlock() instanceof LiquidBlock
                && !(targetBefore.getBlock() instanceof SubstanceLiquidBlock)
                && !targetBefore.getFluidState().isSource()
                && Reservoir.matches(targetBefore.getFluidState(), rule.fluid());
        var ownership = nativeFlow ? ReservoirHeat.ownership(level, rule, pos)
                : ReservoirHeat.Ownership.UNOWNED;
        boolean legacyFlow = nativeFlow && ownership == ReservoirHeat.Ownership.OWNED;
        if (nativeFlow && ownership == ReservoirHeat.Ownership.UNKNOWN) {
            return false;
        }
        if (holder == null && !targetBefore.isAir() && !nativeFlow && !projection) {
            return false;
        }
        CompositionData water = ReservoirHeat.compositionOf(rule);
        if (water.empty() || !current.empty()
                && (current.moles().size() != 1 || !current.moles().containsKey(water))) {
            return false;
        }
        BlockState vanillaWater = fluid.defaultFluidState().createLegacyBlock();
        Map<ReservoirHeat.State, Integer> legacySources = new IdentityHashMap<>();
        int sources = 0;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos next = pos.relative(direction);
            if (!level.hasChunkAt(next)) {
                continue;
            }
            BlockState actual = level.getBlockState(next);
            if (Shapes.mergedFaceOccludes(targetBefore.getCollisionShape(level, pos),
                    actual.getCollisionShape(level, next), direction)) {
                continue;
            }
            if (level.getBlockEntity(next) instanceof SubstanceLiquidBlockEntity neighbor) {
                if (!neighbor.recovering() && pureSource(neighbor.cell(), water)
                        && EventHooks.canCreateFluidSource(level, next, vanillaWater)) {
                    sources++;
                }
            } else if (pureFieldSource(level, next, field.cell(next), water)
                    && EventHooks.canCreateFluidSource(level, next, vanillaWater)) {
                sources++;
            } else if (actual.getFluidState().isSource()
                    && Reservoir.matches(actual.getFluidState(), rule.fluid())
                    && EventHooks.canCreateFluidSource(level, next, actual)
                    && nativeSource(level, next, rule, water, legacySources)) {
                sources++;
            }
        }
        if (sources < 2) {
            return false;
        }
        BlockPos below = pos.below();
        if (!level.hasChunkAt(below) || level.isOutsideBuildHeight(below)) {
            return false;
        }
        BlockState support = level.getBlockState(below);
        boolean supported = support.isSolid();
        if (level.getBlockEntity(below) instanceof SubstanceLiquidBlockEntity lower) {
            supported |= !lower.recovering() && pureSource(lower.cell(), water);
        } else if (!supported) {
            supported |= pureFieldSource(level, below, field.cell(below), water)
                    || support.getFluidState().isSource()
                    && Reservoir.matches(support.getFluidState(), rule.fluid())
                    && nativeSource(level, below, rule, water, legacySources);
        }
        if (!supported || holder != null && holder.cell() != current
                || holder == null && (!level.getBlockState(pos).equals(targetBefore)
                || !field.cell(pos).equals(current))) {
            return false;
        }
        double missing = LiquidVolume.FULL - current.volume();
        ContentCell added = ContentCell.fromVolume(table, water, missing, rule.temperature());
        ContentCell result = added.empty() ? null : LiquidTransfer.credit(table, current, added);
        if (result == null || holder != null && holder.cell() != current) {
            return false;
        }
        if (holder == null && (targetBefore.isAir() || projection || nativeFlow && !legacyFlow)) {
            if (nativeFlow) {
                field.claimNative(pos, rule.fluid(), "");
            }
            field.put(pos, result);
            ContentLedger.addEnvironment(level, water, -added.totalMoles(), -added.volume());
            HeatLedger.addEnvironment(level, -HeatCapacity.of(table, added) * added.temperature());
            LiquidFieldManager.sync(level, pos);
            return true;
        }
        if (holder == null) {
            BlockState replacement = ModFluids.SUBSTANCE.get().defaultFluidState().createLegacyBlock()
                    .setValue(LiquidBlock.LEVEL, 0);
            if (legacyFlow) {
                ReservoirHeat.moveRepresentative(level, rule, pos);
            }
            if (!level.setBlock(pos, replacement, 3)) {
                return false;
            }
            if (!(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity created)) {
                level.setBlock(pos, targetBefore, 3);
                return false;
            }
            holder = created;
            if (legacyFlow) {
                ReservoirBody.invalidate(level, pos);
            }
        }
        holder.setCell(result);
        ContentLedger.addEnvironment(level, water, -added.totalMoles(), -added.volume());
        HeatLedger.addEnvironment(level, -HeatCapacity.of(table, added) * added.temperature());
        return true;
    }

    private static boolean pureSource(ContentCell cell, CompositionData water) {
        return !cell.empty() && cell.volume() >= LiquidVolume.FULL - 1.0e-9
                && cell.moles().size() == 1 && cell.moles().containsKey(water);
    }

    private static boolean pureFieldSource(ServerLevel level, BlockPos pos, ContentCell cell,
                                           CompositionData water) {
        BlockState state = level.getBlockState(pos);
        return (state.isAir() || state.hasProperty(BlockStateProperties.WATERLOGGED)
                || ContentField.get(level).nativeOwned(pos) && state.getBlock() instanceof LiquidBlock
                && !(state.getBlock() instanceof SubstanceLiquidBlock))
                && !cell.empty() && cell.volume() >= ContentCapacity.of(level, pos) - 1.0e-9
                && cell.moles().size() == 1 && cell.moles().containsKey(water);
    }

    private static boolean nativeSource(ServerLevel level, BlockPos pos, ReservoirRules.Entry rule,
                                        CompositionData water, Map<ReservoirHeat.State, Integer> counted) {
        ContentField content = ContentField.get(level);
        ContentCell field = content.cell(pos);
        if (content.nativeOwned(pos) || !field.empty()) {
            return field.volume() >= ContentCapacity.of(level, pos) - 1.0e-9
                    && field.moles().size() == 1 && field.moles().containsKey(water);
        }
        var ownership = ReservoirHeat.ownership(level, rule, pos);
        if (ownership == ReservoirHeat.Ownership.UNOWNED) {
            return true;
        }
        if (ownership == ReservoirHeat.Ownership.UNKNOWN) {
            return false;
        }
        ReservoirHeat.State state = ReservoirHeat.state(level, rule, pos);
        if (state == null || state.species().size() != 1 || !state.species().containsKey(water)) {
            return false;
        }
        int next = counted.getOrDefault(state, 0) + 1;
        if (state.volume() + 1.0e-9 < next * LiquidVolume.FULL) {
            return false;
        }
        counted.put(state, next);
        return true;
    }
}
