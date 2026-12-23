package com.agsl.elesora.materialize;

import com.agsl.elesora.materialize.gas.engine.GasSavedData;
import com.agsl.elesora.materialize.liquid.ContentLedger;
import com.agsl.elesora.materialize.liquid.HeatLedger;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Files;
import java.util.function.BooleanSupplier;

public final class FluidCheckpoint extends SavedData {
    private static final String NAME = "elesora_fluids";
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

    FluidCheckpoint(GasSavedData gas, HeatLedger heat, ContentLedger environment) {
        this.heat = heat;
        this.environment = environment;
        this.gas = gas;
        for (FluidPart part : new FluidPart[]{gas, heat, environment}) {
            part.attach(this);
        }
    }

    public static FluidCheckpoint get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new Factory<>(() -> migrate(level), FluidCheckpoint::load), NAME);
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
                legacy(level, "elesora_gas", new Factory<>(GasSavedData::new, GasSavedData::load)),
                legacyHeat(level), legacyEnvironment(level));
        result.setDirty();
        return result;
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
        int version = tag.getInt("version");
        if (version < 2 || version > 3 || !tag.contains("exchanges", Tag.TAG_COMPOUND)
                || !tag.getCompound("heat").contains("latent", Tag.TAG_DOUBLE)
                || !tag.getCompound("environment").contains("environment_moles", Tag.TAG_DOUBLE)
                || !compoundList(tag, "gas", "nodes")) {
            throw new IllegalStateException("Incomplete or unsupported fluid checkpoint");
        }
        var result = new FluidCheckpoint(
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

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        if (exchanging) {
            throw new IllegalStateException("Cannot snapshot a fluid transaction in progress");
        }
        tag.putInt("version", 3);
        tag.put("heat", heat.save(new CompoundTag(), registries));
        tag.put("environment", environment.save(new CompoundTag(), registries));
        tag.put("exchanges", exchanges.copy());
        tag.put("gas", gas.save(new CompoundTag(), registries));
        return tag;
    }
}
