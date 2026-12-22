package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.rules.RulesReloadListener;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;

public final class FluidWorldSavedData extends SavedData {
    public static final String NAME = "elesora_fluid_v1";

    private final LiquidWorld world;
    private final FluidWorldMetadata metadata;
    private LiquidJournal.Transaction pending;

    public FluidWorldSavedData(LiquidWorld world, FluidWorldMetadata metadata,
                               LiquidJournal.Transaction pending) {
        if (world == null || metadata == null) {
            throw new IllegalArgumentException("Fluid world data requires world and metadata");
        }
        this.world = world;
        this.metadata = metadata;
        this.pending = pending;
        recover();
    }

    public static FluidWorldSavedData get(ServerLevel level) {
        SavedData.Factory<FluidWorldSavedData> factory = new SavedData.Factory<>(() -> {
            Path root = level.getServer().getWorldPath(LevelResource.ROOT);
            LegacyFluidGuard.Inspection inspection = LegacyFluidGuard.inspect(root);
            if (inspection.requiresRejection()) {
                throw new IllegalStateException(inspection.warning());
            }
            return new FluidWorldSavedData(new LiquidWorld(),
                    FluidWorldMetadata.initial(RulesReloadListener.contentHash()), null);
        }, FluidWorldSavedData::load, DataFixTypes.LEVEL);
        FluidWorldSavedData data = level.getDataStorage().computeIfAbsent(factory, NAME);
        data.setDirty();
        return data;
    }

    public LiquidWorld world() {
        return world;
    }

    public FluidWorldMetadata metadata() {
        return metadata;
    }

    public LiquidJournal.Transaction pending() {
        return pending;
    }

    public void commit(Map<BlockPos, FluidContent> next) {
        world.commitChanges(next);
        setDirty();
    }

    public LiquidWorldTicker.Step tick(ElementTable table, LiquidFlowSystem.Geometry geometry) {
        LiquidWorldTicker.Step step = LiquidWorldTicker.step(table, world, geometry);
        if (step.changed()) {
            setDirty();
        }
        return step;
    }

    public void clear() {
        Map<BlockPos, FluidContent> emptied = new TreeMap<>();
        for (BlockPos pos : world.snapshot().keySet()) {
            emptied.put(pos, FluidContent.EMPTY);
        }
        if (!emptied.isEmpty()) {
            world.commitChanges(emptied);
            setDirty();
        }
    }

    public void setPending(LiquidJournal.Transaction transaction) {
        pending = transaction;
        setDirty();
    }

    public void recover() {
        if (pending == null) {
            return;
        }
        world.apply(pending);
        pending = null;
        setDirty();
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider provider) {
        tag.put("world", world.save());
        Tag metadataTag = FluidWorldMetadata.CODEC.encodeStart(NbtOps.INSTANCE, metadata)
                .getOrThrow(message -> new IllegalArgumentException("Cannot encode fluid metadata: " + message));
        tag.put("metadata", metadataTag);
        if (pending != null) {
            tag.put("pending", LiquidJournal.write(pending));
        }
        return tag;
    }

    public static FluidWorldSavedData load(CompoundTag tag, HolderLookup.Provider provider) {
        LiquidWorld world = LiquidWorld.load(tag.getCompound("world"));
        FluidWorldMetadata metadata = tag.contains("metadata", Tag.TAG_COMPOUND)
                ? FluidWorldMetadata.CODEC.parse(NbtOps.INSTANCE, tag.getCompound("metadata"))
                .getOrThrow(message -> new IllegalArgumentException("Cannot decode fluid metadata: " + message))
                : FluidWorldMetadata.initial(0L);
        LiquidJournal.Transaction pending = tag.contains("pending", Tag.TAG_COMPOUND)
                ? LiquidJournal.read(tag.getCompound("pending")) : null;
        return new FluidWorldSavedData(world, metadata, pending);
    }
}
