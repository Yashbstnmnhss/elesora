package com.agsl.elesora;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.logging.LogUtils;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import com.agsl.elesora.compound.Compound;
import com.agsl.elesora.compound.CompoundGenerator;
import com.agsl.elesora.compound.CompoundHolder;
import com.agsl.elesora.compound.CompoundLibrary;
import com.agsl.elesora.binding.BiologyRules;
import com.agsl.elesora.binding.BiologyRulesHolder;
import com.agsl.elesora.binding.Bundle;
import com.agsl.elesora.binding.BundleHolder;
import com.agsl.elesora.binding.BundleMerge;
import com.agsl.elesora.binding.BindingDetailHolder;
import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.FeatureRangesHolder;
import com.agsl.elesora.binding.LootSourceHolder;
import com.agsl.elesora.binding.MaterialKey;
import com.agsl.elesora.binding.NicheHolder;
import com.agsl.elesora.binding.NicheSpec;
import com.agsl.elesora.compound.ElementCount;
import com.agsl.elesora.binding.ObjectRulesHolder;
import com.agsl.elesora.binding.ProfileHolder;
import com.agsl.elesora.binding.RecipeRelations;
import com.agsl.elesora.binding.VolumeModel;
import com.agsl.elesora.binding.RecipeJsonHolder;
import com.agsl.elesora.binding.Binding;
import com.agsl.elesora.binding.BindingRules;
import com.agsl.elesora.binding.BindingRulesHolder;
import com.agsl.elesora.binding.BindingSolver;
import com.agsl.elesora.binding.FamilyGraphHolder;
import com.agsl.elesora.binding.FamilyUnion;
import com.agsl.elesora.binding.MassFactorHolder;
import com.agsl.elesora.binding.MassFactors;
import com.agsl.elesora.binding.MassRulesHolder;
import com.agsl.elesora.binding.ProjectionSpec;
import com.agsl.elesora.binding.RecipeIndexHolder;
import com.agsl.elesora.container.Ambient;
import com.agsl.elesora.container.AmbientSampler;
import com.agsl.elesora.field.FieldCells;
import com.agsl.elesora.field.FieldDebugNetworking;
import com.agsl.elesora.field.FieldDebugPayload;
import com.agsl.elesora.container.PhaseEnvelope;
import com.agsl.elesora.container.PhaseEnvelopeHolder;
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
import com.agsl.elesora.thermo.Phase;
import com.agsl.elesora.thermo.PhaseResolver;
import com.agsl.elesora.thermo.ThermoHolder;
import com.agsl.elesora.reaction.ReactionContext;
import com.agsl.elesora.reaction.StoichEntry;
import com.agsl.elesora.reaction.ReactionEngine;
import com.agsl.elesora.text.FormulaText;

@Mod(Elesora.MODID)
public class Elesora {
    public static final String MODID = "elesora";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Elesora(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        ModItems.register(modEventBus);
        modEventBus.addListener(FieldDebugNetworking::register);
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
                LootSourceHolder.expandTags();
                updatePhaseEnvelope(event.getServer());
                CompoundLibrary.clear();
                CompoundHolder.set(List.of());
                buildRecipeFamilies(event.getServer());
                BindingSolver.resetSources();
                FeatureRangesHolder.set(BindingSolver.computeFeatureRanges());
                calibrateDetail();
                BindingSolver.resetSources();
                warmBindings();
                CompositionSolver.ContinuityReport continuity = CompositionSolver.refine(table);
                CompositionSolver.invalidate();
                LOGGER.info("binding continuity: kNN {} -> {} (random {}), ratio {} -> {}, distinct {} -> {}, targets {} {}",
                        round4(continuity.knnBefore()), round4(continuity.knnAfter()),
                        round4(continuity.randomMean()),
                        round4(continuity.ratioBefore()), round4(continuity.ratioAfter()),
                        continuity.distinctBefore(), continuity.distinctAfter(),
                        continuity.distinctTargets(), continuity.formulas());
                LOGGER.info("binding targets: {}", continuity.targetSpread());
                LOGGER.info("binding lattice: {}", CompositionSolver.latticeStats(table));
                reportNiches(table);
                logRelations(event.getServer());
                logVolumes();
                CompositionSolver.invalidate();
                long coverageStart = System.nanoTime();
                int totalItems = 0;
                int boundItems = 0;
                int ignoredItems = 0;
                List<String> ignoredSamples = new ArrayList<>();
                List<String> samples = new ArrayList<>();
                List<String> blockSamples = new ArrayList<>();
                int mixture = 0;
                int orphan = 0;
                int ingredientOnly = 0;
                int phaseViolations = 0;
                Map<String, Integer> familyCounts = new HashMap<>();
                Map<String, String> familyFormulas = new HashMap<>();
                List<String> phaseSamples = new ArrayList<>();
                List<String> mixtureSamples = new ArrayList<>();
                List<String> orphanSamples = new ArrayList<>();
                List<String> ingredientSamples = new ArrayList<>();
                for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
                    if (BindingSolver.ignored(id)) {                        ignoredItems++;
                        if (ignoredSamples.size() < 8) {
                            ignoredSamples.add(id.getPath());
                        }
                        continue;
                    }
                    totalItems++;
                    Binding binding = BindingSolver.resolve(id);
                    Phase expected = BindingSolver.observedPhase(id);
                    if (expected != null && binding.phase() != expected) {
                        phaseViolations++;
                        if (phaseSamples.size() < 6) {
                            phaseSamples.add(id.getPath() + ":" + binding.phase() + "!=" + expected);
                        }
                    }
                    if (!binding.opaque()) {
                        boundItems++;
                        familyCounts.merge(binding.family(), 1, Integer::sum);
                        if (expected == Phase.SOLID && blockSamples.size() < 3) {
                            blockSamples.add(id.getPath() + " " + binding.formula()
                                    + " " + binding.phase() + " m=" + binding.mass());
                        }
                        if (samples.size() < 3) {
                            samples.add(binding.target() + " [" + binding.family() + "] "
                                    + binding.formula() + " m=" + binding.mass());
                        }
                    } else if (RecipeIndexHolder.isOutput(id)) {
                        mixture++;
                        if (mixtureSamples.size() < 6) {
                            mixtureSamples.add(id.getPath());
                        }
                    } else if (RecipeIndexHolder.isInput(id)) {
                        ingredientOnly++;
                        if (ingredientSamples.size() < 6) {
                            ingredientSamples.add(id.getPath());
                        }
                    } else {
                        orphan++;
                        if (orphanSamples.size() < 6) {
                            orphanSamples.add(id.getPath());
                        }
                    }
                }
                long coverageMillis = (System.nanoTime() - coverageStart) / 1_000_000L;
                LOGGER.info("binding coverage: {}/{} items ({}%) in {}ms, ignored {} (tagBound={}), loot {}",
                        boundItems, totalItems, totalItems == 0 ? 0 : boundItems * 100 / totalItems,
                        coverageMillis, ignoredItems, BindingSolver.ignoreTagBound(),
                        LootSourceHolder.worldItemCount());
                LOGGER.info("binding samples: {}", samples);
                LOGGER.info("binding blocks: {}", blockSamples);
                LOGGER.info("binding opaque: mixture={} ingredientOnly={} orphan={}",
                        mixture, ingredientOnly, orphan);
                LOGGER.info("  mixture e.g. {}", mixtureSamples);
                LOGGER.info("  ingredientOnly e.g. {}", ingredientSamples);
                LOGGER.info("  orphan e.g. {}", orphanSamples);
                LOGGER.info("  ignored e.g. {}", ignoredSamples);
                LOGGER.info("binding phase: violations={} relaxed={}",
                        phaseViolations, CompositionSolver.phaseRelaxed());
                LOGGER.info("binding sources: {}", BindingSolver.sources());
                List<String> topFamilies = familyCounts.entrySet().stream()
                        .sorted((a, b) -> b.getValue() - a.getValue())
                        .limit(10)
                        .map(entry -> entry.getKey() + "=" + entry.getValue())
                        .toList();
                LOGGER.info("binding families: {} distinct, top {}", familyCounts.size(), topFamilies);
                List<String> lineage = familyCounts.entrySet().stream()
                        .filter(entry -> familyFormulas.containsKey(entry.getKey()))
                        .sorted((a, b) -> b.getValue() - a.getValue())
                        .limit(6)
                        .map(entry -> entry.getKey() + "=" + familyFormulas.get(entry.getKey())
                                + "(" + entry.getValue() + ")")
                        .toList();
                LOGGER.info("binding lineage: {}", lineage);                if (!phaseSamples.isEmpty()) {
                    LOGGER.info("  phase e.g. {}", phaseSamples);
                }
                LOGGER.info("Elesora element table generated: {} elements, {} compounds",
                        table.elements().size(), CompoundHolder.get().size());
            }
        });
    }

    private static void calibrateDetail() {
        int levels = Config.BINDING_DETAIL.get();
        int target = Config.BINDING_MATERIAL_TARGET.get();
        int tolerance = Config.BINDING_TARGET_TOLERANCE.get();
        BindingDetailHolder.set(levels);
        if (target <= 0) {
            LOGGER.info("binding detail: {} levels (target auto)", levels);
            return;
        }
        for (int attempt = 0; attempt < 4; attempt++) {
            CompositionSolver.clear();
            BindingSolver.resetSources();
            warmBindings();
            int materials = CompositionSolver.solvedCompositions().size();
            int deviation = Math.abs(materials - target) * 100 / Math.max(1, target);
            LOGGER.info("binding detail: levels={} materials={} target={} deviation={}%",
                    levels, materials, target, deviation);
            if (deviation <= tolerance || levels <= 1 || levels >= 64) {
                break;
            }
            double ratio = (double) target / Math.max(1, materials);
            int next = (int) Math.round(levels * Math.pow(ratio, 0.5));
            next = Math.max(1, Math.min(64, next));
            if (next == levels) {
                break;
            }
            levels = next;
            BindingDetailHolder.set(levels);
        }
        CompositionSolver.clear();
        BindingSolver.resetSources();
    }

    private static void warmBindings() {
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            if (!BindingSolver.ignored(id)) {
                BindingSolver.resolve(id);
            }
        }
    }

    private static double round4(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }

    private static void updatePhaseEnvelope(MinecraftServer server) {
        double minBase = Double.MAX_VALUE;
        double maxBase = -Double.MAX_VALUE;
        for (var entry : server.registryAccess().registryOrThrow(Registries.BIOME).entrySet()) {
            double temperature = entry.getValue().getBaseTemperature();
            minBase = Math.min(minBase, temperature);
            maxBase = Math.max(maxBase, temperature);
        }
        if (minBase > maxBase) {
            PhaseEnvelopeHolder.set(PhaseEnvelope.DEFAULT);
            return;
        }
        double min = AmbientSampler.temperatureFor(minBase, true, true);
        double max = AmbientSampler.temperatureFor(maxBase, false, false) + 5.0;
        PhaseEnvelopeHolder.set(new PhaseEnvelope(min, max));
        LOGGER.info("phase envelope: {}K .. {}K", Math.round(min), Math.round(max));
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
                        })
                        .then(Commands.literal("debug")
                                .executes(context -> sendFieldDebug(context.getSource(),
                                        Config.FIELD_DEBUG_RADIUS.get()))
                                .then(Commands.argument("radius",
                                                IntegerArgumentType.integer(1, 24))
                                        .executes(context -> sendFieldDebug(context.getSource(),
                                                IntegerArgumentType.getInteger(context, "radius"))))))
                .then(Commands.literal("binding")
                        .then(Commands.literal("stats")
                                .executes(context -> {
                                    long start = System.nanoTime();
                                    int total = 0;
                                    int bound = 0;
                                    int ignored = 0;
                                    for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
                                        if (BindingSolver.ignored(id)) {
                                            ignored++;
                                            continue;
                                        }
                                        total++;
                                        if (!BindingSolver.resolve(id).opaque()) {
                                            bound++;
                                        }
                                    }
                                    long millis = (System.nanoTime() - start) / 1_000_000L;
                                    int finalBound = bound;
                                    int finalTotal = total;
                                    int finalIgnored = ignored;
                                    context.getSource().sendSuccess(() -> Component.literal(
                                            "binding coverage: " + finalBound + "/" + finalTotal
                                                    + " items (" + (finalTotal == 0 ? 0
                                                    : finalBound * 100 / finalTotal) + "%) in "
                                                    + millis + "ms, ignored " + finalIgnored
                                                    + ", phaseRelaxed " + CompositionSolver.phaseRelaxed()), false);
                                    return 1;
                                }))
                        .then(Commands.literal("hand")
                                .executes(context -> {
                                    var player = context.getSource().getPlayer();
                                    if (player == null) {
                                        context.getSource().sendFailure(Component.literal(
                                                "no player"));
                                        return 0;
                                    }
                                    var stack = player.getMainHandItem();
                                    if (stack.isEmpty()) {
                                        context.getSource().sendFailure(Component.literal(
                                                "empty hand"));
                                        return 0;
                                    }
                                    reportBinding(context.getSource(),
                                            BuiltInRegistries.ITEM.getKey(stack.getItem()));
                                    return 1;
                                }))
                        .then(Commands.literal("ignored")
                                .executes(context -> {
                                    List<String> parts = new ArrayList<>();
                                    for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
                                        String reason = BindingSolver.ignoredReason(id);
                                        if (!reason.isEmpty()) {
                                            parts.add(id.getPath() + "(" + reason + ")");
                                        }
                                    }
                                    context.getSource().sendSuccess(() -> Component.literal(
                                            "ignored " + parts.size() + ": " + String.join(", ", parts)),
                                            false);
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
                                    reportBinding(context.getSource(), id);
                                    BindingRules rules = BindingRulesHolder.get();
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

    public static void buildRecipeFamilies(MinecraftServer server) {
        FamilyUnion union = new FamilyUnion();
        List<MassFactors.Edge> edges = new ArrayList<>();
        for (ProjectionSpec projection : BindingRulesHolder.get().projections()) {
            if (!projection.type().endsWith("_tag")) {
                continue;
            }
            TagKey<Item> key = TagKey.create(Registries.ITEM, ResourceLocation.parse(projection.tagId()));
            BuiltInRegistries.ITEM.getTag(key).ifPresent(set -> {
                ResourceLocation first = null;
                for (var holder : set) {
                    ResourceLocation id = BuiltInRegistries.ITEM.getKey(holder.value());
                    if (first == null) {
                        first = id;
                    } else {
                        union.union(first, id);
                    }
                }
            });
        }
        var recipes = server.getRecipeManager().getRecipes();
        Set<ResourceLocation> recipeOutputs = new HashSet<>();
        Set<ResourceLocation> recipeInputs = new HashSet<>();
        Map<String, Integer> emptyResults = new HashMap<>();
        boolean changed = true;
        int passes = 0;
        while (changed && passes++ < 8) {
            changed = false;
            for (var holder : recipes) {
                var recipe = holder.value();
                var ingredients = recipe.getIngredients();
                if (ingredients.isEmpty()) {
                    continue;
                }
                ItemStack result = resultOf(recipe, server.registryAccess());
                if (result.isEmpty()) {
                    continue;
                }
                ResourceLocation outId = BuiltInRegistries.ITEM.getKey(result.getItem());
                recipeOutputs.add(outId);
                for (var ingredient : ingredients) {
                    for (var stack : ingredient.getItems()) {
                        recipeInputs.add(BuiltInRegistries.ITEM.getKey(stack.getItem()));
                    }
                }
                ResourceLocation shared = null;
                boolean singleFamily = true;
                for (var ingredient : ingredients) {
                    var stacks = ingredient.getItems();
                    if (stacks.length == 0) {
                        singleFamily = false;
                        break;
                    }
                    for (var stack : stacks) {
                        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
                        ResourceLocation root = union.find(id);
                        if (shared == null) {
                            shared = root;
                        } else if (!shared.equals(root)) {
                            singleFamily = false;
                            break;
                        }
                    }
                    if (!singleFamily) {
                        break;
                    }
                }
                if (singleFamily && shared != null && !union.find(outId).equals(shared)) {
                    union.union(outId, shared);
                    changed = true;
                }
                if (singleFamily && shared != null) {
                    List<ResourceLocation> inputIds = new ArrayList<>();
                    for (var ingredient : ingredients) {
                        var stacks = ingredient.getItems();
                        if (stacks.length > 0) {
                            inputIds.add(BuiltInRegistries.ITEM.getKey(stacks[0].getItem()));
                        }
                    }
                    ResourceLocation typeId = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
                    double retention = typeId == null ? 1.0 : MassRulesHolder.get().retentionOf(typeId);
                    edges.add(new MassFactors.Edge(outId, result.getCount(), inputIds, retention));
                }
            }
        }
        FamilyGraphHolder.set(groupRoots(union));
        MassFactorHolder.set(propagateMassFactors(edges));
        recipeOutputs.addAll(RecipeJsonHolder.outputs());
        recipeInputs.addAll(RecipeJsonHolder.inputs());
        RecipeIndexHolder.set(Set.copyOf(recipeOutputs), Set.copyOf(recipeInputs));
        BundleHolder.set(buildBundles(server));
        LOGGER.info("recipe families: {} items in {} groups, {} mass edges, json {} outputs / {} recipes",
                union.memberCount(), union.groups().size(), edges.size(),
                RecipeJsonHolder.outputs().size(), RecipeJsonHolder.recipes().size());
        if (!emptyResults.isEmpty()) {
            LOGGER.info("empty recipe results: {}", emptyResults);
        }
    }

    private static Map<ResourceLocation, Double> propagateMassFactors(List<MassFactors.Edge> edges) {
        Map<ResourceLocation, Double> anchors = new HashMap<>();
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            if (BindingSolver.projectionFamilyOf(id) != null) {
                anchors.put(id, 1.0);
            }
        }
        return MassFactors.propagate(anchors, edges, 8);
    }

    private static Map<ResourceLocation, Bundle> buildBundles(MinecraftServer server) {
        Map<ResourceLocation, Bundle> bundles = new HashMap<>();
        Map<String, Map<String, Double>> profiles = new HashMap<>();
        seedDeclaredBundles(bundles);
        seedLootBundles(bundles, profiles);
        seedMaterialBundles(bundles, profiles);
        var recipes = server.getRecipeManager().getRecipes();
        for (int round = 0; round < 6; round++) {
            boolean changed = propagateItemRecipes(recipes, bundles, server.registryAccess());
            changed |= propagateJsonRecipes(bundles);
            if (changed) {
                continue;
            }
            boolean seeded = seedBlockBundles(bundles, profiles) > 0;
            seeded |= seedLootBundlesAsIs(bundles, profiles) > 0;
            seeded |= seedInputBundlesAsIs(bundles, profiles) > 0;
            if (!seeded) {
                break;
            }
        }
        int stranded = seedBlockBundles(bundles, profiles)
                + seedLootBundlesAsIs(bundles, profiles);
        ProfileHolder.set(Map.copyOf(profiles));
        LOGGER.info("bundle seeds: {} substances, {} profiles, {} stranded block seeds",
                bundles.size(), profiles.size(), stranded);
        logAxisRanges(ElementTableHolder.get());
        logStrandedOutputs(bundles, recipes, server.registryAccess());
        return Map.copyOf(bundles);
    }

    private static int sendFieldDebug(CommandSourceStack source, int radius) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("field debug needs a player"));
            return 0;
        }
        FieldDebugPayload payload = FieldCells.sample(player.serverLevel(), player.blockPosition(),
                radius, Config.FIELD_CELL_SIZE.get());
        PacketDistributor.sendToPlayer(player, payload);
        FieldDebugPayload.EnclosureView view = payload.enclosure();
        source.sendSuccess(() -> Component.literal("field debug: " + payload.cells().size()
                + " cells, radius=" + radius + ", unit=" + payload.scale()), false);
        if (view != null) {
            source.sendSuccess(() -> Component.literal(
                    "enclosure sealed=" + view.sealed()
                            + " volume=" + view.volume()
                            + " size=" + (view.max().getX() - view.min().getX() + 1) + "x"
                            + (view.max().getY() - view.min().getY() + 1) + "x"
                            + (view.max().getZ() - view.min().getZ() + 1)
                            + " T=" + Math.round(view.temperature())
                            + "K P=" + Math.round(view.pressure() * 100) / 100.0
                            + " walls=" + view.walls().size()
                            + " containers=" + view.containers().size()), false);
        }
        return 1;
    }

    private static void logRelations(MinecraftServer server) {
        Map<String, RecipeRelations.Stat> stats = RecipeRelations.collect(server);
        stats.entrySet().stream()
                .sorted((left, right) -> right.getValue().total() - left.getValue().total())
                .limit(8)
                .forEach(entry -> {
                    RecipeRelations.Stat stat = entry.getValue();
                    LOGGER.info("relations {}: n={} unity={} loss={} gain={} multi={} phase={} e.g. {}",
                            entry.getKey(), stat.total(), stat.unity(), stat.loss(), stat.gain(),
                            stat.multiOut(), stat.phaseChange(), stat.samples());
                });
    }

    private static void logVolumes() {
        Map<String, Integer> bands = new LinkedHashMap<>();
        bands.put("1.0", 0);
        bands.put("0.75-1", 0);
        bands.put("0.5-0.75", 0);
        bands.put("0.25-0.5", 0);
        bands.put("<0.25", 0);
        List<String> low = new ArrayList<>();
        List<String> emptyShapes = new ArrayList<>();
        int emptyCount = 0;
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            if (BindingSolver.ignored(id)) {
                continue;
            }
            double volume = VolumeModel.volumeOf(id);
            String band = volume >= 0.999 ? "1.0"
                    : volume >= 0.75 ? "0.75-1"
                    : volume >= 0.5 ? "0.5-0.75"
                    : volume >= 0.25 ? "0.25-0.5" : "<0.25";
            bands.merge(band, 1, Integer::sum);
            if (volume < 0.25 && low.size() < 5) {
                low.add(id.getPath() + "=" + Math.round(volume * 1000) / 1000.0);
            }
            if (VolumeModel.isEmptyShape(id)) {
                emptyCount++;
                if (emptyShapes.size() < 5) {
                    emptyShapes.add(id.getPath());
                }
            }
        }
        LOGGER.info("volumes: {} e.g. {}", bands, low);
        LOGGER.info("volumes empty-shape: {} e.g. {}", emptyCount, emptyShapes);
    }

    private static void reportNiches(ElementTable table) {
        Map<String, Integer> counts = countNiches(table);
        List<String> thin = counts.entrySet().stream()
                .filter(entry -> entry.getValue() < 2)
                .map(Map.Entry::getKey)
                .toList();
        List<String> filled = new ArrayList<>();
        for (NicheSpec niche : NicheHolder.get()) {
            if (!thin.contains(niche.id())) {
                continue;
            }
            CompositionSolver.demand(table, niche.id(), niche.min(), niche.max()).ifPresent(composition -> {
                ResourceLocation owner = closestItem(table, composition);
                if (owner != null) {
                    CompositionSolver.force(owner, composition);
                    Binding forced = BindingSolver.resolve(owner);
                    filled.add(niche.id() + "@" + owner.getPath());
                    LOGGER.info("  demand {} -> {} family={} formula={} phase={}",
                            niche.id(), owner, forced.family(), forced.formula(), forced.phase());
                }
            });
        }
        Map<String, Integer> after = countNiches(table);
        List<String> missing = after.entrySet().stream()
                .filter(entry -> entry.getValue() == 0)
                .map(Map.Entry::getKey)
                .toList();
        LOGGER.info("niches: {} materials, coverage {}, demand-filled {}, missing {}",
                CompositionSolver.solvedCompositions().size(), after, filled, missing);
    }

    private static ResourceLocation closestItem(ElementTable table, List<ElementCount> composition) {
        Map<String, Double> axes = new LinkedHashMap<>();
        for (String axis : List.of("cohesion", "reactivity", "energy", "affinity", "valence")) {
            axes.put(axis, CompositionSolver.mean(table, composition, axis));
        }
        ResourceLocation best = null;
        double bestDistance = Double.MAX_VALUE;
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            if (BindingSolver.ignored(id) || CompositionSolver.forced(id) != null) {
                continue;
            }
            Map<String, Double> targets = BindingSolver.targetsOf(id);
            if (targets.isEmpty()) {
                continue;
            }
            double distance = 0.0;
            for (Map.Entry<String, Double> axis : axes.entrySet()) {
                double diff = targets.getOrDefault(axis.getKey(), axis.getValue()) - axis.getValue();
                distance += diff * diff;
            }
            if (distance < bestDistance) {
                bestDistance = distance;
                best = id;
            }
        }
        return best;
    }

    private static Map<String, Integer> countNiches(ElementTable table) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (NicheSpec niche : NicheHolder.get()) {
            counts.put(niche.id(), 0);
        }
        for (List<ElementCount> composition : CompositionSolver.solvedCompositions()) {
            Map<String, Double> axes = new LinkedHashMap<>();
            for (String axis : List.of("cohesion", "reactivity", "energy", "affinity", "valence")) {
                axes.put(axis, CompositionSolver.mean(table, composition, axis));
            }
            for (NicheSpec niche : NicheHolder.get()) {
                if (niche.accepts(axes)) {
                    counts.merge(niche.id(), 1, Integer::sum);
                }
            }
        }
        return counts;
    }

    private static Map<String, Double> demandTarget(NicheSpec niche, ElementTable table) {
        Map<String, Double> target = new LinkedHashMap<>();
        for (String axis : List.of("cohesion", "reactivity", "energy", "affinity", "valence")) {
            double low = axisRange(table, axis, true);
            double high = axisRange(table, axis, false);
            double mid = (low + high) / 2.0;
            if (niche.min().containsKey(axis)) {
                target.put(axis, Math.min(high, niche.min().get(axis) + (high - niche.min().get(axis)) * 0.25));
            } else if (niche.max().containsKey(axis)) {
                target.put(axis, Math.max(low, niche.max().get(axis) - (niche.max().get(axis) - low) * 0.25));
            } else {
                target.put(axis, mid);
            }
        }
        return Map.copyOf(target);
    }

    private static double axisRange(ElementTable table, String axis, boolean low) {
        double best = low ? Double.MAX_VALUE : -Double.MAX_VALUE;
        for (var element : table.elements()) {
            double value = switch (axis) {
                case "cohesion" -> element.cohesion();
                case "reactivity" -> element.reactivity();
                case "energy" -> element.energy();
                case "affinity" -> element.affinity();
                default -> element.valence();
            };
            best = low ? Math.min(best, value) : Math.max(best, value);
        }
        return best;
    }

    private static void logAxisRanges(ElementTable table) {
        if (table == null || table.elements().isEmpty()) {
            return;
        }
        LOGGER.info("axis ranges: {}", rangesOf(table));
    }

    private static Map<String, String> rangesOf(ElementTable table) {
        Map<String, double[]> ranges = new LinkedHashMap<>();
        for (var element : table.elements()) {
            merge(ranges, "cohesion", element.cohesion());
            merge(ranges, "reactivity", element.reactivity());
            merge(ranges, "energy", element.energy());
            merge(ranges, "affinity", element.affinity());
            merge(ranges, "valence", element.valence());
        }
        Map<String, String> text = new LinkedHashMap<>();
        for (var entry : ranges.entrySet()) {
            text.put(entry.getKey(), Math.round(entry.getValue()[0] * 10) / 10.0
                    + ".." + Math.round(entry.getValue()[1] * 10) / 10.0);
        }
        return text;
    }

    private static void merge(Map<String, double[]> ranges, String axis, double value) {
        double[] pair = ranges.computeIfAbsent(axis, key -> new double[]{value, value});
        pair[0] = Math.min(pair[0], value);
        pair[1] = Math.max(pair[1], value);
    }

    private static void seedDeclaredBundles(Map<ResourceLocation, Bundle> bundles) {
        for (var entry : BindingRulesHolder.get().items().entrySet()) {
            String family = entry.getValue().family().isBlank()
                    ? entry.getKey().toString() : entry.getValue().family();
            bundles.put(entry.getKey(), Bundle.of(family, 1.0));
        }
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            if (bundles.containsKey(id)) {
                continue;
            }
            String family = BindingSolver.projectionFamilyOf(id);
            if (family != null) {
                bundles.put(id, Bundle.of(family, 1.0));
            }
        }
    }

    private static void seedMaterialBundles(Map<ResourceLocation, Bundle> bundles,
                                            Map<String, Map<String, Double>> profiles) {
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            if (bundles.containsKey(id) || RecipeIndexHolder.isOutput(id)) {
                continue;
            }
            MaterialKey.Key key = MaterialKey.of(id);
            profiles.putIfAbsent(key.id(), key.profile());
            bundles.put(id, Bundle.of(key.id(), 1.0));
        }
    }

    private static void seedLootBundles(Map<ResourceLocation, Bundle> bundles,
                                        Map<String, Map<String, Double>> profiles) {
        BiologyRules biology = BiologyRulesHolder.get();
        Map<String, Double> biologyProfile = Map.of(
                "cohesion", biology.cohesion(),
                "reactivity", biology.reactivity(),
                "energy", biology.energy());
        for (ResourceLocation drop : LootSourceHolder.entityDrops()) {
            profiles.put(drop.toString(), biologyProfile);
        }
    }

    private static boolean propagateItemRecipes(Collection<RecipeHolder<?>> recipes,
                                                Map<ResourceLocation, Bundle> bundles,
                                                RegistryAccess access) {
        boolean changed = false;
        for (var holder : recipes) {
            var recipe = holder.value();
            var ingredients = recipe.getIngredients();
            if (ingredients.isEmpty()) {
                continue;
            }
            ItemStack result = resultOf(recipe, access);
            if (result.isEmpty()) {
                continue;
            }
            ResourceLocation outId = BuiltInRegistries.ITEM.getKey(result.getItem());
            if (bundles.containsKey(outId)) {
                continue;
            }
            List<Bundle> inputs = new ArrayList<>();
            boolean complete = true;
            for (var ingredient : ingredients) {
                if (ingredient.isEmpty()) {
                    continue;
                }
                var stacks = ingredient.getItems();
                if (stacks.length == 0) {
                    complete = false;
                    break;
                }
                Bundle input = bundles.get(BuiltInRegistries.ITEM.getKey(stacks[0].getItem()));
                if (input == null) {
                    complete = false;
                    break;
                }
                inputs.add(input);
            }
            if (!complete) {
                continue;
            }
            Bundle merged = BundleMerge.merge(inputs);
            if (!merged.fractions().isEmpty()) {
                bundles.put(outId, merged);
                changed = true;
            }
        }
        return changed;
    }

    private static boolean propagateJsonRecipes(Map<ResourceLocation, Bundle> bundles) {
        boolean changed = false;
        for (var jsonRecipe : RecipeJsonHolder.recipes()) {
            if (bundles.containsKey(jsonRecipe.output())) {
                continue;
            }
            List<Bundle> inputs = new ArrayList<>();
            boolean complete = true;
            for (ResourceLocation input : jsonRecipe.inputs()) {
                Bundle bundle = bundles.get(input);
                if (bundle == null) {
                    complete = false;
                    break;
                }
                inputs.add(bundle);
            }
            if (!complete) {
                continue;
            }
            Bundle merged = BundleMerge.merge(inputs);
            if (!merged.fractions().isEmpty()) {
                bundles.put(jsonRecipe.output(), merged);
                changed = true;
            }
        }
        return changed;
    }

    private static int seedBlockBundles(Map<ResourceLocation, Bundle> bundles,
                                        Map<String, Map<String, Double>> profiles) {
        int seeded = 0;
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            if (bundles.containsKey(id)) {
                continue;
            }
            MaterialKey.Key key = MaterialKey.of(id);
            if (key.phase() == null) {
                continue;
            }
            profiles.putIfAbsent(key.id(), key.profile());
            bundles.put(id, Bundle.of(key.id(), 1.0));
            seeded++;
        }
        return seeded;
    }

    private static int seedLootBundlesAsIs(Map<ResourceLocation, Bundle> bundles,
                                           Map<String, Map<String, Double>> profiles) {
        Map<String, Double> objectProfile = ObjectRulesHolder.get().profile();
        int seeded = 0;
        for (ResourceLocation world : LootSourceHolder.worldItems()) {
            if (bundles.containsKey(world)) {
                continue;
            }
            MaterialKey.Key key = MaterialKey.of(world);
            profiles.putIfAbsent(key.id(), key.profile());
            bundles.put(world, Bundle.of(key.id(), 1.0));
            seeded++;
        }
        return seeded;
    }

    private static int seedInputBundlesAsIs(Map<ResourceLocation, Bundle> bundles,
                                            Map<String, Map<String, Double>> profiles) {
        Map<String, Double> objectProfile = ObjectRulesHolder.get().profile();
        int seeded = 0;
        for (ResourceLocation ingredient : RecipeIndexHolder.inputs()) {
            if (bundles.containsKey(ingredient) || !BuiltInRegistries.ITEM.containsKey(ingredient)) {
                continue;
            }
            MaterialKey.Key key = MaterialKey.of(ingredient);
            profiles.putIfAbsent(key.id(), key.profile());
            bundles.put(ingredient, Bundle.of(key.id(), 1.0));
            seeded++;
        }
        return seeded;
    }

    private static void logStrandedOutputs(Map<ResourceLocation, Bundle> bundles,
                                           Collection<RecipeHolder<?>> recipes, RegistryAccess access) {
        List<String> stranded = new ArrayList<>();
        for (ResourceLocation output : RecipeJsonHolder.outputs()) {
            if (bundles.containsKey(output) || stranded.size() >= 6) {
                continue;
            }
            String itemRecipe = "none";
            for (var holder : recipes) {
                ItemStack result = resultOf(holder.value(), access);
                if (result.isEmpty() || !output.equals(BuiltInRegistries.ITEM.getKey(result.getItem()))) {
                    continue;
                }
                List<String> stacks = new ArrayList<>();
                for (var ingredient : holder.value().getIngredients()) {
                    var items = ingredient.getItems();
                    stacks.add(items.length == 0 ? "empty"
                            : BuiltInRegistries.ITEM.getKey(items[0].getItem()).getPath()
                                    + "x" + items.length);
                }
                itemRecipe = BuiltInRegistries.RECIPE_TYPE.getKey(holder.value().getType())
                        + String.valueOf(stacks);
                break;
            }
            stranded.add(output.getPath() + " via " + itemRecipe);
        }
        if (!stranded.isEmpty()) {
            LOGGER.info("bundle stranded outputs: {}", stranded);
        }
    }

    private static ItemStack resultOf(Recipe<?> recipe, RegistryAccess access) {
        ItemStack result = recipe.getResultItem(access);
        if (!result.isEmpty()) {
            return result;
        }
        return recipe.getToastSymbol();
    }

    private static Map<ResourceLocation, ResourceLocation> groupRoots(FamilyUnion union) {
        Map<ResourceLocation, List<ResourceLocation>> groups = new HashMap<>();
        for (var entry : union.snapshot().entrySet()) {
            groups.computeIfAbsent(entry.getValue(), key -> new ArrayList<>()).add(entry.getKey());
        }
        Map<ResourceLocation, ResourceLocation> result = new HashMap<>();
        for (var group : groups.values()) {
            group.sort(Comparator.naturalOrder());
            ResourceLocation representative = group.get(0);
            for (ResourceLocation member : group) {
                if (BindingSolver.projectionFamilyOf(member) != null) {
                    representative = member;
                    break;
                }
            }
            for (ResourceLocation member : group) {
                result.put(member, representative);
            }
        }
        return Map.copyOf(result);
    }

    private static void reportBinding(CommandSourceStack source, ResourceLocation id) {
        Binding binding = BindingSolver.resolve(id);
        String status = statusText(binding, BindingSolver.ignoredReason(id));
        source.sendSuccess(() -> Component.literal(
                "binding " + id + " -> " + status), false);
        source.sendSuccess(() -> Component.literal(
                "  family=" + binding.family() + " formula=" + binding.formula()
                        + " mass=" + binding.mass()
                        + " volume=" + Math.round(VolumeModel.volumeOf(id) * 1000) / 1000.0
                        + " phase=" + (binding.phase() == null ? "-" : binding.phase())), false);
        source.sendSuccess(() -> Component.literal(
                "  composition: " + compositionText(binding)), false);
        source.sendSuccess(() -> Component.literal(
                "  evidence: " + (binding.projections().isEmpty()
                        ? "none" : String.join(", ", binding.projections()))), false);
    }

    static String compositionText(Binding binding) {
        Bundle bundle = binding.composition();
        if (bundle == null || bundle.fractions().isEmpty()) {
            return "(none)";
        }
        List<Map.Entry<String, Double>> entries = new ArrayList<>(bundle.fractions().entrySet());
        entries.sort(Comparator.comparingDouble(entry -> -entry.getValue()));
        StringBuilder text = new StringBuilder();
        for (Map.Entry<String, Double> entry : entries) {
            if (!text.isEmpty()) {
                text.append(" | ");
            }
            text.append(percent(entry.getValue())).append(' ').append(entry.getKey());
        }
        return text.toString();
    }

    static String percent(double fraction) {
        return Math.round(fraction * 1000.0) / 10.0 + "%";
    }

    static String statusText(Binding binding, String ignoredReason) {
        if (!ignoredReason.isEmpty()) {
            return "ignored (" + ignoredReason + ")";
        }
        return binding.opaque() ? "opaque (no evidence)" : "bound";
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

    private static String formatStoich(List<StoichEntry> entries) {
        StringBuilder builder = new StringBuilder();
        for (StoichEntry entry : entries) {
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
