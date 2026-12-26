package com.agsl.elesora.binding.compile;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.BiologyRules;
import com.agsl.elesora.binding.BiologyRulesHolder;
import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.VolumeModel;
import com.agsl.elesora.binding.biology.Biomass;
import com.agsl.elesora.binding.biology.OrganHolder;
import com.agsl.elesora.binding.biology.OrganSpec;
import com.agsl.elesora.binding.query.Binding;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class DropBiologyGameTests {
    private static final ResourceLocation BEEF = ResourceLocation.parse("minecraft:beef");
    private static final ResourceLocation REDSTONE = ResourceLocation.parse("minecraft:redstone");
    private static final ResourceLocation ENTITY = ResourceLocation.parse("elesora:entity_drop");
    private static final ResourceLocation WORLD = ResourceLocation.parse("elesora:world_loot");
    private static final ResourceLocation FLESH = ResourceLocation.parse("elesora:flesh");

    private DropBiologyGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void organicEntityDropResolvesThroughOrganBackboneAndEnvironment(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        BiologyRules rules = BiologyRulesHolder.get();
        List<OrganSpec> organs = OrganHolder.matches(BEEF, Set.of());
        if (organs.size() != 1 || !FLESH.equals(organs.getFirst().id())) {
            helper.fail("beef must hit exactly one flesh organ: " + organs);
            return;
        }
        Biomass.Composition biomass = Biomass.of(table, BEEF, Set.of(), null, null,
                VolumeModel.volumeOf(BEEF), rules);
        if (!biomass.resolved() || biomass.backbone() <= 0 || biomass.environment() == null) {
            helper.fail("biomass did not derive organ/backbone/environment: " + biomass);
            return;
        }
        List<ElementCount> derived = DropBiologySource.composition(BEEF);
        if (!biomass.counts().equals(derived)) {
            helper.fail("biology source did not derive biomass counts: " + derived);
            return;
        }
        var saved=CompositionStore.allIdentities();
        var savedBundles=com.agsl.elesora.binding.BundleComponentStore.all();
        CompositionStore.clear();
        try {
            Binding binding = compile(() -> BindingSolver.lootBinding(BEEF, ENTITY.toString()));
            if (binding.opaque() || !binding.projections().contains(ENTITY.toString())) {
                helper.fail("organic drop did not resolve through biology: " + binding);
                return;
            }
            String expected = CompositionSolver.formula(table, biomass.counts());
            if (!expected.equals(binding.formula())) {
                helper.fail("formula does not match derived biomass: " + binding.formula() + " vs " + expected);
                return;
            }
            if (!biomass.counts().equals(CompositionStore.get(BEEF))) {
                helper.fail("derived composition was not published: " + CompositionStore.get(BEEF));
                return;
            }
            if (!MassAudit.massPathsAgree(BEEF, binding)) {
                helper.fail("mass paths disagree for organic drop: " + binding.mass());
                return;
            }
        } finally {
            restore(saved,savedBundles);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void organicWorldLootRoutesThroughBiology(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        BiologyRules rules = BiologyRulesHolder.get();
        String expected = CompositionSolver.formula(table,
                Biomass.of(table, BEEF, Set.of(), null, null, VolumeModel.volumeOf(BEEF), rules).counts());
        Binding binding = BindingSolver.lootBinding(BEEF, WORLD.toString());
        if (binding.opaque() || !binding.projections().contains(WORLD.toString())) {
            helper.fail("world loot did not resolve through biology: " + binding);
            return;
        }
        if (!expected.equals(binding.formula())) {
            helper.fail("world loot formula does not match biomass: " + binding.formula());
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void inorganicDropFallsBackWithoutFabricatingBiomass(GameTestHelper helper) {
        if (!OrganHolder.matches(REDSTONE, Set.of()).isEmpty()) {
            helper.fail("redstone must not hit an organ");
            return;
        }
        List<ElementCount> derived = DropBiologySource.composition(REDSTONE);
        if (derived != null) {
            helper.fail("inorganic drop must not claim a biomass composition: " + derived);
            return;
        }
        Binding binding = BindingSolver.lootBinding(REDSTONE, ENTITY.toString());
        if (binding.opaque() || !binding.projections().contains(ENTITY.toString())) {
            helper.fail("inorganic drop did not resolve through its generic source: " + binding);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void repeatedBindingIsDeterministicAndConserves(GameTestHelper helper) {
        var saved=CompositionStore.allIdentities();
        var savedBundles=com.agsl.elesora.binding.BundleComponentStore.all();
        CompositionStore.clear();
        try {
            Binding first = compile(() -> BindingSolver.lootBinding(BEEF, ENTITY.toString()));
            List<ElementCount> counts = CompositionStore.get(BEEF);
            double mass = first.mass();
            CompositionStore.clear();
            Binding second = compile(() -> BindingSolver.lootBinding(BEEF, ENTITY.toString()));
            if (!first.formula().equals(second.formula()) || Math.abs(mass - second.mass()) > 0.0001) {
                helper.fail("repeated biology binding is not deterministic");
                return;
            }
            if (counts.isEmpty() || !counts.equals(CompositionStore.get(BEEF))) {
                helper.fail("composition changed between compilations");
                return;
            }
            Map<Integer, Integer> accumulated = new TreeMap<>();
            for (ElementCount count : counts) {
                accumulated.merge(count.elementIndex(), count.count(), Integer::sum);
            }
            if (!counts.equals(Conservation.reduceCounts(accumulated))) {
                helper.fail("derived counts are not conserved/reduced");
                return;
            }
            for (ElementCount count : counts) {
                if (count.count() <= 0) {
                    helper.fail("non-positive element count: " + count);
                    return;
                }
            }
            if (Math.abs(MassAudit.volumeMassOf(BEEF) - second.mass()) > 0.005) {
                helper.fail("mass does not match volume ledger: " + second.mass());
                return;
            }
        } finally {
            restore(saved,savedBundles);
        }
        helper.succeed();
    }

    @GameTest(template="empty",timeoutTicks=60)
    public static void wildPlantsAndTreeOrgansHaveSpeciesEnvironmentAndMaterialEvidence(GameTestHelper helper) {
        var plant=ResourceLocation.parse("elesora:plant_species");
        var organ=ResourceLocation.parse("elesora:biological_organ");
        var environment=ResourceLocation.parse("elesora:biological_environment");
        for(var pair:List.of(List.of("oak_leaves","oak_sapling","oak"),
                List.of("birch_leaves","birch_sapling","birch"),List.of("mangrove_leaves","mangrove_propagule","mangrove"),
                List.of("short_grass","tall_grass","grass"),List.of("fern","large_fern","fern"))) {
            var first=CompositionStore.identityOf(ResourceLocation.parse("minecraft:"+pair.get(0))).orElseThrow();
            var second=CompositionStore.identityOf(ResourceLocation.parse("minecraft:"+pair.get(1))).orElseThrow();
            var expected=new com.agsl.elesora.binding.trait.TraitValue.Symbol(ResourceLocation.parse("minecraft:"+pair.get(2)));
            helper.assertTrue(expected.equals(first.traits().values().get(plant)) && expected.equals(second.traits().values().get(plant)),"plant lineage differs: "+pair);
            helper.assertTrue(first.traits().values().containsKey(organ) && second.traits().values().containsKey(organ),"plant organ missing: "+pair);
        }
        for(var entry:Map.of("weeping_vines","nether","crimson_roots","nether","lily_pad","aquatic","seagrass","aquatic").entrySet()) {
            var id=ResourceLocation.parse("minecraft:"+entry.getKey());
            var identity=CompositionStore.identityOf(id).orElseThrow();
            helper.assertTrue(new com.agsl.elesora.binding.trait.TraitValue.Symbol(ResourceLocation.parse("elesora:"+entry.getValue())).equals(identity.traits().values().get(environment)) && identity.traits().values().containsKey(organ),"plant environmental source missing: "+id);
        }
        var oak=CompositionStore.identityOf(ResourceLocation.parse("minecraft:oak_leaves")).orElseThrow();
        var birch=CompositionStore.identityOf(ResourceLocation.parse("minecraft:birch_leaves")).orElseThrow();
        helper.assertTrue(!oak.equals(birch),"different tree species collapsed into the same binding");
        helper.succeed();
    }

    @GameTest(template="empty",timeoutTicks=60)
    public static void bambooPackingStripAndShapesShareSpeciesNotUnitQuantity(GameTestHelper helper) {
        var bamboo=ResourceLocation.parse("minecraft:bamboo");
        var original=CompositionStore.identityOf(bamboo).orElseThrow();
        for(String suffix:List.of("_block","_planks","_slab","_stairs","_mosaic","_mosaic_slab","_mosaic_stairs")) {
            var id=ResourceLocation.parse("minecraft:bamboo"+suffix);
            helper.assertTrue(original.equals(CompositionStore.identityOf(id).orElseThrow()),"bamboo matrix changed through "+id);
        }
        var block=ResourceLocation.parse("minecraft:bamboo_block");
        var stripped=ResourceLocation.parse("minecraft:stripped_bamboo_block");
        helper.assertTrue(original.equals(CompositionStore.identityOf(stripped).orElseThrow()),"stripping bamboo changed material identity");
        double stem=BindingSolver.resolve(bamboo).mass(),packed=BindingSolver.resolve(block).mass();
        double strippedMass=BindingSolver.resolve(stripped).mass(),planks=BindingSolver.resolve(ResourceLocation.parse("minecraft:bamboo_planks")).mass();
        helper.assertTrue(Math.abs(packed-stem*9)<0.06 && Math.abs(packed-strippedMass)<0.01
                && Math.abs(planks*2-packed)<0.02,"bamboo shape mass changed: "+stem+"/"+packed+"/"+strippedMass+"/"+planks);
        helper.succeed();
    }

    private static Binding compile(Supplier<Binding> action) {
        BindingCompile.begin();
        try {
            return action.get();
        } finally {
            BindingCompile.end();
        }
    }

    private static void restore(Map<ResourceLocation, com.agsl.elesora.binding.BindingIdentity> saved,Map<String,List<ElementCount>> bundles) {
        CompositionStore.clear();
        saved.forEach(CompositionStore::putIdentity);
        com.agsl.elesora.binding.BundleComponentStore.install(bundles);
    }
}
