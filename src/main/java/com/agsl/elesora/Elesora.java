package com.agsl.elesora;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;

import com.mojang.brigadier.CommandDispatcher;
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

import com.agsl.elesora.compound.Compound;
import com.agsl.elesora.compound.CompoundGenerator;
import com.agsl.elesora.compound.CompoundHolder;
import com.agsl.elesora.compound.CompoundLibrary;
import com.agsl.elesora.binding.BiologyRules;
import com.agsl.elesora.binding.BiologyRulesHolder;
import com.agsl.elesora.binding.Bundle;
import com.agsl.elesora.binding.BundleHolder;
import com.agsl.elesora.binding.BundleMerge;
import com.agsl.elesora.binding.LootSourceHolder;
import com.agsl.elesora.binding.ObjectRulesHolder;
import com.agsl.elesora.binding.ProfileHolder;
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
                CompoundLibrary.clear();
                CompoundHolder.set(List.of());
                buildRecipeFamilies(event.getServer());
                long coverageStart = System.nanoTime();
                int totalItems = 0;
                int boundItems = 0;
                int ignoredItems = 0;
                List<String> ignoredSamples = new ArrayList<>();
                List<String> samples = new ArrayList<>();
                int mixture = 0;
                int orphan = 0;
                int ingredientOnly = 0;
                List<String> mixtureSamples = new ArrayList<>();
                List<String> orphanSamples = new ArrayList<>();
                List<String> ingredientSamples = new ArrayList<>();
                for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
                    if (BindingSolver.ignored(id)) {
                        ignoredItems++;
                        if (ignoredSamples.size() < 8) {
                            ignoredSamples.add(id.getPath());
                        }
                        continue;
                    }
                    totalItems++;
                    Binding binding = BindingSolver.resolve(id);
                    if (!binding.opaque()) {
                        boundItems++;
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
                LOGGER.info("binding opaque: mixture={} ingredientOnly={} orphan={}",
                        mixture, ingredientOnly, orphan);
                LOGGER.info("  mixture e.g. {}", mixtureSamples);
                LOGGER.info("  ingredientOnly e.g. {}", ingredientSamples);
                LOGGER.info("  orphan e.g. {}", orphanSamples);
                LOGGER.info("  ignored e.g. {}", ignoredSamples);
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
                                                    + millis + "ms, ignored " + finalIgnored), false);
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
        Map<ResourceLocation, Map<String, Double>> profiles = new HashMap<>();
        seedDeclaredBundles(bundles);
        seedLootBundles(bundles, profiles);
        var recipes = server.getRecipeManager().getRecipes();
        for (int round = 0; round < 6; round++) {
            boolean changed = propagateItemRecipes(recipes, bundles, server.registryAccess());
            changed |= propagateJsonRecipes(bundles);
            if (changed) {
                continue;
            }
            boolean seeded = seedBlockBundles(bundles, profiles) > 0;
            seeded |= seedLootBundlesAsIs(bundles) > 0;
            seeded |= seedInputBundlesAsIs(bundles) > 0;
            if (!seeded) {
                break;
            }
        }
        int stranded = seedBlockBundles(bundles, profiles) + seedLootBundlesAsIs(bundles);
        ProfileHolder.set(Map.copyOf(profiles));
        LOGGER.info("bundle seeds: {} substances, {} profiles, {} stranded block seeds",
                bundles.size(), profiles.size(), stranded);
        logStrandedOutputs(bundles, recipes, server.registryAccess());
        return Map.copyOf(bundles);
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

    private static void seedLootBundles(Map<ResourceLocation, Bundle> bundles,
                                        Map<ResourceLocation, Map<String, Double>> profiles) {
        BiologyRules biology = BiologyRulesHolder.get();
        Map<String, Double> biologyProfile = Map.of(
                "cohesion", biology.cohesion(),
                "reactivity", biology.reactivity(),
                "energy", biology.energy());
        Map<String, Double> objectProfile = ObjectRulesHolder.get().profile();
        for (ResourceLocation drop : LootSourceHolder.entityDrops()) {
            profiles.put(drop, biologyProfile);
        }
        for (ResourceLocation world : LootSourceHolder.worldItems()) {
            profiles.putIfAbsent(world, objectProfile);
            if (!RecipeIndexHolder.isOutput(world)) {
                bundles.putIfAbsent(world, Bundle.of(world.toString(), 1.0));
            }
        }
        for (ResourceLocation ingredient : RecipeIndexHolder.inputs()) {
            profiles.putIfAbsent(ingredient, objectProfile);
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
                                        Map<ResourceLocation, Map<String, Double>> profiles) {
        int seeded = 0;
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            if (bundles.containsKey(id)) {
                continue;
            }
            Map<String, Double> blockProfile = BindingSolver.propertyProfileOf(id);
            if (blockProfile == null) {
                continue;
            }
            profiles.putIfAbsent(id, blockProfile);
            bundles.put(id, Bundle.of(id.toString(), 1.0));
            seeded++;
        }
        return seeded;
    }

    private static int seedLootBundlesAsIs(Map<ResourceLocation, Bundle> bundles) {
        int seeded = 0;
        for (ResourceLocation world : LootSourceHolder.worldItems()) {
            if (bundles.containsKey(world)) {
                continue;
            }
            bundles.put(world, Bundle.of(world.toString(), 1.0));
            seeded++;
        }
        return seeded;
    }

    private static int seedInputBundlesAsIs(Map<ResourceLocation, Bundle> bundles) {
        int seeded = 0;
        for (ResourceLocation ingredient : RecipeIndexHolder.inputs()) {
            if (bundles.containsKey(ingredient)) {
                continue;
            }
            bundles.put(ingredient, Bundle.of(ingredient.toString(), 1.0));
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
                        + " mass=" + binding.mass()), false);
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
