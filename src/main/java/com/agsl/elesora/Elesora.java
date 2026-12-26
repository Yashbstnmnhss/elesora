package com.agsl.elesora;

import com.agsl.elesora.binding.*;
import com.agsl.elesora.binding.biology.Biomass;
import com.agsl.elesora.binding.compile.BindingCompile;
import com.agsl.elesora.binding.compile.BindingSolver;
import com.agsl.elesora.binding.compile.Conservation;
import com.agsl.elesora.binding.compile.MassAudit;
import com.agsl.elesora.binding.compile.MassLedger;
import com.agsl.elesora.binding.compile.MineralLineage;
import com.agsl.elesora.binding.compile.PigmentCompile;
import com.agsl.elesora.binding.compile.SolubleExtraction;
import com.agsl.elesora.binding.compile.TraitCompile;
import com.agsl.elesora.binding.compile.ThermalTransform;
import com.agsl.elesora.binding.domain.AssetIndex;
import com.agsl.elesora.binding.domain.ColorRules;
import com.agsl.elesora.binding.domain.Domains;
import com.agsl.elesora.binding.query.Binding;
import com.agsl.elesora.binding.query.BindingSavedData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.query.Porosity;
import com.agsl.elesora.binding.query.WorldMassBasis;
import com.agsl.elesora.binding.query.WorldMassBasisSavedData;
import com.agsl.elesora.binding.view.*;
import com.agsl.elesora.container.*;
import com.agsl.elesora.content.GasParticles;
import com.agsl.elesora.materialize.form.FormBlockArchive;
import com.agsl.elesora.materialize.form.FormBlockIndex;
import com.agsl.elesora.materialize.form.FormItemHeat;
import com.agsl.elesora.materialize.form.FormThermal;
import com.agsl.elesora.materialize.form.FormConversionRules;
import com.agsl.elesora.materialize.form.FormConversion;
import com.agsl.elesora.materialize.form.WorldFormUnits;
import com.agsl.elesora.materialize.transaction.InventoryTransactionService;
import com.agsl.elesora.materialize.gas.engine.GasCompartmentGraph;
import com.agsl.elesora.materialize.gas.engine.GasFormula;
import com.agsl.elesora.materialize.gas.engine.GasSubstance;
import com.agsl.elesora.materialize.liquid.AbsorbentSpec;
import com.agsl.elesora.materialize.liquid.ContentCell;
import com.agsl.elesora.materialize.liquid.DebugSceneRules;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.LiquidBucketInteraction;
import com.agsl.elesora.materialize.liquid.compat.CauldronCompat;
import com.agsl.elesora.materialize.liquid.LiquidCalibration;
import com.agsl.elesora.materialize.liquid.LiquidDemoSamples;
import com.agsl.elesora.materialize.liquid.LiquidAccess;
import com.agsl.elesora.materialize.liquid.LiquidLayers;
import com.agsl.elesora.materialize.liquid.LiquidProperties;
import com.agsl.elesora.materialize.liquid.compat.SpongeCompat;
import com.agsl.elesora.materialize.liquid.world.FluidDemoScene;
import com.agsl.elesora.materialize.liquid.world.WaterSpecies;
import com.agsl.elesora.materialize.liquid.world.FluidServerRuntime;
import com.agsl.elesora.notation.NotationRulesReloadListener;
import com.agsl.elesora.platform.firework.FireworkServer;
import com.agsl.elesora.platform.network.BindingSnapshotPayload;
import com.agsl.elesora.platform.network.ElementTablePayload;
import com.agsl.elesora.platform.network.ModNetworking;
import com.agsl.elesora.presentation.lang.NameOverrideSavedData;
import com.agsl.elesora.presentation.lang.NamingRules;
import com.agsl.elesora.presentation.text.FormulaText;
import com.agsl.elesora.reaction.ReactionContext;
import com.agsl.elesora.reaction.ReactionEngine;
import com.agsl.elesora.reaction.StoichEntry;
import com.agsl.elesora.content.ElesoraComponents;
import com.agsl.elesora.content.ModBlockEntities;
import com.agsl.elesora.content.ModBlocks;
import com.agsl.elesora.content.ModFluids;
import com.agsl.elesora.content.ModRecipes;
import com.agsl.elesora.content.ModItems;
import com.agsl.elesora.content.PredicateConditions;
import com.agsl.elesora.rules.RulesReloadListener;
import com.agsl.elesora.substance.compound.*;
import com.agsl.elesora.substance.element.*;
import com.agsl.elesora.thermo.FreeEnergy;
import com.agsl.elesora.thermo.Phase;
import com.agsl.elesora.thermo.PhaseResolver;
import com.agsl.elesora.thermo.ThermoHolder;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.logging.LogUtils;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import com.agsl.elesora.platform.command.CommandMenu;
import com.agsl.elesora.platform.command.mvp.MvpCommandEntries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.EventPriority;
import com.agsl.elesora.platform.FinishInteractions;
import com.agsl.elesora.platform.PlasmaInteractions;
import com.agsl.elesora.materialize.PlayerFluidExchange;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;

import java.nio.file.Path;
import java.util.*;

@Mod(Elesora.MODID)
public class Elesora {
    public static final String MODID = "elesora";
    public static final Logger LOGGER = LogUtils.getLogger();
    private static final double DEMAND_MAX_DISTANCE = 1.5;
    private static volatile boolean SNAPSHOT_STALE;
    private static volatile boolean BINDINGS_DIRTY;

    public Elesora(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        ModFluids.register(modEventBus);
        ModItems.register(modEventBus);
        ModBlocks.register(modEventBus);
        ModBlockEntities.register(modEventBus);
        ElesoraComponents.register(modEventBus);
        ModRecipes.register(modEventBus);
        GasParticles.register(modEventBus);
        PredicateConditions.register(modEventBus);
        modEventBus.addListener(ModNetworking::register);
        NeoForge.EVENT_BUS.addListener(CraftingComposition::onCrafted);
        NeoForge.EVENT_BUS.addListener(PlayerFluidExchange::login);
        NeoForge.EVENT_BUS.addListener(LiquidBucketInteraction::useItem);
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.EntityInteract event) -> {
            if (!(event.getLevel() instanceof ServerLevel level)
                    || !(event.getTarget() instanceof Cow cow) || cow.isBaby()) {
                return;
            }
            var player = event.getEntity();
            if (player.isSecondaryUseActive()) {
                return;
            }
            ItemStack held = player.getItemInHand(event.getHand());
            if (!held.is(Items.BUCKET)) {
                return;
            }
            ContentCell cell = held.get(ElesoraComponents.CONTENT_CELL.get());
            if (cell != null && !cell.empty()) {
                return;
            }
            player.playSound(SoundEvents.COW_MILK, 1.0F, 1.0F);
            player.setItemInHand(event.getHand(), ItemUtils.createFilledResult(held, player,
                    new ItemStack(ModItems.MILK_BUCKET.get())));
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        });
        NeoForge.EVENT_BUS.addListener(InventoryTransactionService::start);
        NeoForge.EVENT_BUS.addListener(InventoryTransactionService::stop);
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load event) -> {
            if (event.getLevel() instanceof ServerLevel level) {
                FluidServerRuntime.onChunkLoaded(level, event.getChunk().getPos());
            }
        });
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Unload event) -> {
            if (event.getLevel() instanceof ServerLevel level) {
                FluidServerRuntime.onChunkUnloaded(level, event.getChunk().getPos());
            }
        });
        NeoForge.EVENT_BUS.addListener((ChunkWatchEvent.Sent event) -> {
            FluidServerRuntime.syncViews(event.getLevel(), event.getPlayer());
            if (!PlayerFluidExchange.reconcileChunk(event.getLevel(), event.getChunk(), event.getPlayer(),
                    ElesoraComponents.EXCHANGES.get())) {
                LOGGER.warn("Inventory mismatch for {} in {} at {}", event.getPlayer().getUUID(),
                        event.getLevel().dimension().location(), event.getPos());
            }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, FinishInteractions::begin);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, PlasmaInteractions::impact);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, FinishInteractions::place);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, FinishInteractions::notifyPlacement);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, FinishInteractions::drops);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, com.agsl.elesora.materialize.BiologicalAcquisition::death);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, com.agsl.elesora.materialize.BiologicalAcquisition::crop);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, FinishInteractions::piston);
        NeoForge.EVENT_BUS
                .addListener((AddReloadListenerEvent event) -> event.addListener(RulesReloadListener.INSTANCE));
        NeoForge.EVENT_BUS
                .addListener((AddReloadListenerEvent event) -> event.addListener(NotationRulesReloadListener.INSTANCE));
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> registerCommands(event.getDispatcher()));
        NeoForge.EVENT_BUS.addListener(Elesora::syncBindingSnapshot);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            FieldManager.tick(event.getServer());
            for (ServerLevel level : event.getServer().getAllLevels()) {
                FinishInteractions.flush(level);
                FluidServerRuntime.tick(level);
                FormItemHeat.tick(level);
                FormThermal.tickWorld(level);
                if (level.getGameTime() % 200L == 0L) {
                    FormBlockArchive.reconcile(level);
                    ContainerStateSavedData.get(level).rescan(level);
                }
            }
            if (BINDINGS_DIRTY) {
                BINDINGS_DIRTY = false;
                SNAPSHOT_STALE = true;
                // 改为手动进行
                LOGGER.warn("Binding rules changed; explicit rebuild required");
            }
        });
        NeoForge.EVENT_BUS
                .addListener((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) -> {
                    if (event.getLevel() instanceof ServerLevel server
                            && FluidServerRuntime.deferOldChain(server)) {
                        InteractionResult cauldron = CauldronCompat.use(server, event.getPos(),
                                event.getEntity(), event.getHand());
                        if (cauldron != InteractionResult.PASS) {
                            event.setCanceled(true);
                            event.setCancellationResult(cauldron);
                            return;
                        }
                    }
                    if (event.getLevel() instanceof ServerLevel server
                            && FluidServerRuntime.deferOldChain(server)) {
                        AbsorbentSpec absorbent = AbsorbentSpec.Holder.match(
                                server.getBlockState(event.getPos()).getBlock());
                        if (absorbent != null) {
                            InteractionResult squeezed = SpongeCompat.squeeze(
                                    server, event.getPos(), event.getEntity(), event.getHand(),
                                    absorbent);
                            if (squeezed != InteractionResult.PASS) {
                                event.setCanceled(true);
                                event.setCancellationResult(squeezed);
                                return;
                            }
                        }
                    }
                    var result = LiquidBucketInteraction.use(
                            event.getLevel(), event.getPos(), event.getEntity(), event.getHand(),
                            event.getFace(), event.getHitVec().getLocation().y);
                    if (result != InteractionResult.PASS) {
                        event.setCanceled(true);
                        event.setCancellationResult(result);
                    }
                });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> FieldManager.saveAll(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            FieldManager.saveAll(event.getServer());
            FieldManager.clear();
            ElementMass.clear();
            FormConversion.clearWorldUnits();
            FluidServerRuntime.onServerStopped(event.getServer());
        });
        NeoForge.EVENT_BUS.addListener(
                (net.neoforged.neoforge.event.level.BlockEvent.BreakEvent event) -> {
                    if (event.getLevel() instanceof ServerLevel server
                            && FluidServerRuntime.deferOldChain(server)) {
                        BlockPos broken = event.getPos().immutable();
                        server.getServer().execute(() -> FluidServerRuntime.reproject(server, broken));
                    }
                });
        NeoForge.EVENT_BUS.addListener(
                (net.neoforged.neoforge.event.level.BlockEvent.NeighborNotifyEvent event) -> {
                    if (event.getLevel() instanceof ServerLevel notified) {
                        FieldManager.invalidateSeals(notified);
                        if (FluidServerRuntime.active(notified)) {
                            BlockPos changed = event.getPos().immutable();
                            if (!FluidServerRuntime.cell(notified, changed).empty()
                                    || FluidServerRuntime.manages(notified, changed)
                                    || notified.getBlockState(changed).getBlock() instanceof BaseFireBlock) {
                                notified.getServer()
                                        .execute(() -> FluidServerRuntime.onBlockChanged(notified, changed));
                            }
                        }
                    }
                });
        NeoForge.EVENT_BUS.addListener(
                (net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent event) -> {
                    if (event.getLevel() instanceof ServerLevel placed) {
                        if (FluidServerRuntime.active(placed)) {
                            placed.getServer().execute(() -> FluidServerRuntime.onBlockChanged(placed, event.getPos()));
                        }
                        ResourceLocation dimension = placed.dimension().location();
                        SourceBlocks.setDimension(dimension);
                        try {
                            Item item = event.getPlacedBlock()
                                    .getBlock().asItem();
                            ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(item);
                            LOGGER.debug("field source weight {}@{} = {}", itemId, dimension,
                                    SourceBlocks.yieldOf(itemId, placed));
                        } catch (RuntimeException ignored) {
                        }
                    }
                });

        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> BindingCompile.scoped(scope -> {
            clearCompiledBindings();
            FieldManager.applyConfig();
            Predicates.setRegistries(event.getServer().registryAccess());
            ServerLevel level = event.getServer().getLevel(Level.OVERWORLD);
            if (level != null) {
                ResourceLocation dimension = level.dimension().location();
                Map<String, Double> bias = Map.copyOf(FieldSpec.Holder.biasFor(dimension));
                ElementTable generated = WorldTableFactory.generateHealthy(level.getSeed(), bias,
                        ElesoraRules.law(), ElesoraRules.names(), ThermoHolder.get());
                ElementTable table = ElementTableSavedData.getOrCreate(level, generated).table();
                ElementTableHolder.set(table);
                WorldMassBasisSavedData massData = WorldMassBasisSavedData.get(level);
                if (!massData.present()) {
                    WorldMassBasis initial = WorldMassBasis.fromModel(table, ElementMass.model())
                            .orElseThrow(() -> new IllegalStateException("Cannot initialize world mass basis"));
                    if (!massData.install(initial, table)) {
                        throw new IllegalStateException("Cannot save world mass basis");
                    }
                }
                WorldMassBasis worldMass = massData.compatible(table)
                        .orElseThrow(() -> new IllegalStateException(
                                "World mass basis is incompatible with element variants"));
                ElementMass.install(table.seed(), worldMass.numericMasses());
                WorldFormUnits formUnits = WorldFormUnits.get(level);
                if (!formUnits.present()
                        && !formUnits.initialize(worldMass.basis().fingerprint(),
                                FormConversionRules.Holder.get().units())) {
                    throw new IllegalStateException("Cannot initialize world form units");
                }
                if (!formUnits.compatible(worldMass.basis().fingerprint())) {
                    throw new IllegalStateException("World form units are incompatible with mass basis");
                }
                FormConversion.installWorldUnits(formUnits, worldMass.basis().fingerprint());
                Porosity.clear();
                FormBlockIndex.clear();
                Predicates.setLevel(level);
                LootSourceHolder.expandTags();
                refreshBiomass(table);
                SourceBlocks.build(event.getServer());
                SourceBlocks.setDimension(level.dimension().location());
                updatePhaseEnvelope(event.getServer());
                CompoundLibrary.clear();
                CompoundHolder.set(List.of());

                BindingDetailHolder.set(Config.BINDING_DETAIL.get());
                buildRecipeFamilies(event.getServer());
                BindingSolver.resetSources();
                calibrateDetail(event.getServer());
                BindingSolver.resetSources();
                RecipeGraph.build(event.getServer());

                warmBindings();
                var oreSpecs = applyOreBundles(event.getServer());

                BindingSavedData bindings = BindingSavedData.get(level);

                long fingerprint = BindingSavedData.fingerprint(table, bindingConfigSalt());
                if (bindings.hasSavedArchive() // 兼容性检查
                        && !bindings.seedMatches(table.seed())) {
                    throw new IllegalStateException(
                            "Incompatible binding snapshot; explicit migration required");
                }

                boolean snapshotLoaded = bindings.hasSnapshot();
                SNAPSHOT_STALE = snapshotLoaded
                        && !bindings.matches(table.seed(), fingerprint);

                if (SNAPSHOT_STALE) {
                    throw new IllegalStateException(
                            "Binding fingerprint changed; saved snapshot preserved");
                    // 直接报错
                }

                if (snapshotLoaded) {
                    bindings.apply();
                }
                if (!snapshotLoaded) {
                    prepareBindingMaterialSources(event.getServer(),table,oreSpecs);

                }

                LOGGER.info("binding soluble extraction unresolved: {}", SolubleExtraction.prepare(table, !snapshotLoaded));
                Conservation.Report conservation = Conservation.solve(table);

                LOGGER.info(
                        "binding conservation: outputs={} derived={} repaired={} rebuilt={} droppedAtoms={} unresolved={} cyclic={} pooled={} distinct={} phaseClash={}",
                        conservation.outputs(), conservation.derived(), conservation.repaired(),
                        conservation.rebuilt(), conservation.droppedAtoms(), conservation.unresolved(),
                        conservation.cyclic(), conservation.pooled(),
                        conservation.distinct(), Conservation.phaseClashes(table));
                LOGGER.info("  conservation e.g. {}", conservation.samples());
                LOGGER.info("  conservation unresolved e.g. {}", conservation.unresolvedSamples());
                CraftingComposition.Probe probe = CraftingComposition.probe();
                LOGGER.info("binding craft probe: polymorphic={} differing={} e.g. {} sourceBlocks={}",
                        probe.polymorphic(), probe.differing(), probe.samples(), SourceBlocks.size());
                Composites.Report composites = Composites.solve(event.getServer(), table);
                LOGGER.info("binding composites: blocks={} applied={} e.g. {}", composites.blocks(),
                        composites.applied(), composites.samples());
                MassLedger.solve();
                Operators.Report operators = Operators.classify();
                LOGGER.info("binding operators: {} roots={}", operators.operators(), RootHolder.size());
                LOGGER.info("  by station: {}", operators.stations());
                LOGGER.info("  prior deviations e.g. {}", operators.deviations());
                CompositionSolver.ContinuityReport continuity = CompositionSolver.refine(table);
                CompositionSolver.invalidate();
                LOGGER.info(
                        "binding continuity: kNN {} -> {} (random {}), ratio {} -> {}, distinct {} -> {}, targets {} {}",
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
                logOres(event.getServer());
                logPotions(table);
                logDefects(table);
                logAssemblies();
                logTagGroups();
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
                Map<String, Set<String>> familyFormulas = new HashMap<>();
                Map<String, Map<String, String>> familyExamples = new HashMap<>();
                List<String> phaseSamples = new ArrayList<>();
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
                        familyFormulas.computeIfAbsent(binding.family(), key -> new HashSet<>())
                                .add(binding.formula());
                        familyExamples.computeIfAbsent(binding.family(), key -> new LinkedHashMap<>())
                                .putIfAbsent(binding.formula(), id.getPath());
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
                Conservation.resyncVariants();
                Conservation.resyncStoredParts();

                if (!snapshotLoaded)
                    TraitCompile.seed();

                Domains.Report domains = Domains.apply();
                Conservation.resyncVariants();
                Conservation.resyncStoredParts(true);
                LOGGER.info("binding support repair: clipped={} partsPruned={}",
                        Conservation.enforceSupport(), Conservation.pruneParts());
                if (!snapshotLoaded) {
                    LOGGER.info("binding wet thermal members: {}", ThermalTransform.applyWetSources());
                    LOGGER.info("binding thermal transformations: {} updates", ThermalTransform.freeze(table));
                    LOGGER.info("binding shared phase members: {}", ContainerContentSpec.freezePhaseMembers(table));
                    LOGGER.info("binding explicit content: {} updates", ContainerContentSpec.freezeExplicit(table));
                    LOGGER.info("binding net replica models: {}", com.agsl.elesora.binding.compile.ReplicaCompile.freeze());
                    LOGGER.info("binding trait propagation: {} updates", TraitCompile.propagate());
                    LOGGER.info("binding armor matrix references: {}", com.agsl.elesora.binding.compile.ArmorMatrix.freeze());
                }
                LOGGER.info("binding domains: applied {} domains, {} members", domains.domains(),
                        domains.members());
                LOGGER.info("binding assets: {} indexed", AssetIndex.size());
                if (!snapshotLoaded) {
                    LOGGER.info("binding frozen bundle components: {}", BindingSolver.freezeBundleComponents(table));
                    bindings.capture(table.seed(), fingerprint);
                    level.getDataStorage().save();
                    LOGGER.info("binding snapshot: saved {} compositions, {} part ledgers (seed={}, fingerprint={})",
                            bindings.compositions(), bindings.parts(), table.seed(), fingerprint);
                } else {
                    bindings.apply();
                }
                scope.close();
                MassLedger.solve();
                MassAudit.Report audit = MassAudit.classify();
                LOGGER.info(
                        "binding masses: {} ledgers, mass audit conserved={} loss={} nonSynthesis={} tagged={} e.g. {}",
                        MassLedger.size(), audit.conserved(), audit.loss(), audit.gain(),
                        audit.unstable(), audit.samples());
                if (!audit.gains().isEmpty()) {
                    LOGGER.warn("binding mass gains: {}", audit.gains());
                }
                LOGGER.info("  non-synthesis file: {}",
                        MassAudit.write(event.getServer().getServerDirectory()));
                MassAudit.Conservation conservationAudit = MassAudit.conservation();
                LOGGER.info(
                        "binding conservation checks: checked={} partViolations={} elementViolations={} parts={} elements={}",
                        conservationAudit.checked(), conservationAudit.partViolations(),
                        conservationAudit.elementViolations(),
                        conservationAudit.partSamples(), conservationAudit.elementSamples());
                LOGGER.info("  conservation file: {}", MassAudit.writeConservation(
                        event.getServer().getServerDirectory(), conservationAudit));
                BindingAudit.Report bindAudit = BindingAudit.run(event.getServer(),
                        event.getServer().getServerDirectory());
                LOGGER.info(
                        "binding audit: items={} long={} noParts={} massTagged={} multiYield={} convention={} ledgerError={} unsourced={} unknown={} formUnknown={} formViolation={} file={}",
                        bindAudit.items(), bindAudit.longFormulas(), bindAudit.emptyParts(),
                        bindAudit.unstableMass(), bindAudit.multiYield(), bindAudit.convention(),
                        bindAudit.ledgerError(), bindAudit.unsourced(), bindAudit.unknown(), bindAudit.formUnknown(),
                        bindAudit.formViolation(), bindAudit.file());
                LOGGER.info("  audit form unknown e.g. {}", bindAudit.formUnknownSamples());
                LOGGER.info("  audit form violation e.g. {}", bindAudit.formViolationSamples());
                LOGGER.info("  audit ledger errors e.g. {}", bindAudit.ledgerSamples());
                LOGGER.info("  audit parts mismatch={} e.g. {}", bindAudit.mismatch(), bindAudit.mismatchSamples());
                LOGGER.info("  audit unsourced e.g. {}", bindAudit.unsourcedSamples());
                BindingDump.Report dump = BindingDump.write(event.getServer(),
                        event.getServer().getServerDirectory());
                LOGGER.info("binding dump: items={} tabs={} opaque={} unknown={} mismatch={} file={}",
                        dump.items(), dump.tabs(), dump.opaque(), dump.unknown(), dump.mismatch(), dump.file());
                BindingSanity.Report sanity = BindingSanity.run(event.getServer().getServerDirectory());
                LOGGER.info("binding sanity: {} findings {} file={}",
                        sanity.findings(), sanity.categories(), sanity.file());
                for (String line : BindingSanity.preview(sanity.file(), 10)) {
                    LOGGER.info("  sanity e.g. {}", line);
                }
                LOGGER.info("binding sources: {}", BindingSolver.sources());
                LOGGER.info("container content: {} specs, missing={}",
                        ContainerContentSpec.Holder.size(),
                        ContainerContentSpec.Holder.missingNames());
                LiquidCalibration.calibrate(table);
                LiquidCalibration.Mapping mapping = LiquidCalibration.get();
                LOGGER.info("liquid calibration: cohesion {}..{} -> density {}..{} viscosity {}..{}"
                        + " energy {}..{} -> light {}..{} hot={}",
                        mapping.cohesionLow(), mapping.cohesionHigh(), mapping.densityLow(),
                        mapping.densityHigh(), mapping.viscosityLow(), mapping.viscosityHigh(),
                        mapping.energyLow(), mapping.energyHigh(), mapping.lightLow(),
                        mapping.lightHigh(),
                        FluidRules.get().phase()
                                .hotTemperature());
                LOGGER.info("liquid carrier: fluid={} flowing={} block={} type={}",
                        ModFluids.SUBSTANCE.getKey().location(),
                        ModFluids.FLOWING_SUBSTANCE.getKey().location(),
                        ModBlocks.SUBSTANCE.getKey().location(),
                        ModFluids.SUBSTANCE_TYPE.getKey().location());
                if (System.getenv("ELESORA_LIQUID_PROBE") != null) {
                    ServerLevel probeLevel = event.getServer().overworld();
                    BlockPos probePos = probeLevel.getSharedSpawnPos();
                    placeLiquidAt(probeLevel, probePos.above(), table, "");
                }
                List<String> topFamilies = familyCounts.entrySet().stream()
                        .sorted((a, b) -> b.getValue() - a.getValue())
                        .limit(10)
                        .map(entry -> entry.getKey() + "=" + entry.getValue())
                        .toList();
                LOGGER.info("binding families: {} distinct, top {}", familyCounts.size(), topFamilies);
                List<String> spread = familyCounts.entrySet().stream()
                        .sorted((a, b) -> b.getValue() - a.getValue())
                        .limit(10)
                        .map(entry -> entry.getKey() + " n=" + entry.getValue()
                                + " f=" + familyFormulas.getOrDefault(entry.getKey(), Set.of()).size()
                                + " " + familyFormulas.getOrDefault(entry.getKey(), Set.of())
                                + (familyFormulas.getOrDefault(entry.getKey(), Set.of()).size() > 1
                                        ? " deviants " + familyExamples.getOrDefault(entry.getKey(), Map.of())
                                                .entrySet().stream().skip(1).limit(3)
                                                .map(example -> example.getKey() + "@" + example.getValue())
                                                .toList()
                                        : ""))
                        .toList();
                LOGGER.info("binding spread: {}", spread);
                LOGGER.info("binding foods: {}", foodSpread());
                if (!phaseSamples.isEmpty()) {
                    LOGGER.info("  phase e.g. {}", phaseSamples);
                }
                LOGGER.info("Elesora element table generated: {} elements, {} compounds",
                        table.elements().size(), CompoundHolder.get().size());
                FluidServerRuntime.onServerStarted(event.getServer());
            }
            BINDINGS_DIRTY = false;
        }));
    }

    private static void calibrateDetail(MinecraftServer server) {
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
            buildRecipeFamilies(server);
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
            BindingSolver.resolve(id);
        }
    }

    private static void refreshBiomass(ElementTable table) {
        Biomass.setGenerated(GeneratedSources.biomass(table, BiologyRulesHolder.get()));
    }

    public static void markBindingsDirty() {
        BINDINGS_DIRTY = true;
    }

    private static long bindingConfigSalt() {
        long salt = 1125899906842597L;
        salt = salt * 31L + Config.BINDING_DETAIL.get();
        salt = salt * 31L + Config.BINDING_MATERIAL_TARGET.get();
        salt = salt * 31L + Config.BINDING_TARGET_TOLERANCE.get();
        salt = salt * 31L + Config.FORMULA_ELEMENT_CAP.get();
        return salt;
    }

    private static void prepareBindingMaterialSources(MinecraftServer server, ElementTable table,Map<ResourceLocation,OreView.OreSpec> oreSpecs) {
        LOGGER.info("binding mineral lineage: {}", MineralLineage.prepare(table, oreSpecs));
        LOGGER.info("binding pigment extraction: {}", PigmentCompile.prepare(table));
        LOGGER.info("binding luminous mineral models: {}", com.agsl.elesora.binding.compile.LuminousMineralCompile.prepare(table));
        LOGGER.info("binding retained loot inclusions: {}", com.agsl.elesora.binding.compile.LootInclusionCompile.prepare(server,table));
        var inclusions=com.agsl.elesora.binding.compile.LootInclusionCompile.collect(server);
        LOGGER.info("binding observed durability models: {}", com.agsl.elesora.binding.compile.ObservedDurabilityCompile.prepare(table,oreSpecs.keySet(),inclusions));
        LOGGER.info("binding observed luminous assemblies: {}", com.agsl.elesora.binding.compile.ObservedLuminousAssemblyCompile.prepare(table,oreSpecs.keySet(),inclusions));
        LOGGER.info("binding declared functional material models: {}", com.agsl.elesora.binding.compile.FunctionalMaterialCompile.prepare(table,oreSpecs.keySet(),inclusions));
        LOGGER.info("binding shared phase members: {}", ContainerContentSpec.freezePhaseMembers(table));
        LOGGER.info("binding wet thermal sources unresolved: {}", ThermalTransform.prepareWetSources(table));
        TraitCompile.seed();
    }

    private static void clearCompiledBindings() {
        CompositionStore.clear();
        BundleComponentStore.clear();
        CompositionSolver.clear();
        PartLedger.clear();
        RootHolder.clear();
        ComponentHolder.clear();
        Porosity.clear();
        com.agsl.elesora.binding.InheritedHolder.clear();
        MassLedger.clear();
        MassAudit.clear();
        Domains.clearCompiled();
        SolubleExtraction.clear();
        RecipeGraph.clearCompiled();
        RecipeIndexHolder.set(Set.of(), Set.of());
        FamilyGraphHolder.set(Map.of());
        MassFactorHolder.set(Map.of());
        BundleHolder.set(Map.of());
        BindingSolver.resetSources();
    }

    private static Conservation.Report rebuildBindings(MinecraftServer server) {
        ElementTable table = ElementTableHolder.get();
        ServerLevel level = server.getLevel(Level.OVERWORLD);
        if (table == null || level == null) {
            return null;
        }
        Conservation.Report conservation;
        Domains.Report domains;
        BindingCompile.begin();
        try {
            clearCompiledBindings();
            Predicates.setRegistries(server.registryAccess());
            Predicates.clear();
            Predicates.setLevel(level);
            LootSourceHolder.expandTags();
            refreshBiomass(table);
            SourceBlocks.build(server);
            SourceBlocks.setDimension(level.dimension().location());
            updatePhaseEnvelope(server);
            CompoundLibrary.clear();
            CompoundHolder.set(List.of());

            BindingDetailHolder.set(Config.BINDING_DETAIL.get());
            buildRecipeFamilies(server);
            BindingSolver.resetSources();
            calibrateDetail(server);
            BindingSolver.resetSources();
            RecipeGraph.build(server);

            warmBindings();
            var oreSpecs = applyOreBundles(server);

            prepareBindingMaterialSources(server,table,oreSpecs);

            LOGGER.info("binding soluble extraction unresolved: {}", SolubleExtraction.prepare(table, true));
            conservation = Conservation.solve(table);

            CraftingComposition.probe();
            Composites.solve(server, table);
            MassLedger.solve();
            Operators.classify();
            CompositionSolver.refine(table);
            CompositionSolver.invalidate();
            reportNiches(table);
            logRelations(server);
            logVolumes();
            logOres(server);
            logPotions(table);
            logDefects(table);
            logAssemblies();
            logTagGroups();
            CompositionSolver.invalidate();
            for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
                if (BindingSolver.ignored(id)) continue;
                BindingSolver.resolve(id);
                BindingSolver.observedPhase(id);
            }
            Conservation.resyncVariants();
            Conservation.resyncStoredParts();
            TraitCompile.seed();
            domains = Domains.apply();
            Conservation.resyncVariants();
            Conservation.resyncStoredParts(true);
            Conservation.enforceSupport();
            Conservation.pruneParts();
            LOGGER.info("binding wet thermal members: {}", ThermalTransform.applyWetSources());
            LOGGER.info("binding thermal transformations: {} updates", ThermalTransform.freeze(table));
            LOGGER.info("binding shared phase members: {}", ContainerContentSpec.freezePhaseMembers(table));
            LOGGER.info("binding explicit content: {} updates", ContainerContentSpec.freezeExplicit(table));
            LOGGER.info("binding net replica models: {}", com.agsl.elesora.binding.compile.ReplicaCompile.freeze());
            LOGGER.info("binding trait propagation: {} updates", TraitCompile.propagate());
            LOGGER.info("binding armor matrix references: {}", com.agsl.elesora.binding.compile.ArmorMatrix.freeze());
            LOGGER.info("binding frozen bundle components: {}", BindingSolver.freezeBundleComponents(table));
        } finally {
            BindingCompile.end();
        }
        MassLedger.solve();
        long fingerprint = BindingSavedData.fingerprint(table, bindingConfigSalt());
        BindingSavedData saved = BindingSavedData.get(level);
        if (saved.matches(table.seed(), fingerprint) && !saved.matchesCompiledContent()) {
            // A same-fingerprint rebuild must not invalidate existing item inventories.
            saved.apply();
            Domains.apply();
            saved.apply();
            MassLedger.solve();
            MassAudit.classify();
            throw new IllegalStateException("Same-fingerprint binding rebuild diverged; saved snapshot preserved");
        }
        saved.capture(table.seed(), fingerprint);
        MassAudit.classify();
        level.getDataStorage().save();
        SNAPSHOT_STALE = false;
        LOGGER.info(
                "binding rebuild: outputs={} derived={} repaired={} rebuilt={} droppedAtoms={} unresolved={} cyclic={} pooled={} distinct={} domains={} members={} stored={} fingerprint={}",
                conservation.outputs(), conservation.derived(), conservation.repaired(),
                conservation.rebuilt(), conservation.droppedAtoms(), conservation.unresolved(),
                conservation.cyclic(), conservation.pooled(), conservation.distinct(),
                domains.domains(), domains.members(), CompositionStore.all().size(), fingerprint);
        BindingSnapshotPayload payload = BindingSnapshotPayload.snapshot(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            PacketDistributor.sendToPlayer(player, payload);
        }
        return conservation;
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

    private static int reportBlockObservation(CommandSourceStack source,BlockPos pos) {
        var observation=com.agsl.elesora.binding.query.WorldBindingObservation.observe(source.getLevel(),pos);
        if(observation.isEmpty()) {
            source.sendFailure(Component.literal("Observation unavailable"));
            return 0;
        }
        for(var line:com.agsl.elesora.binding.query.WorldBindingObservation.lines(observation.orElseThrow(),source.hasPermission(2))) {
            source.sendSuccess(()->Component.literal(line),false);
        }
        return 1;
    }

    private static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        var root = Commands.literal("elesora");
        root.then(MvpCommandEntries.command());
        root.then(Commands.literal("binding")
                .then(Commands.literal("look")
                        .executes(context -> {
                            var player=context.getSource().getPlayer();
                            if(player==null) {
                                context.getSource().sendFailure(Component.literal("binding look requires a player"));
                                return 0;
                            }
                            var hit=player.pick(Math.min(6.0,player.blockInteractionRange()),1.0f,false);
                            if(!(hit instanceof net.minecraft.world.phys.BlockHitResult blockHit)
                                    || hit.getType()!=net.minecraft.world.phys.HitResult.Type.BLOCK) {
                                context.getSource().sendFailure(Component.literal("Look at a nearby block"));
                                return 0;
                            }
                            return reportBlockObservation(context.getSource(),blockHit.getBlockPos());
                        }))
                .then(Commands.literal("at").requires(source->source.hasPermission(2))
                        .then(Commands.argument("pos",net.minecraft.commands.arguments.coordinates.BlockPosArgument.blockPos())
                                .executes(context->reportBlockObservation(context.getSource(),
                                        net.minecraft.commands.arguments.coordinates.BlockPosArgument.getLoadedBlockPos(context,"pos")))))
                .then(Commands.literal("measure")
                        .executes(context -> {
                            var player=context.getSource().getPlayer();
                            if(player==null) return 0;
                            var observed=com.agsl.elesora.materialize.form.StackMaterialObservation.observe(player.serverLevel(),player.getMainHandItem());
                            if(observed.isEmpty()) {
                                context.getSource().sendFailure(Component.literal("No measurable item"));
                                return 0;
                            }
                            for(var line:com.agsl.elesora.materialize.form.StackMaterialObservation.lines(observed.orElseThrow())) {
                                context.getSource().sendSuccess(()->Component.literal(line),false);
                            }
                            return 1;
                        }))
                .then(Commands.literal("intake").executes(context->{
                    var player=context.getSource().getPlayer();if(player==null)return 0;
                    var last=com.agsl.elesora.materialize.FoodAcquisitionObservation.latest(player).orElse(null);
                    if(last==null){context.getSource().sendFailure(Component.literal("No observed biological food intake"));return 0;}
                    context.getSource().sendSuccess(()->Component.literal("Last consumed: "+last.getString("item")+" x"+last.getInt("count")+" quantity="+last.getString("quantity")),false);
                    var sources=last.getList("sources",net.minecraft.nbt.Tag.TAG_STRING);
                    for(int i=0;i<Math.min(32,sources.size());i++){var line=sources.getString(i);context.getSource().sendSuccess(()->Component.literal(line),false);}
                    return 1;
                }))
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
                                                    : finalBound * 100 / finalTotal)
                                            + "%) in "
                                            + millis + "ms, ignored " + finalIgnored
                                            + ", phaseRelaxed " + CompositionSolver.phaseRelaxed()),
                                    false);
                            return 1;
                        }))
                .then(Commands.literal("reset").requires(source->source.hasPermission(2))
                        .executes(context -> resetBindings(context.getSource())))
                .then(Commands.literal("verify")
                        .executes(context -> verifyBindings(context.getSource())))
                .then(Commands.literal("dump")
                        .executes(context -> dumpBindings(context.getSource())))
                .then(Commands.literal("sanity")
                        .executes(context -> sanityBindings(context.getSource())))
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
                                            + " errors=" + rules.validate().size()),
                                    false);
                            return 1;
                        }))
                .then(Commands.literal("audit")
                        .executes(context -> {
                            Path file;
                            try {
                                file = context.getSource().getServer().getServerDirectory();
                            } catch (RuntimeException error) {
                                file = null;
                            }
                            BindingAudit.Report report = BindingAudit.run(context.getSource().getServer(), file);
                            final Path written = report.file();
                            context.getSource().sendSuccess(() -> Component.literal(
                                    "audit items=" + report.items() + " opaque=" + report.opaque() + " unknown="
                                            + report.unknown()
                                            + " long=" + report.longFormulas()
                                            + " noParts=" + report.emptyParts()
                                            + " massTagged=" + report.unstableMass()
                                            + " formUnknown=" + report.formUnknown()
                                            + " formViolation=" + report.formViolation()
                                            + " file=" + written),
                                    false);
                            context.getSource().sendSuccess(() -> Component.literal(
                                    "worst: " + String.join(", ", report.worst())), false);
                            return report.items();
                        })));
        root.then(Commands.literal("liquid")
                .executes(context -> placeLiquid(context.getSource(), ""))
                .then(Commands.argument("formula", StringArgumentType.word())
                        .executes(context -> placeLiquid(context.getSource(),
                                StringArgumentType.getString(context, "formula"))))
                .then(Commands.literal("cell")
                        .executes(context -> fillContentCell(context.getSource(), ""))
                        .then(Commands.argument("formula", StringArgumentType.word())
                                .executes(context -> fillContentCell(context.getSource(),
                                        StringArgumentType.getString(context, "formula"))))
                        .then(Commands.argument("pos",
                                BlockPosArgument.blockPos())
                                .executes(context -> fillContentCellAt(context.getSource(),
                                        BlockPosArgument.getBlockPos(context, "pos"), ""))
                                .then(Commands.argument("formula", StringArgumentType.word())
                                        .executes(context -> fillContentCellAt(context.getSource(),
                                                BlockPosArgument.getBlockPos(context,
                                                        "pos"),
                                                StringArgumentType.getString(context,
                                                        "formula"))))))
                .then(Commands.literal("layers")
                        .executes(context -> fillLiquidLayersAt(context.getSource(),
                                BlockPos.containing(context.getSource().getPosition())))
                        .then(Commands.argument("pos",
                                BlockPosArgument.blockPos())
                                .executes(context -> fillLiquidLayersAt(context.getSource(),
                                        BlockPosArgument.getBlockPos(context, "pos"))))));
        root.then(Commands.literal("fluidv1")
                .then(Commands.literal("demo")
                        .executes(context -> fluidV1Demo(context.getSource())))
                .then(Commands.literal("status")
                        .executes(context -> fluidV1Status(context.getSource())))
                .then(Commands.literal("enable")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> fluidV1Enable(context.getSource())))
                .then(Commands.literal("disable")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> fluidV1Disable(context.getSource())))
                .then(Commands.literal("clear")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> fluidV1Clear(context.getSource()))));
        root.then(Commands.literal("container")
                .then(Commands.literal("get")
                        .executes(context -> containerGet(context.getSource(),
                                containerTarget(context.getSource())))
                        .then(Commands.argument("pos",
                                BlockPosArgument.blockPos())
                                .executes(context -> containerGet(context.getSource(),
                                        BlockPosArgument.getBlockPos(context,
                                                "pos")))))
                .then(Commands.literal("set")
                        .executes(context -> containerSet(context.getSource(),
                                containerTarget(context.getSource())))
                        .then(Commands.argument("pos",
                                BlockPosArgument.blockPos())
                                .executes(context -> containerSet(context.getSource(),
                                        BlockPosArgument.getBlockPos(context,
                                                "pos")))))
                .then(Commands.literal("clear")
                        .executes(context -> containerClear(context.getSource(),
                                containerTarget(context.getSource())))
                        .then(Commands.argument("pos",
                                BlockPosArgument.blockPos())
                                .executes(context -> containerClear(context.getSource(),
                                        BlockPosArgument.getBlockPos(context,
                                                "pos"))))));
        root.then(Commands.literal("gas")
                .then(Commands.literal("clear")
                        .executes(context -> {
                            FieldManager.clearGas(context.getSource().getLevel());
                            context.getSource().sendSuccess(() -> Component.literal("gas cleared"), false);
                            return 1;
                        }))
                .then(Commands.literal("burst")
                        .then(Commands.argument("color", StringArgumentType.word())
                                .executes(context -> burstGas(context.getSource(),
                                        StringArgumentType.getString(context, "color"), 0.3))
                                .then(Commands.argument("density", DoubleArgumentType.doubleArg(0.05, 2.0))
                                        .executes(context -> burstGas(context.getSource(),
                                                StringArgumentType.getString(context, "color"),
                                                DoubleArgumentType.getDouble(context, "density"))))))
                .then(Commands.literal("formula")
                        .then(Commands.literal("auto")
                                .then(Commands.argument("amount", DoubleArgumentType.doubleArg(0.01, 400.0))
                                        .executes(context -> spawnGasFormulaAuto(context.getSource(),
                                                DoubleArgumentType.getDouble(context, "amount")))))
                        .then(Commands.argument("formula", StringArgumentType.word())
                                .executes(context -> spawnGasFormula(context.getSource(),
                                        StringArgumentType.getString(context, "formula"), 8.0))
                                .then(Commands.argument("amount", DoubleArgumentType.doubleArg(0.01, 400.0))
                                        .executes(context -> spawnGasFormula(context.getSource(),
                                                StringArgumentType.getString(context, "formula"),
                                                DoubleArgumentType.getDouble(context, "amount"))))))
                .then(Commands.literal("rooms")
                        .executes(context -> gasRooms(context.getSource(), 10))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(4, 16))
                                .executes(context -> gasRooms(context.getSource(),
                                        IntegerArgumentType.getInteger(context, "radius")))))
                .then(Commands.argument("color", StringArgumentType.word())
                        .executes(context -> spawnGas(context.getSource(),
                                StringArgumentType.getString(context, "color"), 48,
                                defaultDensity(StringArgumentType.getString(context, "color"))))
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 128))
                                .executes(context -> spawnGas(context.getSource(),
                                        StringArgumentType.getString(context, "color"),
                                        IntegerArgumentType.getInteger(context, "count"),
                                        defaultDensity(StringArgumentType.getString(context, "color"))))
                                .then(Commands.argument("density", DoubleArgumentType.doubleArg(0.05, 2.0))
                                        .executes(context -> spawnGas(context.getSource(),
                                                StringArgumentType.getString(context, "color"),
                                                IntegerArgumentType.getInteger(context, "count"),
                                                DoubleArgumentType.getDouble(context, "density")))))));
        root.then(Commands.literal("world")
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
                                            + " light=" + ambient.light()),
                                    false);
                            context.getSource().sendSuccess(() -> Component.literal(
                                    "solvent " + solvent.solvent().formula()
                                            + " melt=" + solvent.meltingPoint() + "K boil=" + solvent.boilingPoint()
                                            + "K activity=" + solvent.activity(ambient.temperature())),
                                    false);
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
                                            + " size=" + enclosure.width() + "x" + enclosure.height() + "x"
                                            + enclosure.depth()
                                            + " reactorSuitable=" + enclosure.suitableAsReactor()),
                                    false);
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
                                            + " P=" + Math.round(field.gasPressureAt(x, y, z) * 100) / 100.0
                                            + " bodies=" + field.bodyCount()
                                            + " " + field.bodySummary()
                                            + " particles=" + field.particleCount()),
                                    false);
                            return 1;
                        })));
        root.then(Commands.literal("science")
                .then(Commands.literal("table")
                        .executes(context -> printTable(context.getSource(), ElementTableHolder.get()))
                        .then(Commands.argument("seed", LongArgumentType.longArg())
                                .executes(context -> {
                                    long seed = LongArgumentType.getLong(context, "seed");
                                    ElementTable preview = ElementTableGenerator.generate(seed, ElesoraRules.law(),
                                            ElesoraRules.names());
                                    return printTable(context.getSource(), preview);
                                })))
                .then(Commands.literal("compounds")
                        .executes(context -> printCompounds(context.getSource(), ElementTableHolder.get()))
                        .then(Commands.argument("seed", LongArgumentType.longArg())
                                .executes(context -> {
                                    long seed = LongArgumentType.getLong(context, "seed");
                                    ElementTable preview = ElementTableGenerator.generate(seed, ElesoraRules.law(),
                                            ElesoraRules.names());
                                    return printCompounds(context.getSource(), preview);
                                })))
                .then(Commands.literal("thermo")
                        .executes(context -> printThermo(context.getSource(), ElementTableHolder.get()))
                        .then(Commands.argument("seed", LongArgumentType.longArg())
                                .executes(context -> {
                                    long seed = LongArgumentType.getLong(context, "seed");
                                    ElementTable preview = ElementTableGenerator.generate(seed, ElesoraRules.law(),
                                            ElesoraRules.names());
                                    return printThermo(context.getSource(), preview);
                                })))
                .then(Commands.literal("react")
                        .executes(context -> printReactions(context.getSource(), ElementTableHolder.get()))
                        .then(Commands.argument("seed", LongArgumentType.longArg())
                                .executes(context -> {
                                    long seed = LongArgumentType.getLong(context, "seed");
                                    ElementTable preview = ElementTableGenerator.generate(seed, ElesoraRules.law(),
                                            ElesoraRules.names());
                                    return printReactions(context.getSource(), preview);
                                }))));
        root.then(Commands.literal("item")
                .then(Commands.literal("potion")
                        .executes(context -> {
                            Map<ResourceLocation, PotionView.Variant> variants = PotionView.variants();
                            context.getSource().sendSuccess(() -> Component.literal(
                                    "potions: " + variants.size() + " variants "
                                            + PotionView.effectBuckets(variants)
                                            + " avg=" + Math.round(
                                                    PotionView.averageConcentration(variants) * 100) / 100.0),
                                    false);
                            context.getSource().sendSuccess(() -> Component.literal(
                                    "  e.g. " + PotionView.summary(variants)), false);
                            return 1;
                        }))
                .then(Commands.literal("defect")
                        .executes(context -> {
                            var player = context.getSource().getPlayer();
                            if (player == null) {
                                context.getSource().sendFailure(Component.literal("no player"));
                                return 0;
                            }
                            ItemStack stack = player.getMainHandItem();
                            if (stack.isEmpty()) {
                                context.getSource().sendFailure(Component.literal("empty hand"));
                                return 0;
                            }
                            DefectView.StackSpectrum spectrum = DefectView.spectrumOf(ElementTableHolder.get(), stack);
                            context.getSource().sendSuccess(() -> Component.literal(
                                    "defects enchant=" + spectrum.enchant()
                                            + " fatigue=" + spectrum.fatigue()
                                            + " order=" + Math.round(spectrum.order() * 100) / 100.0
                                            + " capacity=" + Math.round(spectrum.capacity() * 100) / 100.0),
                                    false);
                            return 1;
                        }))
                .then(Commands.literal("enchant")
                        .executes(context -> {
                            var player = context.getSource().getPlayer();
                            if (player == null) {
                                context.getSource().sendFailure(Component.literal("no player"));
                                return 0;
                            }
                            ItemStack stack = player.getMainHandItem();
                            if (stack.isEmpty()) {
                                context.getSource().sendFailure(Component.literal("empty hand"));
                                return 0;
                            }
                            EnchantRules rules = EnchantRules.Holder.current();
                            if (rules == null) {
                                context.getSource().sendFailure(Component.literal("enchant rules not loaded"));
                                return 0;
                            }
                            ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
                            EnchantView.Projection projection = EnchantView.of(stack, ElementTableHolder.get(),
                                    rules, StructureSpec.Holder.match(id));
                            context.getSource().sendSuccess(() -> Component.literal(
                                    "enchant target=" + projection.bindingTarget()
                                            + " levels=" + projection.levels()
                                            + " fatigue=" + projection.fatigue()
                                            + " capacity=" + Math.round(projection.capacity() * 100) / 100.0
                                            + " attributes=" + projection.attributes()),
                                    false);
                            return 1;
                        }))
                .then(Commands.literal("name")
                        .then(Commands.literal("set")
                                .then(Commands.argument("key", StringArgumentType.word())
                                        .then(Commands.argument("name", StringArgumentType.greedyString())
                                                .executes(context -> {
                                                    String key = StringArgumentType.getString(context, "key");
                                                    String name = StringArgumentType.getString(context, "name");
                                                    NameOverrideSavedData data = NameOverrideSavedData.getOrCreate(
                                                            context.getSource().getLevel(),
                                                            RulesReloadListener.contentHash());
                                                    data.set(key, name);
                                                    context.getSource().sendSuccess(() -> Component.literal(
                                                            "name " + key + "=" + name), false);
                                                    return 1;
                                                }))))
                        .then(Commands.literal("clear")
                                .then(Commands.argument("key", StringArgumentType.word())
                                        .executes(context -> {
                                            String key = StringArgumentType.getString(context, "key");
                                            NameOverrideSavedData data = NameOverrideSavedData.getOrCreate(
                                                    context.getSource().getLevel(),
                                                    RulesReloadListener.contentHash());
                                            data.clear(key);
                                            context.getSource().sendSuccess(() -> Component.literal(
                                                    "name " + key + " cleared"), false);
                                            return 1;
                                        })))
                        .then(Commands.literal("get")
                                .then(Commands.argument("key", StringArgumentType.word())
                                        .executes(context -> {
                                            String key = StringArgumentType.getString(context, "key");
                                            NamingRules naming = NamingRules.Holder.current();
                                            String value = NameOverrideSavedData.getOrCreate(
                                                    context.getSource().getLevel(),
                                                    RulesReloadListener.contentHash()).name(key);
                                            String shown = value == null
                                                    ? (naming == null ? key : naming.unknown())
                                                    : value;
                                            context.getSource().sendSuccess(() -> Component.literal(
                                                    "name " + key + "=" + shown), false);
                                            return 1;
                                        })))));
        root.then(Commands.literal("debug")
                .then(Commands.literal("scene")
                        .executes(context -> debugScene(context.getSource(),
                                BlockPos.containing(context.getSource().getPosition()), 6, false))
                        .then(Commands.literal("confirm")
                                .executes(context -> debugScene(context.getSource(),
                                        BlockPos.containing(context.getSource().getPosition()), 6, true))
                                .then(Commands.argument("pos",
                                        BlockPosArgument.blockPos())
                                        .executes(context -> debugScene(context.getSource(),
                                                BlockPosArgument.getBlockPos(context, "pos"), 6, true))
                                        .then(Commands.argument("radius",
                                                IntegerArgumentType.integer(2, 16))
                                                .executes(context -> debugScene(context.getSource(),
                                                        BlockPosArgument.getBlockPos(context,
                                                                "pos"),
                                                        IntegerArgumentType.getInteger(context,
                                                                "radius"),
                                                        true)))))
                        .then(Commands.argument("pos",
                                BlockPosArgument.blockPos())
                                .executes(context -> debugScene(context.getSource(),
                                        BlockPosArgument.getBlockPos(context, "pos"), 6, false))
                                .then(Commands.argument("radius",
                                        IntegerArgumentType.integer(2, 16))
                                        .executes(context -> debugScene(context.getSource(),
                                                BlockPosArgument.getBlockPos(context,
                                                        "pos"),
                                                IntegerArgumentType.getInteger(context,
                                                        "radius"),
                                                false))
                                        .then(Commands.literal("confirm")
                                                .executes(context -> debugScene(context.getSource(),
                                                        BlockPosArgument.getBlockPos(context,
                                                                "pos"),
                                                        IntegerArgumentType.getInteger(context,
                                                                "radius"),
                                                        true)))))));
        CommandMenu.register(dispatcher, root, Map.ofEntries(
                Map.entry("mvp", "inspect"),
                Map.entry("audit", "binding audit"),
                Map.entry("liquidcell", "liquid cell"),
                Map.entry("liquidlayers", "liquid layers"),
                Map.entry("ambient", "world ambient"),
                Map.entry("enclosure", "world enclosure"),
                Map.entry("field", "world field"),
                Map.entry("table", "science table"),
                Map.entry("compounds", "science compounds"),
                Map.entry("thermo", "science thermo"),
                Map.entry("react", "science react"),
                Map.entry("potion", "item potion"),
                Map.entry("defect", "item defect"),
                Map.entry("enchant", "item enchant"),
                Map.entry("name", "item name"),
                Map.entry("debugscene", "debug scene")));
    }

    public static void buildRecipeFamilies(MinecraftServer server) {
        FamilyUnion union = new FamilyUnion();
        List<MassFactors.Edge> edges = new ArrayList<>();
        for (ProjectionSpec projection : BindingRulesHolder.get().projections()) {
            if (!projection.shareBinding() || !projection.type().endsWith("_tag")) {
                continue;
            }
            TagKey<Item> key = TagKey.create(Registries.ITEM, ResourceLocation.parse(projection.tagId()));
            BuiltInRegistries.ITEM.getTag(key).ifPresent(set -> {
                ResourceLocation first = null;
                for (var holder : set) {
                    ResourceLocation id = BuiltInRegistries.ITEM.getKey(holder.value());
                    if (!projection.allows(id)) {
                        continue;
                    }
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

                var selfRef = ingredients.stream().anyMatch(ingredient -> Arrays.stream(ingredient.getItems())
                        .anyMatch(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(outId)));
                recipeOutputs.add(outId);
                for (var ingredient : ingredients) {
                    for (var stack : ingredient.getItems()) {
                        recipeInputs.add(BuiltInRegistries.ITEM.getKey(stack.getItem()));
                    }
                }
                if (selfRef)
                    continue;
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
                    edges.add(new MassFactors.Edge(outId, result.getCount(), inputIds, 1.0));
                }
            }
        }
        FamilyGraphHolder.set(groupRoots(union));
        MassFactorHolder.set(propagateMassFactors(edges));
        recipeOutputs.addAll(RecipeJsonHolder.outputs());
        recipeInputs.addAll(RecipeJsonHolder.inputs());
        RecipeIndexHolder.set(Set.copyOf(recipeOutputs), Set.copyOf(recipeInputs));
        // Calibrate only after the recipe index defines the obtainable population.
        FeatureRangesHolder.set(BindingSolver.computeFeatureRanges());
        BundleHolder.set(buildBundles(server));
        LOGGER.info("recipe families: {} items in {} groups, {} mass edges, json {} outputs / {} recipes",
                union.memberCount(), union.groups().size(), edges.size(),
                RecipeJsonHolder.outputs().size(), RecipeJsonHolder.recipes().size());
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
        FeatureStore.clear();
        SubstancePhase.clear();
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

    private static String foodSpread() {
        TagKey<Item> foods = TagKey.create(Registries.ITEM,
                ResourceLocation.fromNamespaceAndPath("c", "foods"));
        int total = 0;
        int derived = 0;
        Set<String> formulas = new HashSet<>();
        Set<String> baseFormulas = new HashSet<>();
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            if (!BuiltInRegistries.ITEM.get(id).builtInRegistryHolder().is(foods)) {
                continue;
            }
            Binding binding = BindingSolver.resolve(id);
            if (binding.opaque()) {
                continue;
            }
            total++;
            formulas.add(binding.formula());
            if (RecipeIndexHolder.isOutput(id)) {
                derived++;
            } else {
                baseFormulas.add(binding.formula());
            }
        }
        return total + " items (" + (total - derived) + " base, " + derived + " derived), "
                + formulas.size() + " formulas, base " + baseFormulas.size()
                + " " + baseFormulas.stream().limit(6).toList();
    }

    private static void syncBindingSnapshot(OnDatapackSyncEvent event) {
        MinecraftServer server = event.getPlayerList().getServer();
        FireworkServer.sync(server, event.getPlayer());
        ElementTable table = ElementTableHolder.get();
        if (Config.TOOLTIP_ENABLED.get()) {
            BindingSnapshotPayload payload = BindingSnapshotPayload.snapshot(server);
            if (event.getPlayer() != null) {
                PacketDistributor.sendToPlayer(event.getPlayer(), payload);
                warnStaleBinding(event.getPlayer());
            } else {
                for (ServerPlayer player : event.getPlayerList().getPlayers()) {
                    PacketDistributor.sendToPlayer(player, payload);
                    warnStaleBinding(player);
                }
            }
        }
        if (table != null) {
            ElementTablePayload elements = new ElementTablePayload(table);
            if (event.getPlayer() != null) {
                PacketDistributor.sendToPlayer(event.getPlayer(), elements);
            } else {
                for (ServerPlayer player : event.getPlayerList().getPlayers()) {
                    PacketDistributor.sendToPlayer(player, elements);
                }
            }
        }
    }

    private static void warnStaleBinding(ServerPlayer player) {
        if (SNAPSHOT_STALE) {
            player.sendSystemMessage(Component.translatable("elesora.binding.stale"));
        }
    }

    private static double defaultDensity(String color) {
        return switch (color.toLowerCase(Locale.ROOT)) {
            case "red" -> 0.20;
            case "purple" -> 0.15;
            case "cyan" -> 0.30;
            case "green" -> 0.35;
            case "yellow" -> 0.45;
            case "orange" -> 0.60;
            case "gray", "grey" -> 0.70;
            case "blue" -> 0.90;
            default -> 0.50;
        };
    }

    private static BlockPos containerTarget(CommandSourceStack source) {
        var player = source.getPlayer();
        if (player != null) {
            HitResult hit = player.pick(6.0, 1.0F, false);
            if (hit.getType() == HitResult.Type.BLOCK) {
                return ((BlockHitResult) hit).getBlockPos();
            }
        }
        return BlockPos.containing(source.getPosition());
    }

    private static int containerGet(CommandSourceStack source, BlockPos pos) {
        ServerLevel level = source.getLevel();
        if (!WorkstationContainer.supports(level, pos)) {
            source.sendFailure(Component.literal("block is not a resolved workstation at "
                    + pos.toShortString()));
            return 0;
        }
        String id = WorkstationContainer.spaceId(pos);
        ContentCell cell = WorkstationContainer.get(level, pos);
        ContainerKind kind = WorkstationContainer.kind(level, pos).orElse(ContainerKind.BARREL);
        Ambient ambient = AmbientSampler.sample(level, pos);
        ThermoSystem system = WorkstationContainer.system(level, pos, ambient, cell);
        double total = cell.totalMoles();
        source.sendSuccess(() -> Component.literal("container space=" + id
                + " kind=" + kind
                + " volume=" + Math.round(cell.volume() * 1000.0) / 1000.0
                + " moles=" + Math.round(total * 1000.0) / 1000.0
                + " species=" + cell.moles().size()
                + " temperature=" + Math.round(cell.temperature() * 100.0) / 100.0
                + " boundary=" + system.boundary()
                + " thermal=" + system.thermal()
                + " systemTemperature=" + Math.round(system.temperature() * 100.0) / 100.0
                + " systemPressure=" + Math.round(system.pressure() * 100.0) / 100.0
                + " systemVolume=" + system.volume()), false);
        return 1;
    }

    private static int containerSet(CommandSourceStack source, BlockPos pos) {
        var player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("no player"));
            return 0;
        }
        ItemStack stack = player.getMainHandItem();
        if (stack.isEmpty()) {
            source.sendFailure(Component.literal("empty hand"));
            return 0;
        }
        ContentCell cell = stack.get(ElesoraComponents.CONTENT_CELL.get());
        if (cell == null || cell.empty()) {
            source.sendFailure(Component.literal("held item has no content_cell component"));
            return 0;
        }
        if (!WorkstationContainer.set(source.getLevel(), pos, cell)) {
            source.sendFailure(Component.literal("block is not a resolved workstation at "
                    + pos.toShortString()));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("container set "
                + WorkstationContainer.spaceId(pos)
                + " volume=" + Math.round(cell.volume() * 1000.0) / 1000.0
                + " moles=" + Math.round(cell.totalMoles() * 1000.0) / 1000.0), false);
        return 1;
    }

    private static int containerClear(CommandSourceStack source, BlockPos pos) {
        if (!WorkstationContainer.clear(source.getLevel(), pos)) {
            source.sendFailure(Component.literal("no container at " + pos.toShortString()));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("container cleared "
                + WorkstationContainer.spaceId(pos)), false);
        return 1;
    }

    private static int fillContentCell(CommandSourceStack source, String formula) {
        return fillContentCellAt(source, BlockPos.containing(source.getPosition()), formula);
    }

    private static int fillContentCellAt(CommandSourceStack source, BlockPos pos, String formula) {
        ElementTable table = ElementTableHolder.get();
        ServerLevel level = source.getLevel();
        if (table == null) {
            source.sendFailure(Component.literal("no element table"));
            return 0;
        }
        if (!LiquidAccess.canHold(level, pos)) {
            source.sendFailure(Component.literal("block cannot hold liquid at "
                    + pos.toShortString()));
            return 0;
        }
        List<ElementCount> counts;
        try {
            counts = formula.isBlank() ? autoLiquidCounts(table) : GasFormula.parse(table, formula);
        } catch (IllegalArgumentException error) {
            source.sendFailure(Component.literal("bad formula: " + error.getMessage()));
            return 0;
        }
        double atoms = 0.0;
        for (ElementCount count : counts) {
            atoms += count.count();
        }
        String text = GasSubstance.of(table, counts)
                .formula();
        double rejected = LiquidAccess.add(level, pos,
                new CompositionData(text, counts), atoms, 1.0, LiquidAccess.ambient(level, pos));
        ContentCell cell = LiquidAccess.cell(level, pos);
        source.sendSuccess(() -> Component.literal("liquid cell " + text
                + " volume=" + Math.round(cell.volume() * 1000.0) / 1000.0
                + " species=" + cell.moles().size()
                + " rejected=" + Math.round(rejected * 1000.0) / 1000.0), false);
        return 1;
    }

    private static int debugScene(CommandSourceStack source, BlockPos center, int radius, boolean confirm) {
        int size = Math.max(2, Math.min(16, radius));
        if (!confirm) {
            source.sendFailure(Component.literal("debug scene is destructive: it clears liquids and "
                    + "overwrites blocks within " + size + " blocks of " + center.toShortString()
                    + "; re-run with 'confirm' to apply"));
            return 0;
        }
        ServerLevel level = source.getLevel();
        DebugSceneRules rules = DebugSceneRules.Holder.get();
        Block floorBlock = resolveBlock(rules.floor());
        Block wallBlock = resolveBlock(rules.wall());
        Block airBlock = resolveBlock(rules.air());
        Block containerBlock = resolveBlock(rules.container());
        if (floorBlock == null || wallBlock == null || airBlock == null || containerBlock == null) {
            source.sendFailure(Component.literal("debug scene rules reference unknown blocks"));
            return 0;
        }
        for (Map.Entry<BlockPos, ContentCell> entry : LiquidAccess.snapshot(level).entrySet()) {
            BlockPos candidate = entry.getKey();
            if (Math.abs(candidate.getX() - center.getX()) <= size
                    && Math.abs(candidate.getY() - center.getY()) <= size
                    && Math.abs(candidate.getZ() - center.getZ()) <= size) {
                LiquidAccess.put(level, candidate, ContentCell.EMPTY);
            }
        }
        int interior = Math.max(0, rules.interiorHeight());
        int wallHeight = Math.max(interior, rules.wallHeight());
        for (int x = -size; x <= size; x++) {
            for (int z = -size; z <= size; z++) {
                BlockPos floor = new BlockPos(center.getX() + x, center.getY() - 1,
                        center.getZ() + z);
                level.setBlock(floor, floorBlock.defaultBlockState(), 3);
                for (int y = 0; y <= interior; y++) {
                    level.setBlock(new BlockPos(center.getX() + x, center.getY() + y,
                            center.getZ() + z), airBlock.defaultBlockState(), 3);
                }
                if (Math.abs(x) == size || Math.abs(z) == size) {
                    for (int y = 0; y <= wallHeight; y++) {
                        level.setBlock(new BlockPos(center.getX() + x, center.getY() + y,
                                center.getZ() + z), wallBlock.defaultBlockState(), 3);
                    }
                }
                level.setBlock(new BlockPos(center.getX() + x, center.getY() + wallHeight + 1,
                        center.getZ() + z), wallBlock.defaultBlockState(), 3);
            }
        }
        BlockState containerState = containerBlock.defaultBlockState();
        if (rules.waterlogged() && containerState.hasProperty(
                BlockStateProperties.WATERLOGGED)) {
            containerState = containerState.setValue(
                    BlockStateProperties.WATERLOGGED,
                    true);
        }
        for (DebugSceneRules.Offset offset : rules.containers()) {
            level.setBlock(center.offset(offset.x(), offset.y(), offset.z()), containerState, 3);
        }
        fillLiquidLayersAt(source, center);
        source.sendSuccess(() -> Component.literal("debug scene at " + center.toShortString()
                + " radius " + size), false);
        return 1;
    }

    private static Block resolveBlock(String id) {
        ResourceLocation location = ResourceLocation.tryParse(id);
        return location == null ? null : BuiltInRegistries.BLOCK.get(location);
    }

    private static int fillLiquidLayersAt(CommandSourceStack source, BlockPos pos) {
        ElementTable table = ElementTableHolder.get();
        ServerLevel level = source.getLevel();
        if (table == null || table.elements().size() < 2) {
            source.sendFailure(Component.literal("element table too small"));
            return 0;
        }
        if (!LiquidAccess.canHold(level, pos)) {
            source.sendFailure(Component.literal("block cannot hold liquid at "
                    + pos.toShortString()));
            return 0;
        }
        var samples = LiquidDemoSamples.immisciblePair(table);
        if (samples.isEmpty()) {
            source.sendFailure(Component.literal("no immiscible element pair"));
            return 0;
        }
        List<ElementCount> firstCounts = samples.get().get(0);
        List<ElementCount> secondCounts = samples.get().get(1);
        LiquidAccess.put(level, pos, ContentCell.EMPTY);
        LiquidAccess.put(level, pos.above(), ContentCell.EMPTY);
        LiquidAccess.put(level, pos.below(), ContentCell.EMPTY);
        double cap = LiquidAccess.capacity(level, pos);
        double ambient = LiquidAccess.ambient(level, pos);
        LiquidAccess.add(level, pos,
                species(table, firstCounts), 2.0, cap * 0.5, ambient);
        LiquidAccess.add(level, pos,
                species(table, secondCounts), 2.0, cap * 0.5, ambient);
        ContentCell cell = LiquidAccess.cell(level, pos);
        int layers = LiquidLayers
                .of(table, cell).size();
        source.sendSuccess(() -> Component.literal("liquid layers species="
                + cell.moles().size() + " layers=" + layers
                + " volume=" + Math.round(cell.volume() * 1000.0) / 1000.0), false);
        return 1;
    }

    private static CompositionData species(ElementTable table,
            List<ElementCount> counts) {
        return new CompositionData(
                GasSubstance.of(table, counts).formula(),
                counts);
    }

    private static int placeLiquid(CommandSourceStack source, String formula) {
        ElementTable table = ElementTableHolder.get();
        if (table == null) {
            source.sendFailure(Component.literal("no element table"));
            return 0;
        }
        LiquidProperties properties = placeLiquidAt(source.getLevel(), BlockPos.containing(source.getPosition()), table,
                formula);
        if (properties == null) {
            source.sendFailure(Component.literal("bad formula: " + formula));
            return 0;
        }
        BlockPos pos = BlockPos.containing(source.getPosition());
        source.sendSuccess(() -> Component.literal("liquid density=" + properties.density()
                + " viscosity=" + properties.viscosity()
                + " motion=" + properties.motionScale()
                + " tint=#" + String.format(Locale.ROOT, "%06X", properties.tint())
                + " at " + pos.toShortString()), false);
        return 1;
    }

    private static int fluidV1Demo(CommandSourceStack source) {
        ElementTable table = ElementTableHolder.get();
        CompositionData water = WaterSpecies.fromRules();
        if (table == null || water.empty()) {
            source.sendFailure(Component.literal("no element table or water species"));
            return 0;
        }
        BlockPos center = BlockPos.containing(source.getPosition()).above(1);
        var scene = FluidDemoScene.build(source.getLevel(), center, table, water);
        source.sendSuccess(() -> Component.literal("fluid v1 demo at " + scene.center()
                + " layers=" + scene.layersPos() + " milk=" + scene.milkPos()
                + " lava=" + scene.lavaPos() + " notes=[" + String.join(", ", scene.notes()) + "]"), false);
        return 1;
    }

    private static int fluidV1Status(CommandSourceStack source) {
        FluidServerRuntime.Status status = FluidServerRuntime.status(source.getLevel());
        source.sendSuccess(() -> Component.literal("fluid v1 active=" + status.active()
                + " cells=" + status.cells()
                + " managed=" + status.managedCells()
                + " transaction=" + status.transactionId()
                + " ruleHash=" + status.ruleHash()), false);
        return status.active() ? 1 : 0;
    }

    private static int fluidV1Enable(CommandSourceStack source) {
        try {
            FluidServerRuntime.Status status = FluidServerRuntime.enable(source.getLevel());
            source.sendSuccess(() -> Component.literal("fluid v1 enabled: cells=" + status.cells()
                    + " transaction=" + status.transactionId()
                    + " ruleHash=" + status.ruleHash()), true);
            return 1;
        } catch (RuntimeException error) {
            source.sendFailure(Component.literal("fluid v1 refused: " + error.getMessage()));
            return 0;
        }
    }

    private static int fluidV1Disable(CommandSourceStack source) {
        boolean active = FluidServerRuntime.active(source.getLevel());
        FluidServerRuntime.disable(source.getLevel());
        source.sendSuccess(() -> Component.literal("fluid v1 active=" + active + " -> false"), true);
        return active ? 1 : 0;
    }

    private static int fluidV1Clear(CommandSourceStack source) {
        if (!FluidServerRuntime.active(source.getLevel())) {
            source.sendFailure(Component.literal("fluid v1 is not active"));
            return 0;
        }
        FluidServerRuntime.clear(source.getLevel());
        source.sendSuccess(() -> Component.literal("fluid v1 cleared"), true);
        return 1;
    }

    private static LiquidProperties placeLiquidAt(
            ServerLevel level, BlockPos pos, ElementTable table, String formula) {
        List<ElementCount> counts;
        try {
            counts = formula.isBlank() ? autoLiquidCounts(table) : GasFormula.parse(table, formula);
        } catch (IllegalArgumentException error) {
            return null;
        }
        String text = GasSubstance.of(table, counts).formula();
        LiquidProperties properties = LiquidProperties.of(table, counts);
        double ambient = LiquidAccess.ambient(level, pos);
        LiquidAccess.put(level, pos, ContentCell.EMPTY);
        LiquidAccess.add(level, pos, new CompositionData(text, counts), 1.0, 1.0, ambient);
        LOGGER.info("liquid placed: {} at {} density={} viscosity={} tint=#{}",
                text, pos.toShortString(), properties.density(), properties.viscosity(),
                String.format(Locale.ROOT, "%06X", properties.tint()));
        return properties;
    }

    private static List<ElementCount> autoLiquidCounts(ElementTable table) {
        if (table.elements().isEmpty()) {
            throw new IllegalArgumentException("empty element table");
        }
        StringBuilder text = new StringBuilder(table.elements().getFirst().symbol());
        if (table.elements().size() > 1) {
            text.append(table.elements().get(1).symbol());
        }
        return GasFormula.parse(table, text.toString());
    }

    private static int spawnGas(CommandSourceStack source, String color, int count, double density) {
        ServerLevel level = source.getLevel();
        Vec3 pos = source.getPosition();
        int rgb = parseColor(color);
        int accepted = 0;
        for (int i = 0; i < count; i++) {
            double ox = (level.random.nextDouble() - 0.5) * 1.2;
            double oy = (level.random.nextDouble() - 0.5) * 0.8 + 0.5;
            double oz = (level.random.nextDouble() - 0.5) * 1.2;
            if (FieldManager.injectGas(level, pos.x + ox, pos.y + oy, pos.z + oz, 0.8, 300.0, rgb, density)) {
                accepted++;
            }
        }
        return reportGas(source, accepted, count, 0.8);
    }

    private static int reportGas(CommandSourceStack source, int accepted, int requested, double share) {
        var message = Component.literal("gas " + accepted + "/" + requested + " moles=" + accepted * share);
        if (accepted == 0) {
            source.sendFailure(message);
        } else {
            source.sendSuccess(() -> message, false);
        }
        return accepted;
    }

    private static int spawnGasFormulaAuto(CommandSourceStack source, double amount) {
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            source.sendFailure(Component.literal("no element table"));
            return 0;
        }
        String formula = table.elements().get(0).symbol();
        if (table.elements().size() > 1) {
            formula = formula + table.elements().get(1).symbol();
        }
        return spawnGasFormula(source, formula, amount);
    }

    private static int spawnGasFormula(CommandSourceStack source, String formula, double amount) {
        ServerLevel level = source.getLevel();
        Vec3 pos = source.getPosition();
        int puffs = 8;
        double share = amount / puffs;
        try {
            GasFormula.parse(ElementTableHolder.get(), formula);
        } catch (IllegalArgumentException error) {
            source.sendFailure(Component.literal("bad formula: " + error.getMessage()));
            return 0;
        }
        int accepted = 0;
        for (int i = 0; i < puffs; i++) {
            double ox = (level.random.nextDouble() - 0.5) * 1.2;
            double oy = (level.random.nextDouble() - 0.5) * 0.8 + 0.5;
            double oz = (level.random.nextDouble() - 0.5) * 1.2;
            if (FieldManager.injectGas(level, pos.x + ox, pos.y + oy, pos.z + oz, formula, share, 300.0)) {
                accepted++;
            }
        }
        return reportGas(source, accepted, puffs, share);
    }

    private static int burstGas(CommandSourceStack source, String color, double density) {
        ServerLevel level = source.getLevel();
        Vec3 pos = source.getPosition();
        return reportGas(source, burstAt(level, pos.x, pos.y, pos.z, parseColor(color), density), 32, 2.5);
    }

    private static int burstAt(ServerLevel level, double x, double y, double z, int rgb, double density) {
        int accepted = 0;
        for (int i = 0; i < 32; i++) {
            double ox = (level.random.nextDouble() - 0.5);
            double oy = (level.random.nextDouble() - 0.5) * 0.6 + 0.5;
            double oz = (level.random.nextDouble() - 0.5);
            if (FieldManager.injectGas(level, x + ox, y + oy, z + oz, 2.5, 340.0, rgb, density)) {
                accepted++;
            }
        }
        return accepted;
    }

    private static int gasRooms(CommandSourceStack source, int radius) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("gas rooms needs a player"));
            return 0;
        }
        FieldState field = FieldManager.state(player.serverLevel());
        GasCompartmentGraph.Graph graph = field.compartments(player.blockPosition(), radius);
        var thermos = GasCompartmentGraph.thermos(graph, field.gasNodes());
        int contacts = field.gasContacts().size();
        source.sendSuccess(() -> Component.literal("compartments=" + graph.compartments().size()
                + " walls=" + graph.walls().size()
                + " gasContacts=" + contacts), false);
        for (int i = 0; i < Math.min(3, thermos.size()); i++) {
            var thermo = thermos.get(i);
            source.sendSuccess(() -> Component.literal("room " + thermo.compartment()
                    + " vol=" + thermo.system().volume()
                    + " P=" + Math.round(thermo.system().pressure() * 100) / 100.0
                    + " T=" + Math.round(thermo.system().temperature())), false);
        }
        return 1;
    }

    private static int parseColor(String color) {
        return switch (color.toLowerCase(Locale.ROOT)) {
            case "red" -> 0xD94B4B;
            case "blue" -> 0x4B6FD9;
            case "green" -> 0x4BD96A;
            case "white" -> 0xE8EEF5;
            case "purple" -> 0x9B4BD9;
            case "cyan" -> 0x4BD9D9;
            case "yellow" -> 0xE8D44B;
            case "orange" -> 0xE8894B;
            case "gray", "grey" -> 0x8A949E;
            default -> {
                String hex = color.startsWith("#") ? color.substring(1) : color;
                try {
                    yield 0xFF000000 | Integer.parseInt(hex, 16);
                } catch (NumberFormatException error) {
                    yield 0xB8C6D9;
                }
            }
        };
    }

    private static Map<ResourceLocation, OreView.OreSpec> applyOreBundles(MinecraftServer server) {
        Map<ResourceLocation, OreView.OreSpec> ores = OreView.collect(server);
        if (ores.isEmpty()) {
            return ores;
        }
        Map<ResourceLocation, Bundle> bundles = new HashMap<>(BundleHolder.all());
        int applied = 0;
        for (Map.Entry<ResourceLocation, OreView.OreSpec> entry : ores.entrySet()) {
            Bundle ore = bundles.get(entry.getKey());
            if (ore == null) {
                continue;
            }
            String gangue = ore.dominant();
            String mineralKey = SubstanceGroups.canonical(entry.getValue().mineral()).toString();
            if (gangue.equals(mineralKey)) {
                continue;
            }
            double grade = Math.max(0.02, Math.min(0.98, entry.getValue().grade()));
            bundles.put(entry.getKey(), Bundle.normalize(Map.of(
                    gangue, 1.0 - grade,
                    mineralKey, grade)));
            applied++;
        }
        BundleHolder.set(Map.copyOf(bundles));
        for (int pass = 0; pass < 2; pass++) {
            CompositionSolver.clear();
            BindingSolver.resetSources();
            warmBindings();
            LOGGER.info("ore phases pass {}: applied {}", pass, applied);
        }
        return ores;
    }

    private static void logTagGroups() {
        for (String path : List.of("minecraft:dirt", "minecraft:planks", "minecraft:wool",
                "minecraft:logs", "minecraft:copper_ores", "minecraft:swords", "minecraft:pickaxes",
                "minecraft:wooden_stairs", "minecraft:wool_carpets", "minecraft:leaves",
                "minecraft:saplings", "c:gems", "c:ingots", "c:raw_materials", "c:dyes", "c:rods")) {
            int split = path.indexOf(':');
            TagKey<Item> key = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(
                    path.substring(0, split), path.substring(split + 1)));
            var tag = BuiltInRegistries.ITEM.getTag(key);
            if (tag.isEmpty()) {
                continue;
            }
            Map<String, List<String>> groups = new LinkedHashMap<>();
            for (var holder : tag.get()) {
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(holder.value());
                Binding binding = BindingSolver.resolve(id);
                if (binding.opaque()) {
                    continue;
                }
                groups.computeIfAbsent(binding.formula(), formula -> new ArrayList<>())
                        .add(id.toString());
            }
            List<String> summary = new ArrayList<>();
            for (Map.Entry<String, List<String>> entry : groups.entrySet()) {
                List<String> members = entry.getValue();
                String sample = members.size() <= 4
                        ? String.join(",", members)
                        : members.getFirst() + "..." + members.size() + ")";
                summary.add(entry.getKey() + " " + sample);
            }
            LOGGER.info("binding tag {}: {} formulas {}", path, groups.size(), summary);
            List<String> yields = new ArrayList<>();
            for (List<String> members : groups.values()) {
                for (String member : members) {
                    if (yields.size() >= 4) {
                        break;
                    }
                    ResourceLocation memberId = ResourceLocation.parse(member);
                    yields.add(memberId.getPath() + "=" + SourceBlocks.yieldOf(memberId));
                }
            }
            LOGGER.info("  yields {}", yields);
            ResourceLocation first = null;
            for (List<String> ids : groups.values()) {
                if (!ids.isEmpty()) {
                    first = ResourceLocation.parse(ids.getFirst());
                    break;
                }
            }
            if (first != null) {
                List<String> edges = new ArrayList<>();
                for (RecipeGraph.Edge edge : RecipeGraph.edgesOf(first)) {
                    List<String> slots = new ArrayList<>();
                    for (RecipeGraph.Slot slot : edge.slots()) {
                        slots.add(slot.candidates().isEmpty() ? "-"
                                : slot.candidates().getFirst().getPath() + "x" + slot.candidates().size()
                                        + "=" + BindingSolver.resolve(slot.candidates().getFirst()).formula());
                    }
                    edges.add(edge.type().replace("minecraft:", "") + slots);
                }
                LOGGER.info("  first {} edges {}", first.getPath(), edges);
                if (ArtifactView.isArtifact(first)) {
                    LOGGER.info("  parts {} = {}", first.getPath(),
                            BindingSnapshotPayload.partsOf(first));
                }
            }
        }
    }

    private static void logAssemblies() {
        Map<String, Integer> kinds = new LinkedHashMap<>();
        List<String> samples = new ArrayList<>();
        int total = 0;
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            if (BindingSolver.ignored(id)) {
                continue;
            }
            List<AssemblyView.Part> parts = AssemblyView.parts(id);
            if (parts.isEmpty()) {
                continue;
            }
            total++;
            StringBuilder key = new StringBuilder();
            for (AssemblyView.Part part : parts) {
                if (!key.isEmpty()) {
                    key.append('+');
                }
                key.append(part.role());
            }
            kinds.merge(key.toString(), 1, Integer::sum);
            if (samples.size() < 5 && parts.size() > 1) {
                StringBuilder text = new StringBuilder(id.getPath()).append(" [");
                for (AssemblyView.Part part : parts) {
                    if (text.charAt(text.length() - 1) != '[') {
                        text.append(", ");
                    }
                    text.append(part.role()).append(':').append(part.formula());
                }
                samples.add(text.append(']').toString());
            }
        }
        LOGGER.info("assemblies: {} items, kinds {}, e.g. {}", total, kinds, samples);
    }

    private static void logDefects(ElementTable table) {
        Map<String, Integer> buckets = DefectView.distribution(table);
        LOGGER.info("defects: lattice order distribution {}, e.g. {}",
                buckets, DefectView.samples(table));
        LOGGER.info("defects: injection=enchant+wear, transfer=anvil, anneal=grindstone/repair");
    }

    private static void logPotions(ElementTable table) {
        Map<ResourceLocation, PotionView.Variant> variants = PotionView.variants();
        LOGGER.info("potions: {} variants {}, average concentration {}, e.g. {}",
                variants.size(), PotionView.effectBuckets(variants),
                Math.round(PotionView.averageConcentration(variants) * 100) / 100.0,
                PotionView.summary(variants));
    }

    private static void logOres(MinecraftServer server) {
        Map<ResourceLocation, OreView.OreSpec> specs = OreView.collectFrozen(server);
        double average = specs.values().stream().mapToDouble(OreView.OreSpec::grade).average().orElse(0.0);
        LOGGER.info("ores: {} extracted, average grade {}, e.g. {}",
                specs.size(), Math.round(average * 100) / 100.0, OreView.summary(specs));
        List<String> phases = specs.values().stream()
                .sorted((left, right) -> Double.compare(right.grade(), left.grade()))
                .limit(3)
                .map(spec -> spec.ore().getPath() + "=" + BundleHolder.bundleOf(spec.ore())
                        + " f=" + BindingSolver.resolve(spec.ore()).formula())
                .toList();
        LOGGER.info("ore bundles: {}", phases);
        LOGGER.info("ore rejected: {}", OreView.rejections());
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
        return bestDistance <= DEMAND_MAX_DISTANCE ? best : null;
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
        double[] pair = ranges.computeIfAbsent(axis, key -> new double[] { value, value });
        pair[0] = Math.min(pair[0], value);
        pair[1] = Math.max(pair[1], value);
    }

    private static void seedDeclaredBundles(Map<ResourceLocation, Bundle> bundles) {
        for (var entry : BindingRulesHolder.get().items().entrySet()) {
            String family = entry.getValue().family().isBlank()
                    ? entry.getKey().toString()
                    : entry.getValue().family();
            bundles.put(entry.getKey(), Bundle.of(family, 1.0));
            seedSubstance(family, entry.getKey());
        }
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            if (bundles.containsKey(id)) {
                continue;
            }
            String family = BindingSolver.projectionFamilyOf(id);
            if (family != null) {
                bundles.put(id, Bundle.of(family, 1.0));
                seedSubstance(family, id);
            }
        }
    }

    private static void seedSubstance(String substance, ResourceLocation id) {
        FeatureStore.put(substance, BindingSolver.normalizedFeatures(id));
        if (BindingSolver.observedPhase(id) == Phase.SOLID) {
            SubstancePhase.put(substance, Phase.SOLID);
        }
    }

    private static void seedMaterialBundles(Map<ResourceLocation, Bundle> bundles,
            Map<String, Map<String, Double>> profiles) {
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            if (bundles.containsKey(id) || RecipeIndexHolder.isOutput(id)) {
                continue;
            }
            MaterialKey.Key key = MaterialKey.of(id);
            Map<String, Double> profile = BindingSolver.targetsOf(id);
            if (!profile.isEmpty()) {
                profiles.putIfAbsent(key.id(), profile);
            }
            seedSubstance(key.id(), id);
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
            putProfile(profiles, key.id(), id);
            bundles.put(id, Bundle.of(key.id(), 1.0));
            seeded++;
        }
        return seeded;
    }

    private static int seedLootBundlesAsIs(Map<ResourceLocation, Bundle> bundles,
            Map<String, Map<String, Double>> profiles) {
        int seeded = 0;
        for (ResourceLocation world : LootSourceHolder.worldItems()) {
            if (bundles.containsKey(world)) {
                continue;
            }
            MaterialKey.Key key = MaterialKey.of(world);
            putProfile(profiles, key.id(), world);
            bundles.put(world, Bundle.of(key.id(), 1.0));
            seeded++;
        }
        return seeded;
    }

    private static int seedInputBundlesAsIs(Map<ResourceLocation, Bundle> bundles,
            Map<String, Map<String, Double>> profiles) {
        int seeded = 0;
        for (ResourceLocation ingredient : RecipeIndexHolder.inputs()) {
            if (bundles.containsKey(ingredient) || !BuiltInRegistries.ITEM.containsKey(ingredient)) {
                continue;
            }
            MaterialKey.Key key = MaterialKey.of(ingredient);
            putProfile(profiles, key.id(), ingredient);
            bundles.put(ingredient, Bundle.of(key.id(), 1.0));
            seeded++;
        }
        return seeded;
    }

    private static void putProfile(Map<String, Map<String, Double>> profiles, String key,
            ResourceLocation id) {
        Map<String, Double> profile = BindingSolver.targetsOf(id);
        if (!profile.isEmpty()) {
            profiles.putIfAbsent(key, profile);
        }
        seedSubstance(key, id);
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
        return RecipeGraph.staticResult(recipe, access);
    }

    private static Map<ResourceLocation, ResourceLocation> groupRoots(FamilyUnion union) {
        Map<ResourceLocation, List<ResourceLocation>> groups = new HashMap<>();
        for (var entry : union.snapshot().entrySet()) {
            groups.computeIfAbsent(entry.getValue(), key -> new ArrayList<>()).add(entry.getKey());
        }
        Map<ResourceLocation, ResourceLocation> result = new HashMap<>();
        for (var group : groups.values()) {
            group.sort(Comparator.naturalOrder());
            ResourceLocation representative = group.getFirst();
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

    private static int resetBindings(CommandSourceStack source) {
        ServerLevel level = source.getServer().getLevel(Level.OVERWORLD);
        ElementTable table = ElementTableHolder.get();
        if (level == null || table == null) {
            source.sendFailure(Component.literal("bindings reset needs a loaded world"));
            return 0;
        }
        Conservation.Report report;
        try {
            report = rebuildBindings(source.getServer());
        } catch (IllegalStateException error) {
            source.sendFailure(Component.literal(error.getMessage()));
            LOGGER.warn("binding reset rejected: {}", error.getMessage());
            return 0;
        }
        if (report == null) {
            source.sendFailure(Component.literal("bindings reset needs a loaded world"));
            return 0;
        }
        BindingSavedData saved = BindingSavedData.get(level);
        source.sendSuccess(() -> Component.literal("bindings reset: derived=" + report.derived()
                + " distinct=" + report.distinct() + " recipes=" + saved.recipes()
                + " fingerprint=" + saved.fingerprint()), true);
        return 1;
    }

    private static int verifyBindings(CommandSourceStack source) {
        ServerLevel level = source.getServer().getLevel(Level.OVERWORLD);
        ElementTable table = ElementTableHolder.get();
        if (level == null || table == null) {
            source.sendFailure(Component.literal("bindings verify needs a loaded world"));
            return 0;
        }
        BindingSavedData saved = BindingSavedData.get(level);
        long current = BindingSavedData.fingerprint(table, bindingConfigSalt());
        boolean match = saved.matches(table.seed(), current);
        int missing = 0;
        for (ResourceLocation id : saved.ids()) {
            if (!BuiltInRegistries.ITEM.containsKey(id)) {
                missing++;
            }
        }
        int missingFinal = missing;
        source.sendSuccess(() -> Component.literal("bindings verify: items=" + saved.compositions()
                + " parts=" + saved.parts() + " recipes=" + saved.recipes()
                + " seed=" + saved.seed() + " schema=" + saved.schema()
                + " match=" + match + " missingItems=" + missingFinal), false);
        if (!match) {
            source.sendSuccess(() -> Component.literal("  saved fingerprint=" + saved.fingerprint()
                    + " current=" + current + "; run /elesora bindings reset"), false);
        }
        return 1;
    }

    private static int sanityBindings(CommandSourceStack source) {
        BindingSanity.Report report = BindingSanity.run(source.getServer().getServerDirectory());
        source.sendSuccess(() -> Component.literal("bindings sanity: " + report.findings()
                + " findings " + report.categories() + " file=" + report.file()), false);
        for (String line : BindingSanity.preview(report.file(), 20)) {
            source.sendSuccess(() -> Component.literal("  " + line), false);
        }
        return 1;
    }

    private static int dumpBindings(CommandSourceStack source) {
        MinecraftServer server = source.getServer();
        Path directory = server.getServerDirectory();
        BindingDump.Report report = BindingDump.write(server, directory);
        Map<String, Integer> tabs = BindingDump.summary(report.file());
        source.sendSuccess(() -> Component.literal("bindings dump: items=" + report.items()
                + " tabs=" + report.tabs() + " opaque=" + report.opaque() + " unknown=" + report.unknown()
                + " mismatch=" + report.mismatch() + " file=" + report.file()), false);
        for (Map.Entry<String, Integer> entry : tabs.entrySet()) {
            source.sendSuccess(() -> Component.literal("  " + entry.getKey() + ": " + entry.getValue()), false);
        }
        return 1;
    }

    private static void reportBinding(CommandSourceStack source, ResourceLocation id) {
        Binding binding = BindingSolver.resolve(id);
        String status = statusText(binding, BindingSolver.ignoredReason(id));
        String assembly = AssemblyView.stoichiometry(id);
        String formula = assembly.isEmpty() ? binding.formula() : assembly;
        source.sendSuccess(() -> Component.literal(
                "binding " + id + " -> " + status), false);
        int color = ColorRules.colorOf(id);
        String colorText = color < 0 ? "-" : String.format("#%06X", color);
        double resistance = Domains.resistanceOf(id);
        String coatingText = String.format(Locale.ROOT,
                "resistance=%.2f barrier=%.3f", resistance, 1.0 / (1.0 + resistance));
        source.sendSuccess(() -> Component.literal(
                "  family=" + binding.family() + " formula=" + formula
                        + " color=" + colorText
                        + " coating=" + coatingText
                        + " mass=" + binding.mass()
                        + " volume=" + Math.round(VolumeModel.volumeOf(id) * 1000) / 1000.0
                        + " phase=" + (binding.phase() == null ? "-" : binding.phase())),
                false);
        source.sendSuccess(() -> Component.literal(
                "  composition: " + compositionText(binding)), false);
        source.sendSuccess(() -> Component.literal(
                "  evidence: " + (binding.projections().isEmpty()
                        ? "none"
                        : String.join(", ", binding.projections()))),
                false);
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
        for (Compound compound : compounds) {
            source.sendSuccess(() -> Component.literal(FormulaText.of(table, compound).getString()
                    + " [" + compound.graph().size() + "a/" + compound.graph().bonds().size() + "b]"
                    + " P" + compound.polarity()
                    + " C" + compound.cohesion()
                    + " E" + compound.energy()
                    + " M" + compound.mass()), false);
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
        for (Compound compound : compounds) {
            var phase = PhaseResolver.resolve(compound, rules.standardTemperature(), rules.standardPressure(), rules);
            double g = FreeEnergy.gibbs(compound, phase, rules.standardTemperature(), rules);
            source.sendSuccess(() -> Component.literal(FormulaText.of(table, compound).getString() + " " + phase
                    + " G=" + g + " H=" + FreeEnergy.enthalpy(compound, phase, rules)
                    + " S=" + FreeEnergy.entropy(compound, phase, rules)), false);
        }
        int mixtures = 0;
        double strongest = 0.0;
        String sample = "";
        for (var entry : BundleHolder.all().entrySet()) {
            var fractions = entry.getValue().fractions();
            if (fractions.size() < 2) {
                continue;
            }
            mixtures++;
            double entropy = FreeEnergy.mixingEntropy(fractions, rules);
            double gibbs = FreeEnergy.mixingGibbs(fractions, rules.standardTemperature(), rules);
            if (Math.abs(gibbs) >= Math.abs(strongest)) {
                strongest = gibbs;
                sample = entry.getKey().getPath() + " S=" + entropy + " dG=" + gibbs;
            }
        }
        String mixing = "mixing: " + mixtures + " mixtures, strongest " + sample;
        source.sendSuccess(() -> Component.literal(mixing), false);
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
                    ReactionEnvironment.fixed(
                            thermo.standardTemperature(), thermo.standardPressure()));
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
