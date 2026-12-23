package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.materialize.LegacyLiquidStorage;
import com.agsl.elesora.materialize.FluidPart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.FarmlandWaterManager;
import net.neoforged.neoforge.common.ticket.AABBTicket;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.WeakHashMap;

public final class ContentField extends FluidPart {

    private static final String CELLS = "cells";
    private static final String DISPLACED = "displaced";
    private static final String NATIVE_OWNERS = "native_owners";
    private static final Map<ServerLevel, ContentField> ACTIVE = new WeakHashMap<>();

    private List<BlockPos> orderedPositions;
    private final TreeSet<BlockPos> gravitySources = new TreeSet<>();

    void queueGravity(BlockPos pos) {
        gravitySources.add(pos.immutable());
    }

    void cancelGravity(BlockPos pos) {
        gravitySources.remove(pos);
    }

    boolean gravityQueued(BlockPos pos) {
        return gravitySources.contains(pos);
    }

    TreeSet<BlockPos> takeGravitySources() {
        var sources = new TreeSet<>(gravitySources);
        gravitySources.clear();
        return sources;
    }

    private final Set<BlockPos> transported = new HashSet<>();
    private long transportTick = Long.MIN_VALUE;

    boolean transported(ServerLevel level, BlockPos pos) {
        return transportTick == level.getGameTime() && transported.contains(pos);
    }

    void markTransport(ServerLevel level, BlockPos pos) {
        if (transportTick != level.getGameTime()) {
            transported.clear();
            transportTick = level.getGameTime();
        }
        transported.add(pos.immutable());
    }

    private final TreeMap<BlockPos, ContentCell> cells = new TreeMap<>();
    private final TreeMap<BlockPos, ArrayDeque<ContentCell>> displaced = new TreeMap<>();
    private record NativeOwner(String fluid, String reservoir) {}

    private final Map<BlockPos, NativeOwner> nativeOwners = new TreeMap<>();

    private final Map<BlockPos, Irrigation> irrigation = new TreeMap<>();

    private record Irrigation(int radius, AABBTicket ticket) {
    }

    void refreshIrrigation(ServerLevel level) {
        Map<BlockPos, Integer> active = new TreeMap<>();
        for (ReservoirRules.Entry rule : ReservoirRules.Holder.get().reservoirs()) {
            if (rule.irrigationRadius() <= 0) {
                continue;
            }
            List<ElementCount> source = ReservoirHeat.compositionOf(rule).counts();
            if (source.isEmpty()) {
                continue;
            }
            for (var entry : cells.entrySet()) {
                if (level.hasChunkAt(entry.getKey()) && irrigates(entry.getValue(), source)) {
                    active.merge(entry.getKey(), rule.irrigationRadius(), Math::max);
                }
            }
            LiquidCellIndex.forEachLoaded(level, (pos, cell) -> {
                if (irrigates(cell, source)) {
                    active.merge(pos, rule.irrigationRadius(), Math::max);
                }
            });
        }
        irrigation.entrySet().removeIf(entry -> {
            Irrigation area = entry.getValue();
            if (area.ticket().isValid() && active.getOrDefault(entry.getKey(), 0) == area.radius()) {
                return false;
            }
            area.ticket().invalidate();
            return true;
        });
        active.forEach((pos, radius) -> irrigation.computeIfAbsent(pos, key -> {
            AABB bounds = new AABB(key).inflate(radius, 0, radius).expandTowards(0, -1, 0);
            return new Irrigation(radius, FarmlandWaterManager.addAABBTicket(level, bounds));
        }));
    }

    private static boolean irrigates(ContentCell cell, List<ElementCount> source) {
        if (cell.empty() || cell.temperature() >= FluidRules.get().phase().hotTemperature()) {
            return false;
        }
        double amount = 0.0;
        for (var entry : cell.moles().entrySet()) {
            if (source.equals(entry.getKey().counts())) {
                amount += entry.getValue();
            }
        }
        return amount >= cell.totalMoles() * ExtractionRules.Holder.get().mediumFraction();
    }

    public static ContentField get(ServerLevel level) {
        ContentField current = ACTIVE.get(level);
        if (current != null) {
            return current;
        }
        ContentField field = LegacyLiquidStorage.get(level).field();
        ACTIVE.put(level, field);
        return field;
    }

    public static ContentField active(ServerLevel level) {
        return ACTIVE.get(level);
    }

    public static CompoundTag writeCell(ContentCell cell) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("volume", cell.volume());
        tag.putDouble("temperature", cell.temperature());
        ListTag species = new ListTag();
        for (Map.Entry<CompositionData, Double> part : cell.moles().entrySet()) {
            CompoundTag element = LiquidSpeciesTag.write(part.getKey());
            element.putDouble("moles", part.getValue());
            species.add(element);
        }
        tag.put("species", species);
        return tag;
    }

    public static ContentCell readCell(CompoundTag tag) {
        Map<CompositionData, Double> moles = new LinkedHashMap<>();
        ListTag species = tag.getList("species", Tag.TAG_COMPOUND);
        for (int s = 0; s < species.size(); s++) {
            CompoundTag part = species.getCompound(s);
            moles.merge(LiquidSpeciesTag.read(part), part.getDouble("moles"), Double::sum);
        }
        double temperature = tag.contains("temperature")
                ? tag.getDouble("temperature") : HeatRules.Holder.get().standard();
        return new ContentCell(tag.getDouble("volume"), moles, temperature);
    }

    public static ContentField load(CompoundTag tag, HolderLookup.Provider registries) {
        ContentField field = new ContentField();
        ListTag list = tag.getList(CELLS, Tag.TAG_COMPOUND);
        for (int index = 0; index < list.size(); index++) {
            CompoundTag entry = list.getCompound(index);
            BlockPos pos = BlockPos.of(entry.getLong("pos"));
            field.cells.put(pos, readCell(entry));
        }
        ListTag pending = tag.getList(DISPLACED, Tag.TAG_COMPOUND);
        for (int index = 0; index < pending.size(); index++) {
            CompoundTag entry = pending.getCompound(index);
            ContentCell cell = readCell(entry);
            if (!cell.empty()) {
                field.displaced.computeIfAbsent(BlockPos.of(entry.getLong("pos")), ignored -> new ArrayDeque<>())
                        .add(cell);
            }
        }
        ListTag owners = tag.getList(NATIVE_OWNERS, Tag.TAG_COMPOUND);
        for (int index = 0; index < owners.size(); index++) {
            CompoundTag entry = owners.getCompound(index);
            String fluid = entry.getString("fluid");
            if (!fluid.isEmpty()) {
                field.nativeOwners.put(BlockPos.of(entry.getLong("pos")),
                        new NativeOwner(fluid, entry.getString("reservoir")));
            }
        }
        return field;
    }

    public ContentCell cell(BlockPos pos) {
        return cells.getOrDefault(pos, ContentCell.EMPTY);
    }

    public boolean nativeOwned(BlockPos pos) {
        return nativeOwners.containsKey(pos);
    }

    String nativeFluid(BlockPos pos) {
        NativeOwner owner = nativeOwners.get(pos);
        return owner == null ? null : owner.fluid();
    }

    String nativeReservoir(BlockPos pos) {
        NativeOwner owner = nativeOwners.get(pos);
        return owner == null ? "" : owner.reservoir();
    }

    void claimNative(BlockPos pos, String fluid, String reservoir) {
        nativeOwners.put(pos.immutable(), new NativeOwner(fluid, reservoir));
        setDirty();
    }

    public void put(BlockPos pos, ContentCell cell) {
        if (cell == null || cell.empty()) {
            if (cells.remove(pos) != null) {
                orderedPositions = null;
                setDirty();
            }
            return;
        }
        if (cells.put(pos.immutable(), cell) == null) {
            orderedPositions = null;
        }
        setDirty();
    }

    public void putAll(Map<BlockPos, ContentCell> values) {
        if (values == null || values.isEmpty()) {
            return;
        }
        for (Map.Entry<BlockPos, ContentCell> entry : values.entrySet()) {
            put(entry.getKey(), entry.getValue());
        }
    }

    List<BlockPos> after(BlockPos cursor, int budget) {
        int count = Math.min(cells.size(), budget);
        List<BlockPos> positions = new ArrayList<>(count);
        if (count == 0) {
            return positions;
        }
        BlockPos next = cursor == null ? cells.firstKey() : cells.higherKey(cursor);
        while (positions.size() < count) {
            if (next == null) {
                next = cells.firstKey();
            }
            positions.add(next);
            next = cells.higherKey(next);
        }
        return positions;
    }

    List<BlockPos> positions() {
        if (orderedPositions == null) {
            orderedPositions = List.copyOf(cells.keySet());
        }
        return orderedPositions;
    }

    public Map<BlockPos, ContentCell> snapshot() {
        return Collections.unmodifiableMap(new TreeMap<>(cells));
    }

    void holdDisplaced(BlockPos pos, ContentCell cell) {
        if (!cell.empty()) {
            displaced.computeIfAbsent(pos.immutable(), ignored -> new ArrayDeque<>()).add(cell);
            setDirty();
        }
    }

    Map<BlockPos, List<ContentCell>> displacedSnapshot() {
        Map<BlockPos, List<ContentCell>> result = new TreeMap<>();
        displaced.forEach((pos, cells) -> result.put(pos, List.copyOf(cells)));
        return Collections.unmodifiableMap(result);
    }

    BlockPos nextDisplaced(BlockPos cursor) {
        if (displaced.isEmpty()) {
            return null;
        }
        BlockPos next = cursor == null ? null : displaced.higherKey(cursor);
        return next == null ? displaced.firstKey() : next;
    }

    ContentCell displacedHead(BlockPos pos) {
        return displaced.get(pos).getFirst();
    }

    void settleDisplaced(BlockPos pos, ContentCell rest) {
        var queue = displaced.get(pos);
        ContentCell original = queue.removeFirst();
        if (!rest.empty()) {
            queue.addLast(rest);
        }
        if (queue.isEmpty()) {
            displaced.remove(pos);
        }
        if (rest != original) {
            setDirty();
        }
    }

    public int size() {
        return cells.size();
    }

    public void clear() {
        irrigation.values().forEach(area -> area.ticket().invalidate());
        irrigation.clear();
        orderedPositions = null;
        gravitySources.clear();
        transported.clear();
        cells.clear();
        displaced.clear();
        nativeOwners.clear();
        setDirty();
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        ListTag list = new ListTag();
        for (Map.Entry<BlockPos, ContentCell> entry : cells.entrySet()) {
            CompoundTag cell = writeCell(entry.getValue());
            cell.putLong("pos", entry.getKey().asLong());
            list.add(cell);
        }
        tag.put(CELLS, list);
        ListTag pending = new ListTag();
        displaced.forEach((pos, cells) -> {
            for (ContentCell cell : cells) {
                CompoundTag entry = writeCell(cell);
                entry.putLong("pos", pos.asLong());
                pending.add(entry);
            }
        });
        tag.put(DISPLACED, pending);
        ListTag owners = new ListTag();
        nativeOwners.forEach((pos, owner) -> {
            CompoundTag entry = new CompoundTag();
            entry.putLong("pos", pos.asLong());
            entry.putString("fluid", owner.fluid());
            entry.putString("reservoir", owner.reservoir());
            owners.add(entry);
        });
        tag.put(NATIVE_OWNERS, owners);
        return tag;
    }
}
