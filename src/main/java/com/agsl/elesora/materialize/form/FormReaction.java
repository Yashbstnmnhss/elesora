package com.agsl.elesora.materialize.form;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.form.FormRules;
import com.agsl.elesora.binding.form.FormRulesHolder;
import com.agsl.elesora.container.Boundary;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.container.ReactionEnvironment;
import com.agsl.elesora.materialize.gas.engine.GasFormula;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.ContentField;
import com.agsl.elesora.materialize.liquid.HeatLedger;
import com.agsl.elesora.materialize.liquid.LiquidFieldManager;
import com.agsl.elesora.materialize.liquid.LiquidLayers;
import com.agsl.elesora.materialize.liquid.LiquidVolume;
import com.agsl.elesora.content.ModBlocks;
import com.agsl.elesora.reaction.ReactionChannel;
import com.agsl.elesora.reaction.ReactionContext;
import com.agsl.elesora.reaction.StoichEntry;
import com.agsl.elesora.reaction.ReactionEngine;
import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.CompoundGenerator;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.thermo.Phase;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class FormReaction {
    public record Candidate(ReactionChannel channel, CompositionData partner, String partnerFormula) {
    }

    private FormReaction() {
    }

    public static List<ReactionChannel> evaluate(ElementTable table, CompositionData material,
                                                CompositionData partner,
                                                ReactionEnvironment environment) {
        return evaluate(table, material, partner, environment, null);
    }

    public static List<ReactionChannel> evaluate(ElementTable table, CompositionData material,
                                                CompositionData partner,
                                                ReactionEnvironment environment,
                                                CompositionData catalyst) {
        if (table == null || material == null || material.empty()) {
            return List.of();
        }
        Compound first = CompoundGenerator.create(table, material.counts());
        Compound second = partner == null || partner.empty()
                ? null
                : CompoundGenerator.create(table, partner.counts());
        Compound surface = catalyst == null || catalyst.empty()
                ? null
                : CompoundGenerator.create(table, catalyst.counts());
        return ReactionEngine.evaluate(
                new ReactionContext(table, first, second, surface, environment));
    }

    public static Optional<Candidate> find(ElementTable table, CompositionData material,
                                           CompositionData partner,
                                           ReactionEnvironment environment) {
        return find(table, material, partner, environment, null);
    }

    public static Optional<Candidate> find(ElementTable table, CompositionData material,
                                           CompositionData partner,
                                           ReactionEnvironment environment,
                                           CompositionData catalyst) {
        ReactionChannel best = null;
        double score = Double.NEGATIVE_INFINITY;
        FormKineticsRules rules = FormKineticsRules.Holder.get();
        for (ReactionChannel channel : evaluate(table, material, partner, environment, catalyst)) {
            if ("phase".equals(channel.kind())
                    || channel.rate() <= 0.0 || channel.productAtoms().isEmpty()) {
                continue;
            }
            int reactants = atoms(channel.reactantAtoms());
            int products = atoms(channel.productAtoms());
            if (reactants != products || sameCounts(material.counts(), channel.productAtoms())) {
                continue;
            }
            double direction = channel.spontaneous() ? 1.0 : rules.reverseRateScale();
            double value = channel.rate() * Math.abs(channel.deltaG())
                    * direction * equilibriumFactor(channel);
            if (value > score) {
                score = value;
                best = channel;
            }
        }
        if (best == null) {
            return Optional.empty();
        }
        return Optional.of(new Candidate(best, partner,
                partner == null ? "" : partner.formula()));
    }

    public static double specificSurface(double porosity) {
        double phi = Math.max(0.0, Math.min(0.99, porosity));
        return FormKineticsRules.Holder.get().specificSurfaceScale() * phi / Math.max(1.0e-6, 1.0 - phi);
    }

    public static double diffusionFactor(double porosity) {
        double phi = Math.max(0.0, Math.min(1.0, porosity));
        return Math.exp(-FormKineticsRules.Holder.get().diffusionPenalty() * phi);
    }

    public static double equilibriumFactor(ReactionChannel channel) {
        if (channel == null) {
            return 0.0;
        }
        double equilibrium = channel.equilibrium();
        if (!Double.isFinite(equilibrium)) {
            return 1.0;
        }
        if (equilibrium <= 0.0) {
            return 0.0;
        }
        return equilibrium / (1.0 + equilibrium);
    }

    public static double diffusionGradientFactor(double used, int budget) {
        if (budget <= 0) {
            return 1.0;
        }
        double remaining = Math.max(0.0, 1.0 - Math.max(0.0, used) / budget);
        return Math.max(0.1, remaining);
    }

    public static double catalystActivity(double occupancy, double integrity) {
        double free = Math.max(0.0, 1.0 - Math.max(0.0, Math.min(1.0, occupancy)));
        double alive = Math.max(0.0, Math.min(1.0, integrity));
        return free * alive;
    }

    public static double catalystRecoveredOccupancy(double occupancy, double rate) {
        return Math.max(0.0, Math.max(0.0, Math.min(1.0, occupancy)) - Math.max(0.0, rate));
    }

    public static double catalystRecoveredIntegrity(double integrity, double rate) {
        return Math.min(1.0, Math.max(0.0, Math.min(1.0, integrity)) + Math.max(0.0, rate));
    }

    public static void regenerateCatalyst(FormBlockEntity entity) {
        if (entity == null) {
            return;
        }
        double rate = FormKineticsRules.Holder.get().catalyst().recoveryRate();
        double occupancy = catalystRecoveredOccupancy(entity.catalystOccupancy(), rate);
        double integrity = catalystRecoveredIntegrity(entity.catalystIntegrity(), rate);
        if (Math.abs(occupancy - entity.catalystOccupancy()) > 1.0e-9
                || Math.abs(integrity - entity.catalystIntegrity()) > 1.0e-9) {
            entity.setCatalystState(occupancy, integrity);
        }
    }

    public static double partnerMoles(ReactionChannel channel, CompositionData partner) {
        if (channel == null || partner == null || partner.empty()) {
            return 0.0;
        }
        double coefficient = partnerCoefficient(channel.reactants(), partner.formula());
        if (coefficient <= 0.0) {
            coefficient = partnerCoefficient(channel.products(), partner.formula());
        }
        return FormKineticsRules.Holder.get().reactionMoles() * Math.max(1.0, coefficient);
    }

    private static double partnerCoefficient(List<StoichEntry> entries, String formula) {
        double total = 0.0;
        for (var entry : entries) {
            if (entry.formula().equals(formula)) {
                total += Math.max(1, entry.coefficient());
            }
        }
        return total;
    }

    public static List<BlockPos> diffusionTargets(BlockPos origin, int budget) {
        if (origin == null || budget <= 0) {
            return List.of();
        }
        List<BlockPos> targets = new ArrayList<>();
        for (Direction direction : Direction.values()) {
            if (targets.size() >= budget) {
                break;
            }
            targets.add(origin.relative(direction));
        }
        return List.copyOf(targets);
    }

    public record ReleaseResult(boolean released, int slots, double moles) {
    }

    public static ReleaseResult releasePartner(ServerLevel level, BlockPos pos, ElementTable table,
                                               CompositionData partner, Phase phase, double moles,
                                               double temperature, int budget) {
        if (level == null || pos == null || table == null || partner == null || partner.empty()
                || phase == null || moles <= 1.0e-9 || budget <= 0) {
            return new ReleaseResult(false, 0, 0.0);
        }
        HeatLedger.Report before = HeatLedger.report(level);
        int slots;
        if (phase == Phase.GAS) {
            slots = releaseGas(level, pos, GasSubstance.of(table, partner.identity()), moles, temperature, budget);
        } else if (phase == Phase.LIQUID) {
            slots = releaseLiquid(level, pos, partner, moles, temperature, budget);
        } else if (phase == Phase.SOLID) {
            double unit = FormKineticsRules.Holder.get().reactionMoles();
            long blocks = Math.round(moles / unit);
            if (blocks <= 0 || blocks > budget || Math.abs(blocks * unit - moles) > 1.0e-9) {
                return new ReleaseResult(false, 0, 0.0);
            }
            slots = releaseSolid(level, pos, table, partner, temperature, (int) blocks, budget);
        } else {
            slots = releaseGas(level, pos, GasSubstance.of(table, partner.identity()), moles, temperature, budget);
        }
        if (slots > 0) {
            closeLedger(level, before);
        }
        return new ReleaseResult(slots > 0, slots, slots > 0 ? moles : 0.0);
    }

    private static int releaseGas(ServerLevel level, BlockPos pos, GasSubstance gas,
                                  double moles, double temperature, int budget) {
        List<BlockPos> targets = new ArrayList<>();
        for (BlockPos target : diffusionTargets(pos, budget)) {
            if (level.hasChunkAt(target) && level.getBlockState(target).isAir()) {
                targets.add(target);
            }
        }
        if (targets.isEmpty() || moles <= 1.0e-9) {
            return 0;
        }
        return FieldManager.state(level).gasGrid().tryDistribute(targets, gas, moles, temperature)
                ? targets.size() : 0;
    }

    private static int releaseLiquid(ServerLevel level, BlockPos pos, CompositionData partner,
                                     double moles, double temperature, int budget) {
        List<BlockPos> targets = new ArrayList<>();
        for (BlockPos target : diffusionTargets(pos, budget)) {
            if (LiquidFieldManager.canHold(level, target)
                    && LiquidFieldManager.capacity(level, target)
                    - LiquidFieldManager.cell(level, target).volume() > 1.0e-6) {
                targets.add(target);
            }
        }
        if (targets.isEmpty() || moles <= 1.0e-9) {
            return 0;
        }
        double remaining = moles;
        int used = 0;
        for (BlockPos target : targets) {
            if (remaining <= 1.0e-9) {
                break;
            }
            double free = Math.max(0.0, LiquidFieldManager.capacity(level, target)
                    - LiquidFieldManager.cell(level, target).volume());
            if (free <= 1.0e-6) {
                continue;
            }
            double share = Math.min(remaining, moles / targets.size());
            double volume = Math.min(free, LiquidVolume.FULL * (share / Math.max(1.0e-9, moles)));
            if (volume <= 1.0e-6) {
                continue;
            }
            LiquidFieldManager.add(level, target, partner, share, volume, temperature);
            remaining -= share;
            used++;
        }
        return used;
    }

    private static void closeLedger(ServerLevel level, HeatLedger.Report before) {
        HeatLedger.Report after = HeatLedger.report(level);
        HeatLedger.addEnvironment(level, before.total() - after.total());
    }

    private static int releaseSolid(ServerLevel level, BlockPos pos, ElementTable table,
                                    CompositionData partner, double temperature, int blocks, int budget) {
        FormRules.Rule rule = null;
        int bestUnits = -1;
        for (FormRules.Rule candidate : FormRulesHolder.get().rules()) {
            if (candidate.placement() != FormRules.Placement.BLOCK
                    || ModBlocks.formBlock(candidate.id()) == null) {
                continue;
            }
            if (!FormProperties.of(candidate.id(), partner, table,
                    FormPropertiesRules.Holder.get()).formValid()) {
                continue;
            }
            int units = FormConversion.units(candidate.id());
            if (units > bestUnits) {
                bestUnits = units;
                rule = candidate;
            }
        }
        if (rule == null) {
            return 0;
        }
        Block block = ModBlocks.formBlock(rule.id());
        if (block == null) {
            return 0;
        }
        List<BlockPos> targets = diffusionTargets(pos, budget).stream()
                .filter(target -> level.getBlockState(target).isAir())
                .limit(blocks).toList();
        if (targets.size() < blocks) {
            return 0;
        }
        int placed = 0;
        for (BlockPos target : targets) {
            level.setBlock(target, block.defaultBlockState(), 3);
            if (level.getBlockEntity(target) instanceof FormBlockEntity released) {
                released.setComposition(partner);
                released.setTemperature(temperature);
                placed++;
            }
        }
        return placed;
    }

    public static double progressStep(ReactionChannel channel, double porosity) {
        if (channel == null || channel.rate() <= 0.0) {
            return 0.0;
        }
        FormKineticsRules rules = FormKineticsRules.Holder.get();
        double surface = 1.0 + specificSurface(porosity) * 0.1;
        double diffusion = Math.max(0.05, diffusionFactor(porosity));
        double saturation = channel.rate() / (channel.rate() + 1.0);
        return Math.max(0.0, Math.min(1.0,
                rules.reactionProgressRate() * surface * diffusion * saturation
                        * equilibriumFactor(channel)));
    }

    private static boolean advanceProgress(FormBlockEntity entity, ReactionChannel channel,
                                           double porosity, FormBlockEntity catalyst) {
        FormKineticsRules rules = FormKineticsRules.Holder.get();
        double activity = catalyst == null ? 1.0
                : catalystActivity(catalyst.catalystOccupancy(), catalyst.catalystIntegrity());
        double gradient = diffusionGradientFactor(entity.diffusionGradientUsed(),
                rules.diffusionGradientBudget());
        double step = progressStep(channel, porosity) * activity * gradient;
        entity.setDiffusionGradientUsed(entity.diffusionGradientUsed() + 1.0);
        if (catalyst != null && step > 0.0) {
            double occupancy = catalyst.catalystOccupancy()
                    + (1.0 - catalyst.catalystOccupancy())
                    * Math.min(rules.catalyst().occupancyLimit(), step);
            double integrity = Math.max(0.0, catalyst.catalystIntegrity()
                    - rules.catalyst().deactivationRate() * step);
            catalyst.setCatalystState(occupancy, integrity);
        }
        if (step <= 1.0e-9) {
            return false;
        }
        double next = entity.reactionProgress() + step;
        if (next < 1.0) {
            entity.setReactionProgress(next);
            return false;
        }
        entity.setReactionProgress(0.0);
        return true;
    }

    private static Optional<CompositionData> productFor(ElementTable table, FormBlockEntity entity,
                                                        Candidate candidate) {
        if (!candidate.channel().spontaneous() && !entity.reverseComposition().empty()) {
            return Optional.of(entity.reverseComposition());
        }
        return productComposition(table, candidate.channel());
    }

    public static Optional<CompositionData> productComposition(ElementTable table,
                                                               ReactionChannel channel) {
        if (table == null || channel == null || channel.productAtoms().isEmpty()) {
            return Optional.empty();
        }
        if (atoms(channel.reactantAtoms()) != atoms(channel.productAtoms())) {
            return Optional.empty();
        }
        List<ElementCount> counts = channel.productAtoms();
        return Optional.of(new CompositionData(GasSubstance.of(table, counts).formula(), counts));
    }

    public static boolean reactAt(ServerLevel level, BlockPos pos, ElementTable table,
                                  FormBlockEntity entity) {
        if (level == null || pos == null || table == null || entity == null
                || entity.composition().empty()) {
            return false;
        }
        regenerateCatalyst(entity);
        FormKineticsRules rules = FormKineticsRules.Holder.get();
        String formula = FieldManager.gasFormulaAt(level, pos, rules.reactionRadius());
        if (formula == null || formula.isEmpty()) {
            return reactSolidNeighbour(level, pos, table, entity)
                    || reactLiquidNeighbour(level, pos, table, entity);
        }
        double available = FieldManager.state(level).gasSpeciesAt(pos.getX() + 0.5,
                pos.getY() + 0.5, pos.getZ() + 0.5, rules.reactionRadius())
                .getOrDefault(formula, 0.0);
        if (available + 1.0e-9 < rules.reactionMoles()) {
            return reactSolidNeighbour(level, pos, table, entity)
                    || reactLiquidNeighbour(level, pos, table, entity);
        }
        List<ElementCount> partnerCounts;
        try {
            partnerCounts = GasFormula.parse(table, formula);
        } catch (IllegalArgumentException error) {
            return reactSolidNeighbour(level, pos, table, entity)
                    || reactLiquidNeighbour(level, pos, table, entity);
        }
        CompositionData partner = new CompositionData(formula, partnerCounts);
        double temperature = Math.max(entity.temperature(), FieldManager.temperatureAt(level, pos));
        double pressure = FieldManager.state(level).gasPressureAt(
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        FormBlockEntity catalyst = catalystBlockAt(level, pos, table, entity, null);
        Candidate candidate = find(table, entity.composition(), partner,
                environment(level, pos, table, entity, null, temperature, pressure),
                catalyst == null ? null : catalyst.composition()).orElse(null);
        if (candidate == null) {
            return false;
        }
        CompositionData product = productFor(table, entity, candidate).orElse(null);
        if (product == null) {
            return false;
        }
        boolean reverse = !candidate.channel().spontaneous()
                && !entity.reverseComposition().empty();
        double required = partnerMoles(candidate.channel(), partner);
        if (!reverse && available + 1.0e-9 < required) {
            return false;
        }
        double progressBefore = entity.reactionProgress();
        double gradientBefore = entity.diffusionGradientUsed();
        double occupancyBefore = catalyst == null ? 0.0 : catalyst.catalystOccupancy();
        double integrityBefore = catalyst == null ? 0.0 : catalyst.catalystIntegrity();
        if (!advanceProgress(entity, candidate.channel(),
                porosityAt(level, pos, table, entity), catalyst)) {
            return true;
        }
        if (reverse) {
            if (!releasePartner(level, pos, table, partner, Phase.GAS,
                    required, entity.temperature(), rules.diffusionGradientBudget()).released()) {
                entity.setReactionProgress(progressBefore);
                entity.setDiffusionGradientUsed(gradientBefore);
                if (catalyst != null) {
                    catalyst.setCatalystState(occupancyBefore, integrityBefore);
                }
                return false;
            }
            applyComposition(level, table, entity, product, candidate.channel());
            return true;
        }
        double absorbed = FieldManager.absorbGas(level, pos, rules.reactionRadius(),
                formula, required);
        if (absorbed + 1.0e-9 < required) {
            return false;
        }
        applyComposition(level, table, entity, product, candidate.channel());
        return true;
    }

    private static ReactionEnvironment environment(ServerLevel level, BlockPos pos,
                                                   ElementTable table, FormBlockEntity entity,
                                                   CompositionData partner,
                                                   double temperature, double pressure) {
        Map<String, Integer> contents = new LinkedHashMap<>();
        Map<String, Double> gas = FieldManager.state(level).gasSpeciesAt(
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                FormKineticsRules.Holder.get().reactionRadius());
        for (Map.Entry<String, Double> entry : gas.entrySet()) {
            int amount = (int) Math.round(entry.getValue());
            if (amount > 0) {
                contents.put(entry.getKey(), amount);
            }
        }
        double porosity = porosityAt(level, pos, table, entity);
        String wall = partner == null ? entity.composition().formula() : partner.formula();
        FormKineticsRules rules = FormKineticsRules.Holder.get();
        String catalyst = porosity >= rules.catalystMinPorosity()
                ? "porous:" + entity.composition().formula() : "";
        return ReactionEnvironment.fixed(temperature, pressure, 1.0, contents,
                Boundary.OPEN, wall, catalyst);
    }

    private static double porosityAt(ServerLevel level, BlockPos pos, ElementTable table,
                                     FormBlockEntity entity) {
        if (level.getBlockState(pos).getBlock() instanceof FormBlock form) {
            return FormProperties.of(form.formId(), entity.composition(),
                    entity.structure()).porosity();
        }
        return 0.0;
    }

    private static FormBlockEntity catalystBlockAt(ServerLevel level, BlockPos pos, ElementTable table,
                                                   FormBlockEntity entity, BlockPos excluded) {
        FormKineticsRules rules = FormKineticsRules.Holder.get();
        int budget = Math.max(0, rules.reactionBudget());
        int checked = 0;
        for (Direction direction : Direction.values()) {
            if (checked++ >= budget) {
                break;
            }
            BlockPos other = pos.relative(direction);
            if (other.equals(excluded) || other.equals(pos)) {
                continue;
            }
            if (!(level.getBlockEntity(other) instanceof FormBlockEntity candidate)
                    || candidate.composition().empty()) {
                continue;
            }
            double porosity = porosityAt(level, other, table, candidate);
            if (porosity >= rules.catalystMinPorosity()
                    && catalystActivity(candidate.catalystOccupancy(),
                    candidate.catalystIntegrity()) > 1.0e-6) {
                return candidate;
            }
        }
        return null;
    }

    private static CompositionData catalystAt(ServerLevel level, BlockPos pos, ElementTable table,
                                              FormBlockEntity entity, BlockPos excluded) {
        FormBlockEntity catalyst = catalystBlockAt(level, pos, table, entity, excluded);
        return catalyst == null ? null : catalyst.composition();
    }

    private static boolean reactSolidNeighbour(ServerLevel level, BlockPos pos, ElementTable table,
                                               FormBlockEntity entity) {
        int budget = Math.max(0, FormKineticsRules.Holder.get().reactionBudget());
        int checked = 0;
        for (Direction direction : Direction.values()) {
            if (checked++ >= budget) {
                break;
            }
            BlockPos other = pos.relative(direction);
            if (!(level.getBlockEntity(other) instanceof FormBlockEntity partner)
                    || partner.composition().empty()) {
                continue;
            }
            double temperature = Math.max(entity.temperature(), partner.temperature());
            double pressure = FieldManager.state(level).gasPressureAt(
                    other.getX() + 0.5, other.getY() + 0.5, other.getZ() + 0.5);
            FormBlockEntity catalyst = catalystBlockAt(level, pos, table, entity, other);
            Candidate candidate = find(table, entity.composition(), partner.composition(),
                    environment(level, pos, table, entity, partner.composition(),
                            temperature, pressure),
                    catalyst == null ? null : catalyst.composition()).orElse(null);
            if (candidate == null) {
                continue;
            }
            CompositionData product = productFor(table, entity, candidate).orElse(null);
            if (product == null) {
                continue;
            }
            boolean reverse = !candidate.channel().spontaneous()
                    && !entity.reverseComposition().empty();
            double required = partnerMoles(candidate.channel(), partner.composition());
            if (!reverse && Math.abs(required - FormKineticsRules.Holder.get().reactionMoles()) > 1.0e-9) {
                continue;
            }
            if (!advanceProgress(entity, candidate.channel(),
                    porosityAt(level, pos, table, entity), catalyst)) {
                return true;
            }
            HeatLedger.Report before = HeatLedger.report(level);
            if (reverse) {
                if (!releasePartner(level, pos, table, partner.composition(), Phase.SOLID,
                        required, temperature, FormKineticsRules.Holder.get().diffusionGradientBudget()).released()) {
                    return false;
                }
                applyComposition(level, table, entity, product, candidate.channel());
                return true;
            }
            level.setBlock(other, Blocks.AIR.defaultBlockState(), 3);
            HeatLedger.balanceSensible(level, before);
            applyComposition(level, table, entity, product, candidate.channel());
            return true;
        }
        return false;
    }

    private static boolean reactLiquidNeighbour(ServerLevel level, BlockPos pos, ElementTable table,
                                                FormBlockEntity entity) {
        ContentField field = ContentField.get(level);
        int budget = Math.max(0, FormKineticsRules.Holder.get().reactionBudget());
        int checked = 0;
        for (Direction direction : Direction.values()) {
            if (checked++ >= budget) {
                break;
            }
            BlockPos other = pos.relative(direction);
            if (level.getBlockEntity(other) instanceof FormBlockEntity) {
                continue;
            }
            ContentCell cell = field.cell(other);
            if (cell.empty()) {
                continue;
            }
            CompositionData partner = dominantSpecies(cell);
            if (partner == null || partner.empty()) {
                continue;
            }
            double temperature = Math.max(entity.temperature(), cell.temperature());
            double pressure = FieldManager.state(level).gasPressureAt(
                    other.getX() + 0.5, other.getY() + 0.5, other.getZ() + 0.5);
            FormBlockEntity catalyst = catalystBlockAt(level, pos, table, entity, other);
            Candidate candidate = find(table, entity.composition(), partner,
                    environment(level, pos, table, entity, partner, temperature, pressure),
                    catalyst == null ? null : catalyst.composition()).orElse(null);
            if (candidate == null) {
                continue;
            }
            CompositionData product = productFor(table, entity, candidate).orElse(null);
            if (product == null) {
                continue;
            }
            boolean reverse = !candidate.channel().spontaneous()
                    && !entity.reverseComposition().empty();
            double required = partnerMoles(candidate.channel(), partner);
            if (!reverse && cell.moles().get(partner) + 1.0e-9 < required) {
                continue;
            }
            if (!advanceProgress(entity, candidate.channel(),
                    porosityAt(level, pos, table, entity), catalyst)) {
                return true;
            }
            double amount = cell.moles().getOrDefault(partner, 0.0);
            HeatLedger.Report before = HeatLedger.report(level);
            if (reverse) {
                if (!releasePartner(level, pos, table, partner, Phase.LIQUID,
                        required, temperature, FormKineticsRules.Holder.get().diffusionGradientBudget()).released()) {
                    return false;
                }
                applyComposition(level, table, entity, product, candidate.channel());
                return true;
            }
            double volume = cell.volume() * LiquidLayers.volumeShare(table, cell, partner);
            field.put(other, cell.removeFraction(Map.of(partner, required),
                    volume * Math.min(1.0, required / amount)));
            HeatLedger.balanceSensible(level, before);
            applyComposition(level, table, entity, product, candidate.channel());
            return true;
        }
        return false;
    }

    private static CompositionData dominantSpecies(ContentCell cell) {
        CompositionData best = null;
        double most = -1.0;
        for (Map.Entry<CompositionData, Double> entry : cell.moles().entrySet()) {
            CompositionData species = entry.getKey();
            if (species == null || species.empty() || entry.getValue() <= 0.0) {
                continue;
            }
            if (best == null || entry.getValue() > most + 1.0e-12
                    || (Math.abs(entry.getValue() - most) <= 1.0e-12
                    && species.canonicalKey().compareTo(best.canonicalKey()) < 0)) {
                best = species;
                most = entry.getValue();
            }
        }
        return best;
    }

    public static void applyComposition(ServerLevel level, ElementTable table,
                                        FormBlockEntity entity, CompositionData product,
                                        ReactionChannel channel) {
        double delta = -channel.deltaG() * FormKineticsRules.Holder.get().reactionHeatScale();
        double capacity = FormHeat.capacity(table, entity);
        if (capacity > 1.0e-9 && Math.abs(delta) > 1.0e-9) {
            FormHeat.exchange(level, table, entity, entity.temperature()
                    + delta / capacity);
        }
        double before = FormHeat.capacity(table, entity) * entity.temperature();
        CompositionData previous = entity.composition();
        entity.applyReaction(product, previous, channel.spontaneous() ? 1 : -1);
        double after = FormHeat.capacity(table, entity) * entity.temperature();
        HeatLedger.addEnvironment(level, before - after);
    }

    private static int atoms(List<ElementCount> counts) {
        int total = 0;
        for (ElementCount count : counts) {
            total += count.count();
        }
        return total;
    }

    private static boolean sameCounts(List<ElementCount> first, List<ElementCount> second) {
        if (first.size() != second.size()) {
            return false;
        }
        for (ElementCount count : first) {
            boolean found = false;
            for (ElementCount other : second) {
                if (other.elementIndex() == count.elementIndex()
                        && other.variantId() == count.variantId()
                        && other.count() == count.count()) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }
}
