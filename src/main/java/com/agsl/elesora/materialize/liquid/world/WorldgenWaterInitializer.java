package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.LiquidVolume;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.WeakHashMap;

public final class WorldgenWaterInitializer {
    private static final Map<ServerLevel, Queue> QUEUES = new WeakHashMap<>();

    private WorldgenWaterInitializer() {
    }

    private static final class Cursor {
        private final int chunkX;
        private final int chunkZ;
        private int section;
        private int offset;
        private int unavailable;

        private Cursor(int chunkX, int chunkZ) {
            this.chunkX = chunkX;
            this.chunkZ = chunkZ;
        }
    }

    private static final class Queue {
        private final ArrayDeque<Cursor> pending = new ArrayDeque<>();
        private final Set<Long> queued = new HashSet<>();
    }

    public static void onChunkLoaded(ServerLevel level, ChunkPos pos) {
        if (level == null || pos == null || !FluidServerRuntime.deferOldChain(level)) {
            return;
        }
        enqueue(level, pos);
    }

    public static void enqueue(ServerLevel level, ChunkPos pos) {
        if (level == null || pos == null) {
            return;
        }
        Queue queue = QUEUES.computeIfAbsent(level, ignored -> new Queue());
        if (queue.queued.add(pos.toLong())) {
            queue.pending.addLast(new Cursor(pos.x, pos.z));
        }
    }

    public static void onChunkUnloaded(ServerLevel level, ChunkPos pos) {
        if (level == null || pos == null) {
            return;
        }
        Queue queue = QUEUES.get(level);
        if (queue != null) {
            queue.queued.remove(pos.toLong());
        }
    }

    public static void clear(ServerLevel level) {
        if (level != null) {
            QUEUES.remove(level);
        }
    }

    public static Map<BlockPos, FluidContent> nextBatch(ServerLevel level, ElementTable table,
                                                        CompositionData waterSpecies,
                                                        LiquidWorld world, int blockBudget) {
        if (level == null) {
            return Map.of();
        }
        return drain(level, table, waterSpecies, world, QUEUES.get(level), blockBudget);
    }

    private static Map<BlockPos, FluidContent> drain(ServerLevel level, ElementTable table,
                                                     CompositionData waterSpecies,
                                                     LiquidWorld world, Queue queue,
                                                     int blockBudget) {
        if (level == null || table == null || waterSpecies == null || waterSpecies.empty()
                || world == null || blockBudget <= 0 || queue == null || queue.pending.isEmpty()) {
            return Map.of();
        }
        Fluid main = mainFluid();
        if (main == Fluids.EMPTY) {
            return Map.of();
        }
        double temperature = FluidRules.get().anchor("neutral") == null
                ? 300.0 : FluidRules.get().anchor("neutral").temperature();
        TreeMap<BlockPos, FluidContent> cells = new TreeMap<>();
        int remaining = blockBudget;
        while (remaining > 0 && !queue.pending.isEmpty()) {
            Cursor cursor = queue.pending.removeFirst();
            LevelChunk chunk = level.getChunkSource().getChunkNow(cursor.chunkX, cursor.chunkZ);
            if (chunk == null) {
                if (++cursor.unavailable < 200) {
                    queue.pending.addLast(cursor);
                } else {
                    queue.queued.remove(ChunkPos.asLong(cursor.chunkX, cursor.chunkZ));
                }
                continue;
            }
            cursor.unavailable = 0;
            var sections = chunk.getSections();
            while (remaining > 0 && cursor.section < sections.length) {
                var section = sections[cursor.section];
                if (cursor.offset == 0 && !section.maybeHas(state -> waterState(state, main))) {
                    cursor.section++;
                    cursor.offset = 0;
                    remaining--;
                    continue;
                }
                int offset = cursor.offset++;
                int sectionIndex = cursor.section;
                int x = offset & 15;
                int z = (offset >> 4) & 15;
                int y = (offset >> 8) & 15;
                if (cursor.offset == 4096) {
                    cursor.section++;
                    cursor.offset = 0;
                }
                remaining--;
                BlockState state = section.getBlockState(x, y, z);
                if (!waterState(state, main)) {
                    continue;
                }
                BlockPos pos = new BlockPos((cursor.chunkX << 4) + x,
                        (chunk.getSectionYFromSectionIndex(sectionIndex) << 4) + y,
                        (cursor.chunkZ << 4) + z);
                if (!world.cell(pos).empty()) {
                    continue;
                }
                FluidContent content = convert(level, table, waterSpecies, pos, state, main, temperature);
                if (!content.empty()) {
                    cells.put(pos, content);
                }
            }
            if (cursor.section < sections.length) {
                queue.pending.addLast(cursor);
            } else {
                queue.queued.remove(ChunkPos.asLong(cursor.chunkX, cursor.chunkZ));
            }
        }
        return cells;
    }

    public static Map<BlockPos, FluidContent> scanChunk(ServerLevel level, ElementTable table,
                                                        CompositionData waterSpecies, ChunkPos pos) {
        if (level == null || pos == null) {
            return Map.of();
        }
        level.getChunk(pos.x, pos.z);
        Queue local = new Queue();
        local.queued.add(pos.toLong());
        local.pending.addLast(new Cursor(pos.x, pos.z));
        return drain(level, table, waterSpecies, new LiquidWorld(), local, 1_000_000);
    }

    public static FluidContent convert(ServerLevel level, ElementTable table,
                                       CompositionData waterSpecies, BlockPos pos,
                                       BlockState state, Fluid mainFluid, double temperature) {
        if (level == null || table == null || waterSpecies == null || waterSpecies.empty()
                || pos == null || state == null || mainFluid == null || mainFluid == Fluids.EMPTY) {
            return FluidContent.EMPTY;
        }
        FluidState fluidState = state.getFluidState();
        if (fluidState.isEmpty() || !matchesFluid(fluidState, mainFluid)) {
            return FluidContent.EMPTY;
        }
        boolean waterlogged = state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED)
                && state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED);
        if (fluidState.isSource() && !waterlogged) {
            return FluidContent.EMPTY;
        }
        double capacity = LiquidGeometry.capacity(state, level, pos);
        if (!(capacity > 0.0)) {
            return FluidContent.EMPTY;
        }
        int amount = Math.max(1, Math.min(LiquidVolume.LEVELS, fluidState.getAmount()));
        double fraction = fluidState.isSource() ? 1.0 : amount / (double) LiquidVolume.LEVELS;
        double volume = capacity * fraction;
        double molar = VolumeModel.molarVolume(table, waterSpecies);
        if (!(molar > 0.0) || !(volume > 0.0)) {
            return FluidContent.EMPTY;
        }
        return FluidContent.of(waterSpecies, volume / molar, temperature);
    }

    private static boolean waterState(BlockState state, Fluid main) {
        if (state == null) {
            return false;
        }
        FluidState fluidState = state.getFluidState();
        if (fluidState.isEmpty() || !matchesFluid(fluidState, main)) {
            return false;
        }
        return !fluidState.isSource() || state.hasProperty(
                net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED)
                && state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED);
    }

    public static boolean isMainFluid(FluidState fluidState) {
        if (fluidState == null || fluidState.isEmpty()) {
            return false;
        }
        Fluid main = mainFluid();
        return main != Fluids.EMPTY && matchesFluid(fluidState, main);
    }

    private static boolean matchesFluid(FluidState fluidState, Fluid main) {
        Fluid type = fluidState.getType();
        if (type == main) {
            return true;
        }
        if (main instanceof FlowingFluid flowing) {
            return type == flowing.getSource() || type == flowing.getFlowing();
        }
        return false;
    }

    public static Fluid mainFluid() {
        FluidRules.Anchor anchor = FluidRules.get().anchor("neutral");
        ResourceLocation id = anchor == null ? null : ResourceLocation.tryParse(anchor.fluid());
        if (id == null) {
            return Fluids.EMPTY;
        }
        return BuiltInRegistries.FLUID.getOptional(id).orElse(Fluids.EMPTY);
    }
}
