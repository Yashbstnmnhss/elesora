package com.agsl.elesora;

import java.util.List;

import org.slf4j.Logger;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.logging.LogUtils;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import com.agsl.elesora.compound.Compound;
import com.agsl.elesora.compound.CompoundGenerator;
import com.agsl.elesora.compound.CompoundHolder;
import com.agsl.elesora.binding.Binding;
import com.agsl.elesora.binding.BindingRules;
import com.agsl.elesora.binding.BindingRulesHolder;
import com.agsl.elesora.binding.BindingSolver;
import com.agsl.elesora.container.Ambient;
import com.agsl.elesora.container.AmbientSampler;
import com.agsl.elesora.container.Enclosure;
import com.agsl.elesora.container.EnclosureScanner;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.container.FieldState;
import com.agsl.elesora.container.SolventModel;
import com.agsl.elesora.registration.ModItems;
import com.agsl.elesora.element.Element;
import com.agsl.elesora.element.ElementTable;
import com.agsl.elesora.element.ElementTableGenerator;
import com.agsl.elesora.element.WorldTableFactory;
import com.agsl.elesora.element.ElementTableHolder;
import com.agsl.elesora.element.ElementTableSavedData;
import com.agsl.elesora.element.ElesoraRules;
import com.agsl.elesora.element.RulesReloadListener;
import com.agsl.elesora.thermo.FreeEnergy;
import com.agsl.elesora.thermo.PhaseResolver;
import com.agsl.elesora.thermo.ThermoHolder;
import com.agsl.elesora.reaction.ReactionContext;
import com.agsl.elesora.reaction.ReactionEngine;
import com.agsl.elesora.text.FormulaText;

@Mod(Elesora.MODID)
public class Elesora {
    public static final String MODID = "elesora";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Elesora(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(net.neoforged.fml.config.ModConfig.Type.COMMON, Config.SPEC);
        ModItems.register(modEventBus);
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(RulesReloadListener.INSTANCE));
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> registerCommands(event.getDispatcher()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> FieldManager.tick(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> FieldManager.clear());
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> {
            FieldManager.applyConfig();
            ServerLevel level = event.getServer().getLevel(Level.OVERWORLD);
            if (level != null) {
                ElementTable generated = WorldTableFactory.generateHealthy(level.getSeed(),
                        ElesoraRules.law(), ElesoraRules.names(), ThermoHolder.get());
                ElementTable table = ElementTableSavedData.getOrCreate(level, generated).table();
                ElementTableHolder.set(table);
                com.agsl.elesora.compound.CompoundLibrary.clear();
                CompoundHolder.set(List.of());
                long coverageStart = System.nanoTime();
                int totalItems = 0;
                int boundItems = 0;
                for (ResourceLocation id : net.minecraft.core.registries.BuiltInRegistries.ITEM.keySet()) {
                    totalItems++;
                    if (!BindingSolver.resolve(id).opaque()) {
                        boundItems++;
                    }
                }
                long coverageMillis = (System.nanoTime() - coverageStart) / 1_000_000L;
                LOGGER.info("binding coverage: {}/{} items ({}%) in {}ms",
                        boundItems, totalItems, totalItems == 0 ? 0 : boundItems * 100 / totalItems,
                        coverageMillis);
                LOGGER.info("Elesora element table generated: {} elements, {} compounds",
                        table.elements().size(), CompoundHolder.get().size());
            }
        });
    }

    private static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("elesora")
                .then(Commands.literal("table")
                        .executes(context -> printTable(context.getSource(), ElementTableHolder.get()))
                        .then(Commands.argument("seed", LongArgumentType.longArg())
                                .executes(context -> {
                                    long seed = LongArgumentType.getLong(context, "seed");
                                    ElementTable preview = ElementTableGenerator.generate(seed, ElesoraRules.law(), ElesoraRules.names());
                                    return printTable(context.getSource(), preview);
                                })))
                .then(Commands.literal("compounds")
                        .executes(context -> printCompounds(context.getSource(), ElementTableHolder.get()))
                        .then(Commands.argument("seed", LongArgumentType.longArg())
                                .executes(context -> {
                                    long seed = LongArgumentType.getLong(context, "seed");
                                    ElementTable preview = ElementTableGenerator.generate(seed, ElesoraRules.law(), ElesoraRules.names());
                                    return printCompounds(context.getSource(), preview);
                                })))
                .then(Commands.literal("thermo")
                        .executes(context -> printThermo(context.getSource(), ElementTableHolder.get()))
                        .then(Commands.argument("seed", LongArgumentType.longArg())
                                .executes(context -> {
                                    long seed = LongArgumentType.getLong(context, "seed");
                                    ElementTable preview = ElementTableGenerator.generate(seed, ElesoraRules.law(), ElesoraRules.names());
                                    return printThermo(context.getSource(), preview);
                                })))
                .then(Commands.literal("ambient")
                        .executes(context -> {
                            ServerLevel level = context.getSource().getLevel();
                            BlockPos pos = BlockPos.containing(context.getSource().getPosition());
                            Ambient ambient = AmbientSampler.sample(level, pos);
                            SolventModel solvent = SolventModel.of(ElementTableHolder.get());
                            context.getSource().sendSuccess(() -> Component.literal(
                                    "ambient T=" + ambient.temperature() + "K P=" + ambient.pressure()
                                            + " humidity=" + ambient.humidity()
                                            + " atm=" + ambient.atmosphere()
                                            + " light=" + ambient.light()), false);
                            context.getSource().sendSuccess(() -> Component.literal(
                                    "solvent " + solvent.solvent().formula()
                                            + " melt=" + solvent.meltingPoint() + "K boil=" + solvent.boilingPoint()
                                            + "K activity=" + solvent.activity(ambient.temperature())), false);
                            return 1;
                        }))
                .then(Commands.literal("enclosure")
                        .executes(context -> {
                            ServerLevel level = context.getSource().getLevel();
                            BlockPos pos = BlockPos.containing(context.getSource().getPosition());
                            Enclosure enclosure = EnclosureScanner.scan(
                                    candidate -> !level.getBlockState(candidate).isAir()
                                            && level.getBlockState(candidate).isSolidRender(level, candidate),
                                    pos, Enclosure.MAX_REACTOR_VOLUME, 12);
                            context.getSource().sendSuccess(() -> Component.literal(
                                    "enclosure sealed=" + enclosure.sealed()
                                            + " volume=" + enclosure.volume()
                                            + " size=" + enclosure.width() + "x" + enclosure.height() + "x" + enclosure.depth()
                                            + " reactorSuitable=" + enclosure.suitableAsReactor()), false);
                            if (!enclosure.sealed()) {
                                context.getSource().sendSuccess(() -> Component.literal(
                                        "leaks>0: not a closed system (open to ambient)"), false);
                            }
                            return 1;
                        }))
                .then(Commands.literal("field")
                        .executes(context -> {
                            ServerLevel level = context.getSource().getLevel();
                            BlockPos pos = BlockPos.containing(context.getSource().getPosition());
                            FieldState field = FieldManager.state(level);
                            double x = pos.getX() + 0.5;
                            double y = pos.getY() + 0.5;
                            double z = pos.getZ() + 0.5;
                            context.getSource().sendSuccess(() -> Component.literal(
                                    "field T=" + field.temperatureAt(x, y, z)
                                            + "K ambient=" + field.ambientTemperature()
                                            + "K sources=" + field.sourceCount()
                                            + " gas=" + field.gasAmountAt(x, y, z, 4.0)
                                            + " particles=" + field.particleCount()), false);
                            return 1;
                        }))
                .then(Commands.literal("binding")
                        .then(Commands.literal("stats")
                                .executes(context -> {
                                    long start = System.nanoTime();
                                    int total = 0;
                                    int bound = 0;
                                    for (ResourceLocation id : net.minecraft.core.registries.BuiltInRegistries.ITEM.keySet()) {
                                        total++;
                                        if (!BindingSolver.resolve(id).opaque()) {
                                            bound++;
                                        }
                                    }
                                    long millis = (System.nanoTime() - start) / 1_000_000L;
                                    int finalBound = bound;
                                    int finalTotal = total;
                                    context.getSource().sendSuccess(() -> Component.literal(
                                            "binding coverage: " + finalBound + "/" + finalTotal
                                                    + " items (" + (finalTotal == 0 ? 0
                                                    : finalBound * 100 / finalTotal) + "%) in "
                                                    + millis + "ms"), false);
                                    return 1;
                                }))
                        .then(Commands.argument("id", ResourceLocationArgument.id())
                                .executes(context -> {
                                    ResourceLocation id = ResourceLocationArgument.getId(context, "id");
                                    if (!BindingSolver.known(id)) {
                                        context.getSource().sendFailure(Component.literal(
                                                "unknown id: " + id));
                                        return 0;
                                    }
                                    Binding binding = BindingSolver.resolve(id);
                                    BindingRules rules = BindingRulesHolder.get();
                                    context.getSource().sendSuccess(() -> Component.literal(
                                            "binding " + binding.target() + " family=" + binding.family()
                                                    + " formula=" + binding.formula()
                                                    + " mass=" + binding.mass()
                                                    + " opaque=" + binding.opaque()
                                                    + (binding.opaque() ? " (no matching projection)" : "")), false);
                                    for (String projection : binding.projections()) {
                                        context.getSource().sendSuccess(
                                                () -> Component.literal("  matched " + projection), false);
                                    }
                                    context.getSource().sendSuccess(() -> Component.literal(
                                            "rules: projections=" + rules.projections().size()
                                                    + " anchors=" + rules.anchors().size()
                                                    + " observables=" + rules.observables().weights().size()
                                                    + " errors=" + rules.validate().size()), false);
                                    return 1;
                                })))
                .then(Commands.literal("react")
                        .executes(context -> printReactions(context.getSource(), ElementTableHolder.get()))
                        .then(Commands.argument("seed", LongArgumentType.longArg())
                                .executes(context -> {
                                    long seed = LongArgumentType.getLong(context, "seed");
                                    ElementTable preview = ElementTableGenerator.generate(seed, ElesoraRules.law(), ElesoraRules.names());
                                    return printReactions(context.getSource(), preview);
                                }))));
    }

    private static int printTable(CommandSourceStack source, ElementTable table) {
        if (table == null) {
            source.sendFailure(Component.literal("Element table is not available"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Elesora elements: " + table.elements().size()), false);
        for (int p = 1; p <= table.periods(); p++) {
            StringBuilder builder = new StringBuilder("P").append(p).append(": ");
            for (Element element : table.period(p)) {
                builder.append(element.symbol()).append(" ")
                        .append(element.key())
                        .append(" v").append(element.valence())
                        .append(" A").append(element.affinity())
                        .append(" C").append(element.cohesion())
                        .append(" R").append(element.reactivity())
                        .append(" E").append(element.energy())
                        .append(element.anomalous() ? " *" : "")
                        .append("  ");
            }
            source.sendSuccess(() -> Component.literal(builder.toString()), false);
        }
        return 1;
    }

    private static int printCompounds(CommandSourceStack source, ElementTable table) {
        if (table == null) {
            source.sendFailure(Component.literal("Element table is not available"));
            return 0;
        }
        List<Compound> compounds = CompoundGenerator.sample(table, 40);
        source.sendSuccess(() -> Component.literal("Elesora compounds (sample): " + compounds.size()), false);
        int limit = compounds.size();
        for (int i = 0; i < limit; i++) {
            Compound compound = compounds.get(i);
            source.sendSuccess(() -> Component.literal(FormulaText.of(table, compound).getString()
                    + " [" + compound.graph().size() + "a/" + compound.graph().bonds().size() + "b]"
                    + " P" + compound.polarity()
                    + " C" + compound.cohesion()
                    + " E" + compound.energy()
                    + " M" + compound.mass()), false);
        }
        if (compounds.size() > limit) {
            int remaining = compounds.size() - limit;
            source.sendSuccess(() -> Component.literal("... and " + remaining + " more"), false);
        }
        return 1;
    }

    private static int printThermo(CommandSourceStack source, ElementTable table) {
        if (table == null) {
            source.sendFailure(Component.literal("Element table is not available"));
            return 0;
        }
        var rules = ThermoHolder.get();
        List<Compound> compounds = CompoundGenerator.sample(table, 20);
        source.sendSuccess(() -> Component.literal("Thermo at T0=" + rules.standardTemperature() + " K"), false);
        int limit = compounds.size();
        for (int i = 0; i < limit; i++) {
            Compound compound = compounds.get(i);
            var phase = PhaseResolver.resolve(compound, rules.standardTemperature(), rules.standardPressure(), rules);
            double g = FreeEnergy.gibbs(compound, phase, rules.standardTemperature(), rules);
            source.sendSuccess(() -> Component.literal(FormulaText.of(table, compound).getString() + " " + phase
                    + " G=" + g + " H=" + FreeEnergy.enthalpy(compound, phase, rules)
                    + " S=" + FreeEnergy.entropy(compound, phase, rules)), false);
        }
        return 1;
    }

    private static int printReactions(CommandSourceStack source, ElementTable table) {
        if (table == null) {
            source.sendFailure(Component.literal("Element table is not available"));
            return 0;
        }
        var thermo = ThermoHolder.get();
        List<Compound> compounds = CompoundGenerator.sample(table, 8);
        int limit = Math.min(4, compounds.size() - 1);
        for (int i = 0; i < limit; i++) {
            Compound a = compounds.get(i);
            Compound b = compounds.get(i + 1);
            ReactionContext context = new ReactionContext(table, a, b,
                    thermo.standardTemperature(), thermo.standardPressure());
            var channels = ReactionEngine.evaluate(context);
            source.sendSuccess(() -> Component.literal(a.formula() + " + " + b.formula()
                    + " -> " + channels.size() + " channels"), false);
            for (var channel : channels) {
                String equation = formatStoich(channel.reactants()) + " -> " + formatStoich(channel.products());
                StringBuilder steps = new StringBuilder();
                for (var step : channel.steps()) {
                    if (!steps.isEmpty()) {
                        steps.append(" + ");
                    }
                    steps.append(step.kind()).append('(').append(step.activationEnergy()).append(')');
                }
                source.sendSuccess(() -> Component.literal("  " + channel.kind() + " | " + equation
                        + " dG=" + channel.deltaG() + " Ea=" + channel.activationEnergy()
                        + " steps=" + steps + " K=" + channel.equilibrium()
                        + " rate=" + channel.rate()
                        + (channel.spontaneous() ? " SPONTANEOUS" : "")), false);
            }
        }
        return 1;
    }

    private static String formatStoich(List<com.agsl.elesora.reaction.StoichEntry> entries) {
        StringBuilder builder = new StringBuilder();
        for (com.agsl.elesora.reaction.StoichEntry entry : entries) {
            if (!builder.isEmpty()) {
                builder.append(" + ");
            }
            if (entry.coefficient() > 1) {
                builder.append(entry.coefficient()).append(" ");
            }
            builder.append(entry.formula());
        }
        return builder.toString();
    }
}
