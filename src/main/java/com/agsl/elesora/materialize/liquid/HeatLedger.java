package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.materialize.form.FormBlockArchive;
import com.agsl.elesora.materialize.form.FormBlockEntity;
import com.agsl.elesora.materialize.form.FormBlockIndex;
import com.agsl.elesora.materialize.form.FormHeat;
import com.agsl.elesora.materialize.form.FormItemHeat;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.materialize.gas.engine.GasParcel;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.gas.engine.PlasmaEvolution;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.agsl.elesora.materialize.FluidCheckpoint;
import com.agsl.elesora.materialize.FluidPart;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.NotNull;

import java.util.Map;

public final class HeatLedger extends FluidPart {

    private static final String LATENT = "latent";
    private static final String ENVIRONMENT = "environment";

    public record Report(double cells, double gas, double reservoirs, double solids, double items,
                         double latent, double environment) {
        public double total() {
            return cells + gas + reservoirs + solids + items + latent + environment;
        }
    }

    private double latent;
    private double environment;

    public static HeatLedger get(ServerLevel level) {
        return FluidCheckpoint.get(level).heat();
    }

    public static Report report(ServerLevel level) {
        ElementTable table = ElementTableHolder.get();
        double cells = 0.0;
        if (table != null) {
            for (ContentCell cell : ContentField.get(level).snapshot().values()) {
                cells += HeatCapacity.of(table, cell) * cell.temperature();
            }
            for (var pending : ContentField.get(level).displacedSnapshot().values()) {
                for (ContentCell cell : pending) {
                    cells += HeatCapacity.of(table, cell) * cell.temperature();
                }
            }
            for (ContentCell cell : LiquidCellIndex.loadedCells(level)) {
                cells += HeatCapacity.of(table, cell) * cell.temperature();
            }
            cells += LiquidCellArchive.unloadedHeat(level);
            for (FluidContent content : FluidServerRuntime.snapshot(level).values()) {
                if (!content.empty()) {
                    cells += HeatCapacity.of(table, content) * content.temperature();
                }
            }
        }
        double gas = 0.0;
        double gasPhase = HeatRules.Holder.get().phaseSpecific().getOrDefault("gas", 1.0);
        for (GasGrid.Node node : FieldManager.state(level).gasGrid().inventory()) {
            double capacity = table == null ? 0.0 : PlasmaEvolution.capacity(node, table);
            for (Map.Entry<GasSubstance, GasParcel> part : node.parts().entrySet()) {
                GasSubstance substance = part.getKey();
                double moles = part.getValue().moles();
                gas += part.getValue().ionizationEnergy();
                if (table == null) {
                    capacity += moles * substance.density() * gasPhase;
                }
            }
            gas += capacity * node.temperature();
            if (node.parts().isEmpty()) {
                gas += node.amount() * node.density() * gasPhase * node.temperature();
            }
        }
        double reservoirs = 0.0;
        for (ReservoirHeat.State state : ReservoirHeat.snapshot(level).values()) {
            reservoirs += state.heat();
        }
        double solids = 0.0;
        if (table != null) {
            for (FormBlockEntity entity : FormBlockIndex.loaded(level)) {
                solids += FormHeat.capacity(table, entity) * entity.temperature();
            }
            solids += FormBlockArchive.unloadedHeat(level);
        }
        double items = FormItemHeat.heat(level, table);
        return new Report(cells, gas, reservoirs, solids, items, get(level).latent,
                get(level).environment);
    }

    public static void addEnvironment(ServerLevel level, double delta) {
        if (level == null || Math.abs(delta) <= 1.0e-9) {
            return;
        }
        HeatLedger data = get(level);
        data.environment += delta;
        data.setDirty();
    }

    public static void balanceSensible(ServerLevel level, Report before) {
        Report after = report(level);
        addLatent(level, -((after.cells() + after.gas() + after.solids())
                - (before.cells() + before.gas() + before.solids())));
    }

    public static void addLatent(ServerLevel level, double delta) {
        if (level == null || delta == 0.0 || !Double.isFinite(delta)) {
            return;
        }
        HeatLedger data = get(level);
        data.latent += delta;
        data.setDirty();
    }

    public static void clear(ServerLevel level) {
        HeatLedger data = get(level);
        data.latent = 0.0;
        data.environment = 0.0;
        data.setDirty();
    }

    public static HeatLedger load(CompoundTag tag, HolderLookup.Provider registries) {
        HeatLedger data = new HeatLedger();
        data.latent = tag.getDouble(LATENT);
        data.environment = tag.getDouble(ENVIRONMENT);
        return data;
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registries) {
        tag.putDouble(LATENT, latent);
        tag.putDouble(ENVIRONMENT, environment);
        return tag;
    }
}
