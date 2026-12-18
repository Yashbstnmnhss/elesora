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
        Map<ResourceLocation, List<ElementCount>> saved = CompositionStore.all();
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
            restore(saved);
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
    public static void inorganicDropUsesTraceWithoutFabricatingAnOrgan(GameTestHelper helper) {
        ElementTable table = ElementTableHolder.get();
        BiologyRules rules = BiologyRulesHolder.get();
        if (!OrganHolder.matches(REDSTONE, Set.of()).isEmpty()) {
            helper.fail("redstone must not hit an organ");
            return;
        }
        List<ElementCount> derived = DropBiologySource.composition(REDSTONE);
        if (derived == null || !derived.equals(Biomass.trace(table, rules))) {
            helper.fail("inorganic drop must use neutral trace: " + derived);
            return;
        }
        Binding binding = BindingSolver.lootBinding(REDSTONE, ENTITY.toString());
        String expected = CompositionSolver.formula(table, derived);
        if (binding.opaque() || !expected.equals(binding.formula())) {
            helper.fail("inorganic drop formula does not match trace: " + binding.formula());
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void repeatedBindingIsDeterministicAndConserves(GameTestHelper helper) {
        Map<ResourceLocation, List<ElementCount>> saved = CompositionStore.all();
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
            restore(saved);
        }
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

    private static void restore(Map<ResourceLocation, List<ElementCount>> saved) {
        CompositionStore.clear();
        saved.forEach(CompositionStore::put);
    }
}
