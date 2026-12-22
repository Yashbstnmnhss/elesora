package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.TreeMap;
import java.util.TreeSet;

final class LiquidGravity {
    private LiquidGravity() {}

    private record Endpoint(BlockState state, ContentCell cell, SubstanceLiquidBlockEntity holder,
                            boolean open, double capacity) {
        List<AABB> shape(ServerLevel level, BlockPos pos) {
            return open ? List.of() : state.getShape(level, pos).toAabbs();
        }
    }

    private static Endpoint endpoint(ServerLevel level, ContentField field, BlockPos pos) {
        var state = level.getBlockState(pos);
        var cell = field.cell(pos);
        if (state.getBlock() instanceof SubstanceLiquidBlock) {
            if (!cell.empty() || !(level.getBlockEntity(pos) instanceof SubstanceLiquidBlockEntity holder)
                    || holder.recovering()) {
                return null;
            }
            return new Endpoint(state, holder.cell(), holder, true, LiquidVolume.FULL);
        }
        boolean open = ContentCapacity.free(state);
        if (!open && !state.hasProperty(BlockStateProperties.WATERLOGGED)
                || cell.empty() && (LiquidFieldManager.waterlogged(state)
                || !state.isAir() && Reservoir.entryAt(level, pos) != null)) {
            return null;
        }
        return new Endpoint(state, cell, null, open, ContentCapacity.of(state, level, pos));
    }

    static boolean canDrop(ServerLevel level, BlockPos pos, SubstanceLiquidBlockEntity source) {
        BlockPos below = pos.below();
        var target = endpoint(level, ContentField.get(level), below);
        if (target == null || !target.open() && ElementTableHolder.get() == null) {
            return false;
        }
        var from = new Endpoint(level.getBlockState(pos), source.cell(), source, true, LiquidVolume.FULL);
        return outflow(level, pos, from, below, target, 0.0) > 1.0e-9;
    }

    static boolean queueSource(ServerLevel level, BlockPos pos, SubstanceLiquidBlockEntity source) {
        ContentField field = ContentField.get(level);
        if (field.gravityQueued(pos)) {
            return true;
        }
        BlockPos cursor = pos;
        var from = new Endpoint(level.getBlockState(pos), source.cell(), source, true, LiquidVolume.FULL);
        while (true) {
            BlockPos below = cursor.below();
            if (level.isOutsideBuildHeight(below)) {
                return false;
            }
            var target = endpoint(level, field, below);
            if (target == null) {
                return false;
            }
            if (field.gravityQueued(below) || outflow(level, cursor, from, below, target, 0.0) > 1.0e-9) {
                break;
            }
            if (target.cell().empty() || field.transported(level, below)
                    || (!from.open() || !target.open()) && !(outflow(level, cursor, from, below, target, target.cell().volume()) > 1.0e-9)
                    || target.holder() != null && target.holder().settled(level.getGameTime())) {
                return false;
            }
            from = target;
            cursor = below;
        }
        while (!cursor.equals(pos)) {
            if (level.getBlockState(cursor).getBlock() instanceof SubstanceLiquidBlock) {
                field.queueGravity(cursor);
            }
            cursor = cursor.above();
        }
        field.queueGravity(pos);
        return true;
    }

    private static double outflow(ServerLevel level, BlockPos pos, Endpoint from, BlockPos below,
                                  Endpoint target, double released) {
        double room = target.capacity() - target.cell().volume() + released;
        if (from.open() && target.open()) {
            return Math.min(from.cell().volume(), room);
        }
        if (!(room > 1.0e-9)) {
            return 0.0;
        }
        var layers = LiquidLayers.of(ElementTableHolder.get(), from.cell());
        if (layers.isEmpty()) {
            return 0.0;
        }
        double[] areas = new double[layers.size()];
        new WettedFaces(layers, from.shape(level, pos)).add(areas, Direction.DOWN, 1.0, target.shape(level, below));
        return Math.min(room, from.cell().volume() * areas[0]);
    }

    static void tick(ServerLevel level, ContentField field, Collection<BlockPos> changed) {
        settle(level, field, field.positions(), changed, field.takeGravitySources());
    }

    static void settle(ServerLevel level, ContentField field, List<BlockPos> positions,
                       Collection<BlockPos> changed) {
        settle(level, field, positions, changed, new TreeSet<>());
    }

    private static void settle(ServerLevel level, ContentField field, List<BlockPos> positions,
                               Collection<BlockPos> changed, TreeSet<BlockPos> sources) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || positions.isEmpty() && sources.isEmpty()) {
            return;
        }
        var initial = new TreeMap<BlockPos, ContentCell>();
        var holders = new TreeMap<BlockPos, SubstanceLiquidBlockEntity>();
        var released = new HashMap<BlockPos, Double>();
        var requests = new ArrayList<LiquidBatch.Request>();
        var states = new HashMap<BlockPos, BlockState>();
        var create = new TreeSet<BlockPos>();
        int index = 0;
        while (index < positions.size() || !sources.isEmpty()) {
            BlockPos pos;
            if (index < positions.size() && (sources.isEmpty() || positions.get(index).compareTo(sources.first()) <= 0)) {
                pos = positions.get(index++);
                sources.remove(pos);
            } else {
                pos = sources.pollFirst();
            }
            if (field.transported(level, pos) || !level.hasChunkAt(pos)) {
                continue;
            }
            BlockPos below = pos.below();
            if (level.isOutsideBuildHeight(below)) {
                continue;
            }
            var from = endpoint(level, field, pos);
            if (from == null || from.cell().empty()
                    || from.holder() != null && from.holder().settled(level.getGameTime())) {
                continue;
            }
            var target = endpoint(level, field, below);
            if (target == null) {
                continue;
            }
            double amount = outflow(level, pos, from, below, target, released.getOrDefault(below, 0.0));
            if (!(amount > 1.0e-9)) {
                continue;
            }
            initial.put(pos, from.cell());
            initial.put(below, target.cell());
            states.put(pos, from.state());
            states.put(below, target.state());
            requests.add(new LiquidBatch.Request(pos, below, amount, target.capacity()));
            if (from.holder() != null) {
                holders.put(pos, from.holder());
                if (target.state().isAir() && target.cell().empty() && !field.nativeOwned(below)) {
                    create.add(below);
                }
            }
            if (target.holder() != null) {
                holders.put(below, target.holder());
            }
            released.put(pos, amount);
            var above = pos.above();
            if (!level.isOutsideBuildHeight(above)
                    && level.getBlockState(above).getBlock() instanceof SubstanceLiquidBlock) {
                sources.add(above);
            }
        }
        if (requests.isEmpty()) {
            return;
        }
        var updates = LiquidBatch.spread(table, initial, requests);
        LiquidTransportCommit.apply(level, field, initial, states, holders, create, updates, changed, true);
        for (var request : requests) {
            var holder = holders.get(request.from());
            if (holder != null && !holder.settled(level.getGameTime()) && !holder.cell().empty()) {
                LiquidCellIndex.supportChanged(level, request.from());
            }
        }
    }

    static void wakeAbove(ServerLevel level, BlockPos pos) {
        BlockPos above = pos.above();
        if (!level.isOutsideBuildHeight(above)
                && level.getBlockState(above).getBlock() instanceof SubstanceLiquidBlock) {
            LiquidCellIndex.supportChanged(level, above);
        }
    }
}
