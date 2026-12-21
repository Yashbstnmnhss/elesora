package com.agsl.elesora.materialize.form;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.PorosityRules;
import com.agsl.elesora.binding.StructureKind;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.container.ReactionEnvironment;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.content.ModBlocks;
import com.agsl.elesora.materialize.gas.engine.GasGrid;
import com.agsl.elesora.materialize.gas.engine.GasParcel;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.gas.engine.PlasmaEvolution;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.ContentField;
import com.agsl.elesora.materialize.liquid.HeatLedger;
import com.agsl.elesora.materialize.liquid.HeatRules;
import com.agsl.elesora.reaction.ReactionChannel;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.GraphDescriptors;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.agsl.elesora.thermo.Phase;
import com.agsl.elesora.thermo.ThermoHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class H1DropGasRejectGameTests {
    private static final String BATCH = "serial_h1_drop_gas_reject";
    private static final double EPS = 1.0e-9;
    private static final List<String> LINES = new ArrayList<>();

    private H1DropGasRejectGameTests() {
    }

    private record MaterialCase(CompositionData material, double temperature, double meltingPoint,
                                double boilingPoint) {
    }

    private record CatalystCase(CompositionData material, StructureKind structure, double porosity) {
    }

    private record ReverseFixture(CompositionData material, CompositionData reverseMaterial,
                                  CompositionData partner, CompositionData catalyst,
                                  double temperature, double pressure, double required,
                                  GasSubstance partnerGas, ReactionChannel channel) {
    }

    private static ResourceLocation form(String path) {
        return ResourceLocation.fromNamespaceAndPath(Elesora.MODID, path);
    }

    private static synchronized void record(String fixture, String line) {
        String text = fixture + " | " + line;
        LINES.add(text);
        Elesora.LOGGER.info("H1DROP_GAS_REJECT {}", text);
        try {
            Path root = Path.of(System.getProperty("user.dir", "."));
            Path file = root.resolve("build").resolve("h1-drop-gas-reject-gametest.txt");
            Files.createDirectories(file.getParent());
            Files.writeString(file, String.join("\n", LINES) + "\n", StandardCharsets.UTF_8);
        } catch (IOException error) {
            Elesora.LOGGER.error("H1DROP_GAS_REJECT save failed {}", error.toString());
        }
    }

    private static double blendTemperature(double firstTemperature, Map<GasSubstance, GasParcel> firstParts,
                                           double secondTemperature, Map<GasSubstance, GasParcel> secondParts,
                                           ElementTable table) {
        double firstCapacity = PlasmaEvolution.capacity(firstParts, table);
        double secondCapacity = PlasmaEvolution.capacity(secondParts, table);
        double capacity = firstCapacity + secondCapacity;
        if (!(capacity > 0.0) || !Double.isFinite(capacity)) {
            return (firstTemperature + secondTemperature) * 0.5;
        }
        return (firstTemperature * firstCapacity + secondTemperature * secondCapacity) / capacity;
    }

    private static String compositionText(CompositionData value) {
        if (value == null) {
            return "null";
        }
        return value.formula() + "[counts=" + value.counts()
                + ",hash=" + value.identity().structureHash()
                + ",key=" + value.canonicalKey() + "]";
    }

    private static String cellText(ContentCell cell) {
        if (cell == null) {
            return "null";
        }
        if (cell.empty()) {
            return "EMPTY[volume=" + cell.volume() + ",temp=" + cell.temperature() + "]";
        }
        StringBuilder moles = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            if (!first) {
                moles.append(",");
            }
            first = false;
            moles.append(compositionText(entry.getKey())).append("=").append(entry.getValue());
        }
        moles.append("}");
        return "cell[volume=" + cell.volume() + ",totalMoles=" + cell.totalMoles()
                + ",temp=" + cell.temperature() + ",moles=" + moles + "]";
    }

    private static String stackText(ItemStack stack) {
        if (stack == null) {
            return "null";
        }
        Double heat = FormHeat.temperatureOf(stack);
        return "stack[item=" + BuiltInRegistriesItem.itemId(stack)
                + ",count=" + stack.getCount()
                + ",composition=" + compositionText(stack.get(ElesoraComponents.COMPOSITION.get()))
                + ",heat=" + (heat == null ? "null" : heat)
                + ",structure=" + stack.get(ElesoraComponents.STRUCTURE.get()) + "]";
    }

    private static String formStateText(FormBlockEntity entity) {
        if (entity == null) {
            return "null";
        }
        return "form[composition=" + compositionText(entity.composition())
                + ",reverse=" + compositionText(entity.reverseComposition())
                + ",direction=" + entity.reactionDirection()
                + ",temp=" + entity.temperature()
                + ",reactionProgress=" + entity.reactionProgress()
                + ",diffusionGradientUsed=" + entity.diffusionGradientUsed()
                + ",phaseChangeProgress=" + entity.phaseChangeProgress()
                + ",phaseChangeTarget=" + entity.phaseChangeTarget()
                + ",catalystOccupancy=" + entity.catalystOccupancy()
                + ",catalystIntegrity=" + entity.catalystIntegrity()
                + ",structure=" + entity.structure() + "]";
    }

    private static String ledgerText(HeatLedger.Report report) {
        return "ledger[total=" + report.total() + ",cells=" + report.cells()
                + ",gas=" + report.gas() + ",reservoirs=" + report.reservoirs()
                + ",solids=" + report.solids() + ",items=" + report.items()
                + ",latent=" + report.latent() + ",environment=" + report.environment() + "]";
    }

    private static String gasNodeText(GasGrid.Node node) {
        if (node == null) {
            return "null";
        }
        List<String> parts = new ArrayList<>();
        for (Map.Entry<GasSubstance, GasParcel> entry : node.parts().entrySet()) {
            parts.add(entry.getKey().formula() + "|" + entry.getKey().identity().key()
                    + "=" + entry.getValue().moles());
        }
        parts.sort(String::compareTo);
        return "node[x=" + node.x() + ",y=" + node.y() + ",z=" + node.z()
                + ",amount=" + node.amount() + ",temp=" + node.temperature()
                + ",parts=" + parts + "]";
    }

    private static boolean sameStack(ItemStack expected, ItemStack actual) {
        return expected.getCount() == actual.getCount() && ItemStack.matches(expected, actual);
    }

    private static boolean heatConserved(HeatLedger.Report before, HeatLedger.Report after) {
        double tolerance = Math.max(1.0e-4, Math.abs(before.total()) * 1.0e-9);
        return Math.abs(after.total() - before.total()) <= tolerance;
    }

    private static double applyHeat(ItemStack stack, double temperature, double ambient) {
        FormHeat.apply(stack, temperature, ambient);
        Double stored = FormHeat.temperatureOf(stack);
        return stored == null ? Double.NaN : stored;
    }

    private static boolean survivesRelax(Compound compound, Phase target, double temperature,
                                         double ambient, int steps) {
        var thermo = ThermoHolder.get();
        double pressure = thermo.standardPressure();
        double relax = HeatRules.Holder.get().ambientRelax();
        double current = Math.round(HeatRules.Holder.get().clamp(temperature) * 10.0) / 10.0;
        for (int step = 0; step <= steps; step++) {
            if (compound.phase(current, pressure, thermo) != target) {
                return false;
            }
            if (step == steps) {
                break;
            }
            double relaxed = current + (ambient - current) * Math.max(0.0, Math.min(1.0, relax));
            current = Math.round(HeatRules.Holder.get().clamp(relaxed) * 10.0) / 10.0;
        }
        return true;
    }

    private static MaterialCase findPhaseMaterial(ElementTable table, double ambient, int steps,
                                                  Phase target) {
        if (table == null || table.elements().isEmpty()) {
            return null;
        }
        var thermo = ThermoHolder.get();
        if (thermo == null) {
            return null;
        }
        double pressure = thermo.standardPressure();
        for (Element element : table.elements()) {
            for (int count = 1; count <= 4; count++) {
                for (boolean hashed : new boolean[]{true, false}) {
                    CompositionData candidate = hashed
                            ? new CompositionData("M" + count,
                            new SpeciesIdentity(List.of(new ElementCount(element.index(), 0, count)),
                                    Optional.of(4021L)))
                            : new CompositionData("M" + count,
                            List.of(new ElementCount(element.index(), 0, count)));
                    if (!FormProperties.of(form("ingot"), candidate).formValid()) {
                        continue;
                    }
                    Compound compound = CompoundGenerator.create(table, candidate.counts());
                    if (compound == null) {
                        continue;
                    }
                    double melting = compound.meltingPoint(thermo);
                    double boiling = compound.boilingPoint(thermo);
                    double low = target == Phase.LIQUID
                            ? Math.max(melting + 0.1, ambient + 0.5)
                            : Math.max(boiling + 0.1, ambient + 0.5);
                    double high = 4990.0;
                    if (target == Phase.LIQUID) {
                        high = Math.min(high, boiling - 0.1);
                    }
                    if (!(high > low + 0.2) || compound.phase(low, pressure, thermo) != target) {
                        continue;
                    }
                    double upper;
                    if (compound.phase(high, pressure, thermo) == target) {
                        upper = high;
                    } else {
                        double lo = low;
                        double hi = high;
                        for (int iteration = 0; iteration < 60; iteration++) {
                            double mid = (lo + hi) * 0.5;
                            if (compound.phase(mid, pressure, thermo) == target) {
                                lo = mid;
                            } else {
                                hi = mid;
                            }
                        }
                        upper = lo;
                    }
                    double temperature = Math.floor(upper * 10.0) / 10.0;
                    if (!(temperature > ambient + 0.1) || temperature > 5000.0
                            || compound.phase(temperature, pressure, thermo) != target
                            || !survivesRelax(compound, target, temperature, ambient, steps)) {
                        continue;
                    }
                    return new MaterialCase(candidate, temperature, melting, boiling);
                }
            }
        }
        return null;
    }

    private static CatalystCase findPorousCatalyst(ElementTable table) {
        double minimum = FormKineticsRules.Holder.get().catalystMinPorosity();
        List<Element> elements = table.elements();
        for (Element element : elements) {
            for (int count = 1; count <= 12; count++) {
                List<ElementCount> counts = List.of(new ElementCount(element.index(), count));
                CatalystCase candidate = catalystCandidate(table, counts, minimum);
                if (candidate != null) {
                    return candidate;
                }
            }
        }
        for (int first = 0; first < elements.size(); first++) {
            for (int second = first + 1; second < elements.size(); second++) {
                for (int left = 1; left <= 4; left++) {
                    for (int right = 1; right <= 4; right++) {
                        List<ElementCount> counts = List.of(
                                new ElementCount(elements.get(first).index(), left),
                                new ElementCount(elements.get(second).index(), right));
                        CatalystCase candidate = catalystCandidate(table, counts, minimum);
                        if (candidate != null) {
                            return candidate;
                        }
                    }
                }
            }
        }
        return null;
    }

    private static CatalystCase catalystCandidate(ElementTable table, List<ElementCount> counts,
                                                  double minimum) {
        Compound compound = CompoundGenerator.create(table, counts);
        if (compound == null) {
            return null;
        }
        CompositionData material = new CompositionData(GasSubstance.of(table, counts).formula(), counts);
        for (StructureKind kind : new StructureKind[]{StructureKind.FIBROUS, StructureKind.GRANULAR}) {
            double porosity = cheapPorosity(compound, kind);
            if (porosity + 1.0e-9 >= minimum) {
                FormProperties properties = FormProperties.of(form("block"), material, table,
                        FormPropertiesRules.Holder.get(), kind);
                if (properties.porosity() + 1.0e-9 >= minimum) {
                    return new CatalystCase(material, kind, properties.porosity());
                }
            }
        }
        return null;
    }

    private static double cheapPorosity(Compound compound, StructureKind structure) {
        var graph = compound.graph();
        int atoms = Math.max(1, graph.size());
        GraphDescriptors descriptors = GraphDescriptors.of(graph,
                Collections.nCopies(atoms, 1.0));
        PorosityRules rules = PorosityRules.Holder.get();
        double ring = descriptors.ringCount() / (double) atoms;
        double branch = descriptors.branchAtoms() / (double) atoms;
        double packing = Math.max(0.0, Math.min(1.0, descriptors.crowding()));
        double base = rules.base().getOrDefault(structure.name(),
                rules.base().getOrDefault(StructureKind.AMORPHOUS.name(), 0.0));
        double phi = base + rules.ring() * ring - rules.branch() * branch - rules.packing() * packing;
        return Math.max(rules.min(), Math.min(rules.max(), phi));
    }

    private static List<CompositionData> singleCandidates(ElementTable table) {
        List<CompositionData> result = new ArrayList<>();
        for (Element element : table.elements()) {
            List<ElementCount> counts = List.of(new ElementCount(element.index(), 1));
            if (CompoundGenerator.create(table, counts) == null) {
                continue;
            }
            result.add(new CompositionData(GasSubstance.of(table, counts).formula(), counts));
        }
        return result;
    }

    private static ReverseFixture searchReverse(ElementTable table, CatalystCase catalystCase,
                                                List<Element> materials, List<CompositionData> partners,
                                                double temperature, double pressure) {
        List<CompositionData> materialData = new ArrayList<>();
        for (Element element : materials) {
            List<ElementCount> counts = List.of(new ElementCount(element.index(), 1));
            if (CompoundGenerator.create(table, counts) == null) {
                continue;
            }
            materialData.add(new CompositionData(GasSubstance.of(table, counts).formula(), counts));
        }
        ReactionEnvironment environment = ReactionEnvironment.fixed(temperature, pressure);
        for (CompositionData material : materialData) {
            for (CompositionData partner : partners) {
                if (partner.empty() || partner.equals(material)) {
                    continue;
                }
                FormReaction.Candidate found = FormReaction.find(table, material, partner,
                        environment, catalystCase.material()).orElse(null);
                if (found == null || found.channel().spontaneous()
                        || found.channel().rate() <= 0.0
                        || FormReaction.equilibriumFactor(found.channel()) <= 0.0
                        || FormReaction.progressStep(found.channel(), 0.0) <= 0.0
                        || FormReaction.productComposition(table, found.channel()).isEmpty()) {
                    continue;
                }
                double required = FormReaction.partnerMoles(found.channel(), partner);
                if (!Double.isFinite(required) || required <= 1.0e-9) {
                    continue;
                }
                int elementIndex = table.elements().getFirst().index();
                List<ElementCount> reverseCounts = List.of(new ElementCount(elementIndex, 1));
                CompositionData reverseMaterial = new CompositionData(
                        GasSubstance.of(table, reverseCounts).formula(), reverseCounts);
                if (reverseMaterial.equals(material)) {
                    reverseCounts = List.of(new ElementCount(elementIndex, 2));
                    reverseMaterial = new CompositionData(
                            GasSubstance.of(table, reverseCounts).formula(), reverseCounts);
                }
                if (reverseMaterial.equals(material)) {
                    continue;
                }
                GasSubstance partnerGas = GasSubstance.of(table, partner.identity());
                return new ReverseFixture(material, reverseMaterial, partner,
                        catalystCase.material(), temperature, pressure, required, partnerGas,
                        found.channel());
            }
        }
        return null;
    }

    private static ReverseFixture findReverseFixture(ElementTable table, CatalystCase catalystCase,
                                                     double ambient) {
        List<Element> byEnergy = new ArrayList<>(table.elements());
        byEnergy.sort(Comparator.comparingDouble(Element::energy)
                .thenComparingInt(Element::index));
        List<Element> materials = byEnergy.subList(0, Math.min(8, byEnergy.size()));
        List<CompositionData> partners = singleCandidates(table);
        double pressure = 2.0 * 300.0 * ThermoHolder.get().gasConstant();
        for (double temperature : new double[]{Math.max(450.0, ambient + 100.0), 650.0, 900.0}) {
            ReverseFixture found = searchReverse(table, catalystCase, materials, partners,
                    temperature, pressure);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static void reset(ServerLevel level) {
        FieldManager.clearGas(level);
        ContentField.get(level).clear();
        HeatLedger.clear(level);
    }

    private static boolean sameNode(GasGrid.Node first, GasGrid.Node second) {
        return first == null ? second == null : first.equals(second);
    }

    private static boolean assertNoSideChange(GameTestHelper helper, String label, GasGrid grid,
                                              GasGrid.Node carrierBefore, GasGrid.Node carrierAfter,
                                              BlockPos target, GasGrid.Node targetAfter,
                                              HeatLedger.Report ledgerBefore, HeatLedger.Report ledgerAfter) {
        if (!sameNode(carrierBefore, carrierAfter) || targetAfter != null
                || grid.size() != 1 || !heatConserved(ledgerBefore, ledgerAfter)) {
            helper.fail(label + " rejection changed gas field or heat ledger target="
                    + target + " targetAfter=" + gasNodeText(targetAfter));
            return false;
        }
        return true;
    }

    @GameTest(template = "empty", timeoutTicks = 240, batch = BATCH)
    public static void overheatGasBudgetFullRejectsThenRetryCreditsOnce(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        reset(level);
        ElementTable table = ElementTableHolder.get();
        BlockPos pos = helper.absolutePos(new BlockPos(3, 2, 3));
        BlockPos carrierPos = pos.east(2);
        ContentField field = ContentField.get(level);
        GasGrid grid = FieldManager.state(level).gasGrid();
        int originalBudget = grid.budget();
        try {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(carrierPos, Blocks.AIR.defaultBlockState());
            double ambient = FieldManager.temperatureAt(level, pos);
            MaterialCase material = findPhaseMaterial(table, ambient, 0, Phase.GAS);
            if (material == null) {
                helper.fail("no gas ingot material found");
                return;
            }
            ItemStack stack = FormMaterializer.item(form("ingot"), material.material()).orElse(null);
            if (stack == null) {
                helper.fail("gas ingot not materialized");
                return;
            }
            stack.setCount(2);
            double hot = applyHeat(stack, material.temperature(), ambient);
            FormThermal.State phase = FormThermal.state(table, material.material(), hot,
                    ThermoHolder.get().standardPressure());
            if (!(hot > ambient) || phase.phase() != Phase.GAS) {
                helper.fail("fixture is not gas phase: " + phase.phase() + " temp=" + hot);
                return;
            }
            grid.clear();
            grid.setBudget(1);
            GasSubstance carrier = GasSubstance.synthetic(0x112233, 0.5);
            if (!grid.tryDeposit(carrierPos.getX(), carrierPos.getY(), carrierPos.getZ(),
                    Map.of(carrier, 1.0), 300.0)) {
                helper.fail("carrier node was not created");
                return;
            }
            GasGrid.Node carrierBefore = grid.nodeAt(carrierPos.getX(), carrierPos.getY(), carrierPos.getZ());
            field.put(pos, ContentCell.EMPTY);
            ItemStack before = stack.copy();
            HeatLedger.Report ledgerBefore = HeatLedger.report(level);
            boolean rejected = FormThermal.overheatItem(level, table, stack, pos, ambient);
            HeatLedger.Report ledgerAfter = HeatLedger.report(level);
            GasGrid.Node carrierAfter = grid.nodeAt(carrierPos.getX(), carrierPos.getY(), carrierPos.getZ());
            GasGrid.Node targetAfter = grid.nodeAt(pos.getX(), pos.getY(), pos.getZ());
            record("overheat", "case=FULL_REJECT budget=" + grid.budget() + " gridSize=" + grid.size()
                    + " changed=" + rejected + " before=" + stackText(before)
                    + " after=" + stackText(stack)
                    + " target=" + gasNodeText(targetAfter)
                    + " carrierBefore=" + gasNodeText(carrierBefore)
                    + " carrierAfter=" + gasNodeText(carrierAfter)
                    + " field=" + cellText(field.cell(pos))
                    + " block=" + level.getBlockState(pos)
                    + " " + ledgerText(ledgerBefore) + " -> " + ledgerText(ledgerAfter)
                    + " heatConserved=" + heatConserved(ledgerBefore, ledgerAfter));
            if (rejected || !sameStack(before, stack) || !field.cell(pos).empty()
                    || !level.getBlockState(pos).isAir()) {
                helper.fail("full gas budget consumed item or changed target block");
                return;
            }
            if (!assertNoSideChange(helper, "overheat full", grid, carrierBefore, carrierAfter,
                    pos, targetAfter, ledgerBefore, ledgerAfter)) {
                return;
            }
            grid.setBudget(2);
            ItemStack retryBefore = stack.copy();
            HeatLedger.Report retryLedgerBefore = HeatLedger.report(level);
            boolean accepted = FormThermal.overheatItem(level, table, stack, pos, ambient);
            HeatLedger.Report retryLedgerAfter = HeatLedger.report(level);
            GasGrid.Node nodeAtPos = grid.nodeAt(pos.getX(), pos.getY(), pos.getZ());
            GasGrid.Node carrierAfterRetry = grid.nodeAt(carrierPos.getX(), carrierPos.getY(), carrierPos.getZ());
            GasSubstance expectedGas = GasSubstance.of(table, material.material().identity());
            double expectedMoles = FormKineticsRules.Holder.get().reactionMoles();
            ItemStack expectedRemain = retryBefore.copy();
            expectedRemain.shrink(1);
            record("overheat", "case=FULL_RETRY budget=" + grid.budget() + " gridSize=" + grid.size()
                    + " changed=" + accepted + " before=" + stackText(retryBefore)
                    + " after=" + stackText(stack) + " expectedRemainCount=" + expectedRemain.getCount()
                    + " node=" + gasNodeText(nodeAtPos)
                    + " expectedGas=" + expectedGas.formula() + "|" + expectedGas.identity().key()
                    + " expectedMoles=" + expectedMoles
                    + " carrierAfter=" + gasNodeText(carrierAfterRetry)
                    + " field=" + cellText(field.cell(pos))
                    + " " + ledgerText(retryLedgerBefore) + " -> " + ledgerText(retryLedgerAfter)
                    + " heatConserved=" + heatConserved(retryLedgerBefore, retryLedgerAfter));
            if (!accepted || !sameStack(expectedRemain, stack) || stack.getCount() != 1
                    || grid.size() != 2 || nodeAtPos == null
                    || carrierBefore == null || !carrierBefore.equals(carrierAfterRetry)
                    || Math.abs(nodeAtPos.amount() - expectedMoles) > EPS
                    || Math.abs(partMoles(nodeAtPos, expectedGas) - expectedMoles) > EPS
                    || Math.abs(nodeAtPos.temperature() - hot) > EPS
                    || !field.cell(pos).empty()
                    || !heatConserved(retryLedgerBefore, retryLedgerAfter)) {
                helper.fail("overheat retry did not credit exactly one unit");
                return;
            }
        } finally {
            grid.setBudget(originalBudget);
            field.put(pos, ContentCell.EMPTY);
            reset(level);
        }
        helper.succeed();
    }

    private static double partMoles(GasGrid.Node node, GasSubstance substance) {
        if (node == null) {
            return 0.0;
        }
        GasParcel parcel = node.parts().get(substance);
        return parcel == null ? 0.0 : parcel.moles();
    }

    @GameTest(template = "empty", timeoutTicks = 240, batch = BATCH)
    public static void overheatGasBudgetOneNewSlotAcceptsExactlyOnce(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        reset(level);
        ElementTable table = ElementTableHolder.get();
        BlockPos pos = helper.absolutePos(new BlockPos(4, 2, 4));
        ContentField field = ContentField.get(level);
        GasGrid grid = FieldManager.state(level).gasGrid();
        int originalBudget = grid.budget();
        try {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            double ambient = FieldManager.temperatureAt(level, pos);
            MaterialCase material = findPhaseMaterial(table, ambient, 0, Phase.GAS);
            if (material == null) {
                helper.fail("no gas ingot material found");
                return;
            }
            ItemStack stack = FormMaterializer.item(form("ingot"), material.material()).orElse(null);
            if (stack == null) {
                helper.fail("gas ingot not materialized");
                return;
            }
            stack.setCount(2);
            double hot = applyHeat(stack, material.temperature(), ambient);
            if (FormThermal.state(table, material.material(), hot, ThermoHolder.get().standardPressure()).phase()
                    != Phase.GAS) {
                helper.fail("fixture is not gas phase");
                return;
            }
            grid.clear();
            grid.setBudget(1);
            field.put(pos, ContentCell.EMPTY);
            ItemStack before = stack.copy();
            HeatLedger.Report ledgerBefore = HeatLedger.report(level);
            boolean accepted = FormThermal.overheatItem(level, table, stack, pos, ambient);
            HeatLedger.Report ledgerAfter = HeatLedger.report(level);
            GasGrid.Node nodeAtPos = grid.nodeAt(pos.getX(), pos.getY(), pos.getZ());
            GasSubstance expectedGas = GasSubstance.of(table, material.material().identity());
            double expectedMoles = FormKineticsRules.Holder.get().reactionMoles();
            ItemStack expectedRemain = before.copy();
            expectedRemain.shrink(1);
            record("overheat", "case=ONE_NEW_SLOT budget=" + grid.budget() + " gridSize=" + grid.size()
                    + " changed=" + accepted + " before=" + stackText(before)
                    + " after=" + stackText(stack) + " expectedRemainCount=" + expectedRemain.getCount()
                    + " node=" + gasNodeText(nodeAtPos)
                    + " expectedGas=" + expectedGas.formula() + "|" + expectedGas.identity().key()
                    + " expectedMoles=" + expectedMoles
                    + " field=" + cellText(field.cell(pos))
                    + " block=" + level.getBlockState(pos)
                    + " " + ledgerText(ledgerBefore) + " -> " + ledgerText(ledgerAfter)
                    + " heatConserved=" + heatConserved(ledgerBefore, ledgerAfter));
            if (!accepted || !sameStack(expectedRemain, stack) || stack.getCount() != 1
                    || grid.size() != 1 || nodeAtPos == null
                    || Math.abs(nodeAtPos.amount() - expectedMoles) > EPS
                    || Math.abs(partMoles(nodeAtPos, expectedGas) - expectedMoles) > EPS
                    || Math.abs(nodeAtPos.temperature() - hot) > EPS
                    || !field.cell(pos).empty()
                    || !level.getBlockState(pos).isAir()
                    || !heatConserved(ledgerBefore, ledgerAfter)) {
                helper.fail("one-new-slot budget did not accept exactly one new node");
                return;
            }
        } finally {
            grid.setBudget(originalBudget);
            field.put(pos, ContentCell.EMPTY);
            reset(level);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 240, batch = BATCH)
    public static void overheatGasBudgetMergeableNodeAcceptsAtFullBudget(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        reset(level);
        ElementTable table = ElementTableHolder.get();
        BlockPos pos = helper.absolutePos(new BlockPos(5, 2, 4));
        ContentField field = ContentField.get(level);
        GasGrid grid = FieldManager.state(level).gasGrid();
        int originalBudget = grid.budget();
        try {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            double ambient = FieldManager.temperatureAt(level, pos);
            MaterialCase material = findPhaseMaterial(table, ambient, 0, Phase.GAS);
            if (material == null) {
                helper.fail("no gas ingot material found");
                return;
            }
            ItemStack stack = FormMaterializer.item(form("ingot"), material.material()).orElse(null);
            if (stack == null) {
                helper.fail("gas ingot not materialized");
                return;
            }
            stack.setCount(2);
            double hot = applyHeat(stack, material.temperature(), ambient);
            if (FormThermal.state(table, material.material(), hot, ThermoHolder.get().standardPressure()).phase()
                    != Phase.GAS) {
                helper.fail("fixture is not gas phase");
                return;
            }
            grid.clear();
            grid.setBudget(1);
            GasSubstance carrier = GasSubstance.synthetic(0x445566, 0.7);
            if (!grid.tryDeposit(pos.getX(), pos.getY(), pos.getZ(), Map.of(carrier, 0.5), 310.0)) {
                helper.fail("existing target node was not created");
                return;
            }
            GasGrid.Node existingBefore = grid.nodeAt(pos.getX(), pos.getY(), pos.getZ());
            field.put(pos, ContentCell.EMPTY);
            ItemStack before = stack.copy();
            HeatLedger.Report ledgerBefore = HeatLedger.report(level);
            boolean accepted = FormThermal.overheatItem(level, table, stack, pos, ambient);
            HeatLedger.Report ledgerAfter = HeatLedger.report(level);
            GasGrid.Node merged = grid.nodeAt(pos.getX(), pos.getY(), pos.getZ());
            GasSubstance expectedGas = GasSubstance.of(table, material.material().identity());
            double expectedMoles = FormKineticsRules.Holder.get().reactionMoles();
            double expectedAmount = 0.5 + expectedMoles;
            double expectedTemperature = blendTemperature(existingBefore.temperature(), existingBefore.parts(),
                    hot, Map.of(expectedGas, new GasParcel(expectedMoles, 1.0)), table);
            ItemStack expectedRemain = before.copy();
            expectedRemain.shrink(1);
            record("overheat", "case=MERGEABLE budget=" + grid.budget() + " gridSize=" + grid.size()
                    + " changed=" + accepted + " before=" + stackText(before)
                    + " after=" + stackText(stack) + " expectedRemainCount=" + expectedRemain.getCount()
                    + " existingBefore=" + gasNodeText(existingBefore)
                    + " merged=" + gasNodeText(merged)
                    + " expectedGas=" + expectedGas.formula() + "|" + expectedGas.identity().key()
                    + " expectedMoles=" + expectedMoles + " expectedAmount=" + expectedAmount
                    + " expectedTemperature=" + expectedTemperature
                    + " field=" + cellText(field.cell(pos))
                    + " block=" + level.getBlockState(pos)
                    + " " + ledgerText(ledgerBefore) + " -> " + ledgerText(ledgerAfter)
                    + " heatConserved=" + heatConserved(ledgerBefore, ledgerAfter));
            if (!accepted || !sameStack(expectedRemain, stack) || stack.getCount() != 1
                    || grid.size() != 1 || merged == null
                    || Math.abs(merged.amount() - expectedAmount) > EPS
                    || Math.abs(partMoles(merged, carrier) - 0.5) > EPS
                    || Math.abs(partMoles(merged, expectedGas) - expectedMoles) > EPS
                    || Math.abs(merged.temperature() - expectedTemperature) > EPS
                    || !field.cell(pos).empty()
                    || !level.getBlockState(pos).isAir()
                    || !heatConserved(ledgerBefore, ledgerAfter)) {
                helper.fail("mergeable existing node at full budget did not accept exactly once");
                return;
            }
        } finally {
            grid.setBudget(originalBudget);
            field.put(pos, ContentCell.EMPTY);
            reset(level);
        }
        helper.succeed();
    }

    private record ReverseSetup(FormBlockEntity target, FormBlockEntity catalyst, BlockPos pos,
                                List<BlockPos> blocked, BlockPos triggerPos, BlockPos releasePos) {
    }

    private static ReverseSetup setupReverse(ServerLevel level, BlockPos pos, ElementTable table,
                                             ReverseFixture fixture, CatalystCase catalystCase,
                                             boolean mergeableNode) {
        ResourceLocation formId = form("block");
        level.setBlockAndUpdate(pos, ModBlocks.formBlock(formId).defaultBlockState());
        if (!(level.getBlockEntity(pos) instanceof FormBlockEntity target)) {
            return null;
        }
        target.applyReaction(fixture.material(), fixture.reverseMaterial(), -1);
        target.setTemperature(fixture.temperature());
        target.setPhaseChangeState(0.37, 0.5);
        target.setReactionProgress(1.0);
        target.setDiffusionGradientUsed(3.0);
        target.setCatalystState(0.0, 1.0);

        BlockPos catalystPos = pos.east();
        level.setBlockAndUpdate(catalystPos, ModBlocks.formBlock(formId).defaultBlockState());
        if (!(level.getBlockEntity(catalystPos) instanceof FormBlockEntity catalyst)) {
            return null;
        }
        catalyst.setComposition(catalystCase.material());
        catalyst.setStructure(catalystCase.structure());
        catalyst.setCatalystState(0.4, 0.7);
        catalyst.setTemperature(320.0);

        List<BlockPos> blocked = new ArrayList<>();
        for (Direction direction : Direction.values()) {
            BlockPos neighbor = pos.relative(direction);
            if (neighbor.equals(catalystPos) || direction == Direction.UP) {
                continue;
            }
            level.setBlockAndUpdate(neighbor, Blocks.STONE.defaultBlockState());
            blocked.add(neighbor);
        }
        BlockPos releasePos = pos.above();
        level.setBlockAndUpdate(releasePos, Blocks.AIR.defaultBlockState());
        BlockPos triggerPos = pos;

        GasGrid grid = FieldManager.state(level).gasGrid();
        grid.clear();
        if (!grid.tryDeposit(triggerPos.getX(), triggerPos.getY(), triggerPos.getZ(),
                Map.of(fixture.partnerGas(), 2.0), 300.0)) {
            return null;
        }
        if (mergeableNode) {
            GasSubstance existing = GasSubstance.synthetic(0x778899, 0.8);
            if (!grid.tryDeposit(releasePos.getX(), releasePos.getY(), releasePos.getZ(),
                    Map.of(existing, 0.25), 310.0)) {
                return null;
            }
        }
        return new ReverseSetup(target, catalyst, pos, blocked, triggerPos, releasePos);
    }

    private static void cleanupReverse(ServerLevel level, ReverseSetup setup) {
        if (setup == null) {
            return;
        }
        for (BlockPos blocked : setup.blocked()) {
            level.setBlockAndUpdate(blocked, Blocks.AIR.defaultBlockState());
        }
        if (setup.pos() != null) {
            level.setBlockAndUpdate(setup.pos(), Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(setup.pos().east(), Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(setup.pos().above(), Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(setup.pos().above(2), Blocks.AIR.defaultBlockState());
        }
    }

    private static GasGrid.Node snapshotNode(GasGrid grid, BlockPos pos) {
        return grid.nodeAt(pos.getX(), pos.getY(), pos.getZ());
    }

    private static boolean assertReverseRejected(GameTestHelper helper, String label,
                                                  ReverseFixture fixture,
                                                  ReverseSetup setup, GasGrid grid,
                                                  GasGrid.Node triggerBefore, GasGrid.Node triggerAfter,
                                                  GasGrid.Node releaseAfter,
                                                  BlockState blockBefore, BlockState blockAfter,
                                                  HeatLedger.Report ledgerBefore,
                                                  HeatLedger.Report ledgerAfter) {
        FormBlockEntity target = setup.target();
        FormBlockEntity catalyst = setup.catalyst();
        if (!target.composition().equals(fixture.material())
                || Math.abs(target.phaseChangeProgress() - 0.37) > EPS
                || Math.abs(target.phaseChangeTarget() - 0.5) > EPS
                || Math.abs(target.reactionProgress() - 1.0) > EPS
                || Math.abs(target.diffusionGradientUsed() - 3.0) > EPS
                || Math.abs(catalyst.catalystOccupancy() - 0.4) > EPS
                || Math.abs(catalyst.catalystIntegrity() - 0.7) > EPS
                || !blockBefore.equals(blockAfter)
                || !sameNode(triggerBefore, triggerAfter) || releaseAfter != null
                || !heatConserved(ledgerBefore, ledgerAfter)) {
            helper.fail(label + " rejection did not restore reaction, catalyst, gas or heat state");
            return false;
        }
        return true;
    }

    @GameTest(template = "empty", timeoutTicks = 300, batch = BATCH)
    public static void reverseFormReactionFullGasBudgetRestoresThenRetryCreditsOnce(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        reset(level);
        ElementTable table = ElementTableHolder.get();
        GasGrid grid = FieldManager.state(level).gasGrid();
        int originalBudget = grid.budget();
        BlockPos pos = helper.absolutePos(new BlockPos(4, 3, 4));
        ReverseSetup setup = null;
        try {
            CatalystCase catalystCase = findPorousCatalyst(table);
            if (catalystCase == null) {
                helper.fail("no porous catalyst fixture found");
                return;
            }
            double ambient = FieldManager.temperatureAt(level, pos);
            ReverseFixture fixture = findReverseFixture(table, catalystCase, ambient);
            if (fixture == null) {
                helper.fail("no non-spontaneous reverse reaction fixture found");
                return;
            }
            setup = setupReverse(level, pos, table, fixture, catalystCase, false);
            if (setup == null) {
                helper.fail("reverse reaction fixture setup failed");
                return;
            }
            grid.setBudget(grid.size());
            BlockState blockBefore = level.getBlockState(pos);
            GasGrid.Node triggerBefore = snapshotNode(grid, setup.triggerPos());
            HeatLedger.Report ledgerBefore = HeatLedger.report(level);
            boolean rejected = FormReaction.reactAt(level, pos, table, setup.target());
            HeatLedger.Report ledgerAfter = HeatLedger.report(level);
            GasGrid.Node triggerAfter = snapshotNode(grid, setup.triggerPos());
            GasGrid.Node releaseAfter = snapshotNode(grid, setup.releasePos());
            BlockState blockAfter = level.getBlockState(pos);
            record("reverse", "case=FULL_REJECT budget=" + grid.budget() + " gridSize=" + grid.size()
                    + " changed=" + rejected
                    + " channel=" + fixture.channel().kind() + " dG=" + fixture.channel().deltaG()
                    + " required=" + fixture.required()
                    + " material=" + compositionText(fixture.material())
                    + " reverse=" + compositionText(fixture.reverseMaterial())
                    + " partner=" + compositionText(fixture.partner())
                    + " catalyst=" + compositionText(fixture.catalyst())
                    + " target=" + formStateText(setup.target())
                    + " catalystState=" + formStateText(setup.catalyst())
                    + " blockBefore=" + blockBefore + " blockAfter=" + blockAfter
                    + " triggerBefore=" + gasNodeText(triggerBefore)
                    + " triggerAfter=" + gasNodeText(triggerAfter)
                    + " releaseAfter=" + gasNodeText(releaseAfter)
                    + " " + ledgerText(ledgerBefore) + " -> " + ledgerText(ledgerAfter)
                    + " heatConserved=" + heatConserved(ledgerBefore, ledgerAfter));
            if (rejected) {
                helper.fail("full gas budget accepted reverse release");
                return;
            }
            if (!assertReverseRejected(helper, "reverse full", fixture, setup, grid, triggerBefore,
                    triggerAfter, releaseAfter, blockBefore, blockAfter, ledgerBefore, ledgerAfter)) {
                return;
            }
            double temperatureBeforeRetry = setup.target().temperature();
            grid.setBudget(grid.size() + 1);
            BlockState retryBlockBefore = level.getBlockState(pos);
            HeatLedger.Report retryLedgerBefore = HeatLedger.report(level);
            boolean accepted = FormReaction.reactAt(level, pos, table, setup.target());
            HeatLedger.Report retryLedgerAfter = HeatLedger.report(level);
            GasGrid.Node triggerAfterRetry = snapshotNode(grid, setup.triggerPos());
            GasGrid.Node releaseNode = snapshotNode(grid, setup.releasePos());
            BlockState retryBlockAfter = level.getBlockState(pos);
            record("reverse", "case=FULL_RETRY budget=" + grid.budget() + " gridSize=" + grid.size()
                    + " changed=" + accepted
                    + " target=" + formStateText(setup.target())
                    + " catalystState=" + formStateText(setup.catalyst())
                    + " blockBefore=" + retryBlockBefore + " blockAfter=" + retryBlockAfter
                    + " triggerAfter=" + gasNodeText(triggerAfterRetry)
                    + " releaseNode=" + gasNodeText(releaseNode)
                    + " expectedRequired=" + fixture.required()
                    + " expectedGas=" + fixture.partnerGas().formula() + "|"
                    + fixture.partnerGas().identity().key()
                    + " temperatureBeforeRetry=" + temperatureBeforeRetry
                    + " " + ledgerText(retryLedgerBefore) + " -> " + ledgerText(retryLedgerAfter)
                    + " heatConserved=" + heatConserved(retryLedgerBefore, retryLedgerAfter));
            if (!accepted || !setup.target().composition().equals(fixture.reverseMaterial())
                    || !setup.target().reverseComposition().equals(fixture.material())
                    || Math.abs(setup.target().reactionProgress()) > EPS
                    || Math.abs(setup.target().diffusionGradientUsed()) > EPS
                    || Math.abs(setup.target().phaseChangeProgress() - 0.37) > EPS
                    || Math.abs(setup.target().phaseChangeTarget() - 0.5) > EPS
                    || !retryBlockBefore.equals(retryBlockAfter)
                    || grid.size() != 2 || releaseNode == null
                    || !triggerBefore.equals(triggerAfterRetry)
                    || Math.abs(releaseNode.amount() - fixture.required()) > EPS
                    || Math.abs(partMoles(releaseNode, fixture.partnerGas()) - fixture.required()) > EPS
                    || Math.abs(releaseNode.temperature() - temperatureBeforeRetry) > EPS
                    || !(setup.catalyst().catalystOccupancy() > 0.4)
                    || !(setup.catalyst().catalystIntegrity() < 0.7)
                    || !heatConserved(retryLedgerBefore, retryLedgerAfter)) {
                helper.fail("reverse retry did not credit exactly one release");
                return;
            }
        } finally {
            grid.setBudget(originalBudget);
            cleanupReverse(level, setup);
            reset(level);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 300, batch = BATCH)
    public static void reverseFormReactionOneNewSlotAcceptsExactlyOnce(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        reset(level);
        ElementTable table = ElementTableHolder.get();
        GasGrid grid = FieldManager.state(level).gasGrid();
        int originalBudget = grid.budget();
        BlockPos pos = helper.absolutePos(new BlockPos(3, 3, 5));
        ReverseSetup setup = null;
        try {
            CatalystCase catalystCase = findPorousCatalyst(table);
            if (catalystCase == null) {
                helper.fail("no porous catalyst fixture found");
                return;
            }
            double ambient = FieldManager.temperatureAt(level, pos);
            ReverseFixture fixture = findReverseFixture(table, catalystCase, ambient);
            if (fixture == null) {
                helper.fail("no non-spontaneous reverse reaction fixture found");
                return;
            }
            setup = setupReverse(level, pos, table, fixture, catalystCase, false);
            if (setup == null) {
                helper.fail("reverse reaction fixture setup failed");
                return;
            }
            grid.setBudget(grid.size() + 1);
            BlockState blockBefore = level.getBlockState(pos);
            GasGrid.Node triggerBefore = snapshotNode(grid, setup.triggerPos());
            double temperatureBefore = setup.target().temperature();
            HeatLedger.Report ledgerBefore = HeatLedger.report(level);
            boolean accepted = FormReaction.reactAt(level, pos, table, setup.target());
            HeatLedger.Report ledgerAfter = HeatLedger.report(level);
            GasGrid.Node triggerAfter = snapshotNode(grid, setup.triggerPos());
            GasGrid.Node releaseNode = snapshotNode(grid, setup.releasePos());
            BlockState blockAfter = level.getBlockState(pos);
            record("reverse", "case=ONE_NEW_SLOT budget=" + grid.budget() + " gridSize=" + grid.size()
                    + " changed=" + accepted
                    + " required=" + fixture.required()
                    + " material=" + compositionText(fixture.material())
                    + " reverse=" + compositionText(fixture.reverseMaterial())
                    + " partner=" + compositionText(fixture.partner())
                    + " target=" + formStateText(setup.target())
                    + " catalystState=" + formStateText(setup.catalyst())
                    + " blockBefore=" + blockBefore + " blockAfter=" + blockAfter
                    + " triggerBefore=" + gasNodeText(triggerBefore)
                    + " triggerAfter=" + gasNodeText(triggerAfter)
                    + " releaseNode=" + gasNodeText(releaseNode)
                    + " temperatureBefore=" + temperatureBefore
                    + " " + ledgerText(ledgerBefore) + " -> " + ledgerText(ledgerAfter)
                    + " heatConserved=" + heatConserved(ledgerBefore, ledgerAfter));
            if (!accepted || !setup.target().composition().equals(fixture.reverseMaterial())
                    || Math.abs(setup.target().reactionProgress()) > EPS
                    || Math.abs(setup.target().diffusionGradientUsed()) > EPS
                    || Math.abs(setup.target().phaseChangeProgress() - 0.37) > EPS
                    || !blockBefore.equals(blockAfter)
                    || grid.size() != 2 || releaseNode == null
                    || !triggerBefore.equals(triggerAfter)
                    || Math.abs(releaseNode.amount() - fixture.required()) > EPS
                    || Math.abs(partMoles(releaseNode, fixture.partnerGas()) - fixture.required()) > EPS
                    || Math.abs(releaseNode.temperature() - temperatureBefore) > EPS
                    || !(setup.catalyst().catalystOccupancy() > 0.4)
                    || !(setup.catalyst().catalystIntegrity() < 0.7)
                    || !heatConserved(ledgerBefore, ledgerAfter)) {
                helper.fail("one-new-slot reverse release did not accept exactly once");
                return;
            }
        } finally {
            grid.setBudget(originalBudget);
            cleanupReverse(level, setup);
            reset(level);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 300, batch = BATCH)
    public static void reverseFormReactionMergeableNodeAcceptsAtFullBudget(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        reset(level);
        ElementTable table = ElementTableHolder.get();
        GasGrid grid = FieldManager.state(level).gasGrid();
        int originalBudget = grid.budget();
        BlockPos pos = helper.absolutePos(new BlockPos(5, 3, 5));
        ReverseSetup setup = null;
        try {
            CatalystCase catalystCase = findPorousCatalyst(table);
            if (catalystCase == null) {
                helper.fail("no porous catalyst fixture found");
                return;
            }
            double ambient = FieldManager.temperatureAt(level, pos);
            ReverseFixture fixture = findReverseFixture(table, catalystCase, ambient);
            if (fixture == null) {
                helper.fail("no non-spontaneous reverse reaction fixture found");
                return;
            }
            setup = setupReverse(level, pos, table, fixture, catalystCase, true);
            if (setup == null) {
                helper.fail("reverse reaction fixture setup failed");
                return;
            }
            grid.setBudget(grid.size());
            GasSubstance existing = GasSubstance.synthetic(0x778899, 0.8);
            GasGrid.Node existingBefore = snapshotNode(grid, setup.releasePos());
            GasGrid.Node triggerBefore = snapshotNode(grid, setup.triggerPos());
            double temperatureBefore = setup.target().temperature();
            HeatLedger.Report ledgerBefore = HeatLedger.report(level);
            boolean accepted = FormReaction.reactAt(level, pos, table, setup.target());
            HeatLedger.Report ledgerAfter = HeatLedger.report(level);
            GasGrid.Node merged = snapshotNode(grid, setup.releasePos());
            GasGrid.Node triggerAfter = snapshotNode(grid, setup.triggerPos());
            double expectedAmount = 0.25 + fixture.required();
            double expectedTemperature = blendTemperature(existingBefore.temperature(), existingBefore.parts(),
                    temperatureBefore,
                    Map.of(fixture.partnerGas(), new GasParcel(fixture.required(), 1.0)), table);
            record("reverse", "case=MERGEABLE budget=" + grid.budget() + " gridSize=" + grid.size()
                    + " changed=" + accepted
                    + " required=" + fixture.required()
                    + " material=" + compositionText(fixture.material())
                    + " reverse=" + compositionText(fixture.reverseMaterial())
                    + " partner=" + compositionText(fixture.partner())
                    + " target=" + formStateText(setup.target())
                    + " catalystState=" + formStateText(setup.catalyst())
                    + " existingBefore=" + gasNodeText(existingBefore)
                    + " triggerBefore=" + gasNodeText(triggerBefore)
                    + " triggerAfter=" + gasNodeText(triggerAfter)
                    + " merged=" + gasNodeText(merged)
                    + " expectedAmount=" + expectedAmount + " expectedTemperature=" + expectedTemperature
                    + " " + ledgerText(ledgerBefore) + " -> " + ledgerText(ledgerAfter)
                    + " heatConserved=" + heatConserved(ledgerBefore, ledgerAfter));
            if (!accepted || !setup.target().composition().equals(fixture.reverseMaterial())
                    || Math.abs(setup.target().reactionProgress()) > EPS
                    || Math.abs(setup.target().diffusionGradientUsed()) > EPS
                    || Math.abs(setup.target().phaseChangeProgress() - 0.37) > EPS
                    || grid.size() != 2 || merged == null
                    || !triggerBefore.equals(triggerAfter)
                    || Math.abs(merged.amount() - expectedAmount) > EPS
                    || Math.abs(partMoles(merged, existing) - 0.25) > EPS
                    || Math.abs(partMoles(merged, fixture.partnerGas()) - fixture.required()) > EPS
                    || Math.abs(merged.temperature() - expectedTemperature) > EPS
                    || !(setup.catalyst().catalystOccupancy() > 0.4)
                    || !(setup.catalyst().catalystIntegrity() < 0.7)
                    || !heatConserved(ledgerBefore, ledgerAfter)) {
                helper.fail("mergeable reverse release at full budget did not accept exactly once");
                return;
            }
        } finally {
            grid.setBudget(originalBudget);
            cleanupReverse(level, setup);
            reset(level);
        }
        helper.succeed();
    }

    private static final class BuiltInRegistriesItem {
        private BuiltInRegistriesItem() {
        }

        static ResourceLocation itemId(ItemStack stack) {
            return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        }
    }
}
