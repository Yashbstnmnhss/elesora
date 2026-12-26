package com.agsl.elesora.binding.compile;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.query.WorldMassBasisSavedData;
import com.agsl.elesora.binding.view.ContainerContentSpec;
import com.agsl.elesora.binding.compile.IngredientAllocation.Amount;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public final class MassReferenceAudit {
    private MassReferenceAudit() {}

    public enum Status { UNVERIFIED_STATIC_ESTIMATE, DECLARED_MODEL_QUANTITY, MODEL_DEFICIT, MODEL_UNREPRESENTED }

    public record Reference(Status status, double unitMass, Optional<Amount> modelMoles,
                            Optional<Amount> pureModelMass, Optional<Double> unallocatedModelInput,
                            String basis) {}

    public static Map<ResourceLocation, Reference> analyze(UnitCalibration.MassBasis basis) {
        var references = new TreeMap<ResourceLocation, Reference>();
        for (var entry : CompositionStore.allIdentities().entrySet()) {
            var id = entry.getKey();
            var binding = BindingSolver.resolve(id);
            if (binding.opaque() || !Double.isFinite(binding.mass()) || binding.mass() <= 0.0) {
                continue;
            }
            var unallocated = MassAudit.unallocated(id, binding).map(MassAudit.Unallocated::extraMass);
            var packing = ContainerContentSpec.packingOf(id);
            var quantity = packing != null && id.equals(packing.packed()) && basis != null
                    && SolubleExtraction.packedSolution(id) == null
                    ? UnitCalibration.fromMoles(entry.getValue().species(), Amount.of(packing.units(), 1), basis)
                    : Optional.<UnitCalibration.Quantity>empty();
            var status = quantity.map(value -> classify(binding.mass(), value, basis)).orElse(Status.UNVERIFIED_STATIC_ESTIMATE);
            references.put(id, new Reference(status, binding.mass(), quantity.map(UnitCalibration.Quantity::unitMoles),
                    quantity.map(UnitCalibration.Quantity::unitMass), unallocated, basis == null ? "" : basis.fingerprint()));
        }
        return Collections.unmodifiableMap(references);
    }

    private static Status classify(double displayed, UnitCalibration.Quantity quantity, UnitCalibration.MassBasis basis) {
        var exact = quantity.unitMass();
        var mass = new BigDecimal(exact.numerator()).divide(new BigDecimal(exact.denominator()), MathContext.DECIMAL128);
        var diff = BigDecimal.valueOf(displayed).subtract(mass);
        if (diff.abs().compareTo(new BigDecimal("0.005")) <= 0) {
            return Status.DECLARED_MODEL_QUANTITY;
        }
        var rounded = BigDecimal.valueOf(displayed).setScale(2, java.math.RoundingMode.HALF_UP);
        var modeled = new Amount(rounded.unscaledValue(), java.math.BigInteger.valueOf(100));
        var account = MassPool.fromMoles(quantity.identity(), quantity.unitMoles(), modeled, basis, Optional.empty());
        return account.status() == MassPool.Status.DEFICIT ? Status.MODEL_DEFICIT : Status.MODEL_UNREPRESENTED;
    }

    public static Path write(MinecraftServer server, Path root) {
        var table = ElementTableHolder.get();
        var basis = server == null || table == null ? null : WorldMassBasisSavedData.get(server.overworld())
                .compatible(table).map(value -> value.basis()).orElse(null);
        var references = analyze(basis);
        MassLedger.setReferences(references);
        if (root == null) {
            return null;
        }
        Path path = root.resolve("elesora/bind_mass_reference.tsv");
        var lines = new ArrayList<String>();
        lines.add("id\tstatus\tmodel_unit_mass\tmodel_moles\tmodel_pure_mass\tunallocated_model_input\tbasis");
        var tally = new EnumMap<Status, Integer>(Status.class);
        references.forEach((id, value) -> {
            tally.merge(value.status(), 1, Integer::sum);
            lines.add(String.join("\t", id.toString(), value.status().name(), Double.toString(value.unitMass()),
                    value.modelMoles().map(MassReferenceAudit::format).orElse(""),
                    value.pureModelMass().map(MassReferenceAudit::format).orElse(""),
                    value.unallocatedModelInput().map(number -> Double.toString(number)).orElse(""), value.basis()));
        });
        try {
            Files.createDirectories(path.getParent());
            Files.write(path, lines);
            Elesora.LOGGER.info("binding reference mass evidence: {} file={}", tally, path);
            return path;
        } catch (IOException error) {
            Elesora.LOGGER.warn("Could not write reference mass audit {}", path, error);
            return null;
        }
    }

    private static String format(Amount value) {
        return value.numerator() + "/" + value.denominator();
    }
}
