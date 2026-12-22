package com.agsl.elesora.materialize;

import com.agsl.elesora.materialize.gas.engine.GasSavedData;
import com.agsl.elesora.materialize.liquid.ContentField;
import com.agsl.elesora.materialize.liquid.ContentLedger;
import com.agsl.elesora.materialize.liquid.HeatLedger;
import com.agsl.elesora.materialize.liquid.ReservoirHeat;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Files;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;

public final class FluidCheckpoint extends SavedData {
    private static final String NAME = "elesora_fluids";
    private static final Map<ServerLevel, FluidCheckpoint> DETACHED = new WeakHashMap<>();
    private final ContentField field;
    private final ReservoirHeat reservoirs;
    private final GasSavedData gas;
    private final HeatLedger heat;
    private final ContentLedger environment;
    private CompoundTag exchanges = new CompoundTag();
    private boolean exchanging;

    CompoundTag history(String player) {
        return exchanges.getCompound(player);
    }

    boolean historyValid(String player) {
        return PlayerFluidExchange.historySlotValid(exchanges, player);
    }

    boolean begin() {
        if (exchanging) {
            return false;
        }
        exchanging = true;
        return true;
    }

    void finish() {
        exchanging = false;
    }

    public boolean transact(BooleanSupplier action) {
        if (!begin()) {
            return false;
        }
        try {
            return action.getAsBoolean();
        } finally {
            finish();
        }
    }

    void record(String player, CompoundTag history) {
        exchanges.put(player, history);
        setDirty();
    }

    FluidCheckpoint(ContentField field, ReservoirHeat reservoirs, GasSavedData gas,
                    HeatLedger heat, ContentLedger environment) {
        this.heat = heat;
        this.environment = environment;
        this.field = field;
        this.reservoirs = reservoirs;
        this.gas = gas;
        for (FluidPart part : new FluidPart[]{field, reservoirs, gas, heat, environment}) {
            part.attach(this);
        }
    }

    public static FluidCheckpoint get(ServerLevel level) {
        if (FluidServerRuntime.deferOldChain(level)) {
            return DETACHED.computeIfAbsent(level, ignored -> new FluidCheckpoint(
                    new ContentField(), new ReservoirHeat(), new GasSavedData(),
                    new HeatLedger(), new ContentLedger()));
        }
        return level.getDataStorage().computeIfAbsent(
                new Factory<>(() -> migrate(level), (tag, registries) -> {
                    if (tag.getInt("version") == 1) {
                        return migrateVersionOne(tag, registries, legacyHeat(level), legacyEnvironment(level));
                    }
                    return load(tag, registries);
                }), NAME);
    }

    private static void requireAbsent(ServerLevel level, String name) {
        var path = DimensionType.getStorageFolder(level.dimension(), level.getServer().getWorldPath(LevelResource.ROOT))
                .resolve("data").resolve(name + ".dat");
        if (!Files.notExists(path)) {
            throw new IllegalStateException("Refusing to replace unreadable fluid inventory " + path);
        }
    }

    private static <T extends FluidPart> T legacy(ServerLevel level, String name, Factory<T> factory) {
        T value = level.getDataStorage().get(factory, name);
        if (value != null) {
            return value;
        }
        requireAbsent(level, name);
        return factory.constructor().get();
    }

    private static HeatLedger legacyHeat(ServerLevel level) {
        return legacy(level, "elesora_heat_ledger", new Factory<>(HeatLedger::new, HeatLedger::load));
    }

    private static ContentLedger legacyEnvironment(ServerLevel level) {
        return legacy(level, "elesora_content_ledger", new Factory<>(ContentLedger::new, ContentLedger::load));
    }

    private static FluidCheckpoint migrate(ServerLevel level) {
        requireAbsent(level, NAME);
        var result = new FluidCheckpoint(
                legacy(level, "elesora_liquid", new Factory<>(ContentField::new, ContentField::load)),
                legacy(level, "elesora_reservoir_heat", new Factory<>(ReservoirHeat::new, ReservoirHeat::load)),
                legacy(level, "elesora_gas", new Factory<>(GasSavedData::new, GasSavedData::load)),
                legacyHeat(level), legacyEnvironment(level));
        result.setDirty();
        return result;
    }

    public ContentField field() {
        return field;
    }

    public ReservoirHeat reservoirs() {
        return reservoirs;
    }

    public HeatLedger heat() {
        return heat;
    }

    public ContentLedger environment() {
        return environment;
    }

    public GasSavedData gas() {
        return gas;
    }

    @Override
    public boolean isDirty() {
        return !exchanging && (super.isDirty() || gas.needsSnapshot());
    }

    static FluidCheckpoint load(CompoundTag tag, HolderLookup.Provider registries) {
        if (tag.getInt("version") != 2 || !tag.contains("exchanges", Tag.TAG_COMPOUND)
                || !tag.getCompound("heat").contains("latent", Tag.TAG_DOUBLE)
                || !tag.getCompound("environment").contains("environment_moles", Tag.TAG_DOUBLE)
                || !validInventoryLists(tag)) {
            throw new IllegalStateException("Incomplete or unsupported fluid checkpoint");
        }
        var result = new FluidCheckpoint(ContentField.load(tag.getCompound("field"), registries),
                ReservoirHeat.load(tag.getCompound("reservoirs"), registries),
                GasSavedData.load(tag.getCompound("gas"), registries),
                HeatLedger.load(tag.getCompound("heat"), registries),
                ContentLedger.load(tag.getCompound("environment"), registries));
        result.exchanges = tag.getCompound("exchanges").copy();
        return result;
    }

    private static boolean compoundList(CompoundTag parent, String name, String list) {
        if (!parent.contains(name, Tag.TAG_COMPOUND)
                || !(parent.getCompound(name).get(list) instanceof ListTag entries)) {
            return false;
        }
        return entries.isEmpty() || entries.getElementType() == Tag.TAG_COMPOUND;
    }

    private static boolean validInventoryLists(CompoundTag tag) {
        return compoundList(tag, "field", "cells")
                && (!tag.getCompound("field").contains("displaced")
                || compoundList(tag, "field", "displaced"))
                && (!tag.getCompound("field").contains("native_owners")
                || compoundList(tag, "field", "native_owners"))
                && compoundList(tag, "reservoirs", "states")
                && compoundList(tag, "gas", "nodes");
    }

    static FluidCheckpoint migrateVersionOne(CompoundTag tag, HolderLookup.Provider registries,
                                              HeatLedger heat, ContentLedger environment) {
        if (tag.getInt("version") != 1 || !validInventoryLists(tag)
                || tag.contains("exchanges") && !tag.contains("exchanges", Tag.TAG_COMPOUND)) {
            throw new IllegalStateException("Incomplete or unsupported legacy fluid checkpoint");
        }
        var result = new FluidCheckpoint(ContentField.load(tag.getCompound("field"), registries),
                ReservoirHeat.load(tag.getCompound("reservoirs"), registries),
                GasSavedData.load(tag.getCompound("gas"), registries), heat, environment);
        result.exchanges = tag.getCompound("exchanges").copy();
        result.setDirty();
        return result;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        if (exchanging) {
            throw new IllegalStateException("Cannot snapshot a fluid transaction in progress");
        }
        tag.putInt("version", 2);
        tag.put("heat", heat.save(new CompoundTag(), registries));
        tag.put("environment", environment.save(new CompoundTag(), registries));
        tag.put("exchanges", exchanges.copy());
        tag.put("field", field.save(new CompoundTag(), registries));
        tag.put("reservoirs", reservoirs.save(new CompoundTag(), registries));
        tag.put("gas", gas.save(new CompoundTag(), registries));
        return tag;
    }
}
