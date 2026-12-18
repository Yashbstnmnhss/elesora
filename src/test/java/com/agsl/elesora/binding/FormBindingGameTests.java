package com.agsl.elesora.binding;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.compile.BindingSolver;
import com.agsl.elesora.binding.compile.Conservation;
import com.agsl.elesora.binding.form.FormProjection;
import com.agsl.elesora.binding.form.FormRules;
import com.agsl.elesora.binding.form.FormRulesHolder;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.platform.network.BindingSnapshotPayload;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class FormBindingGameTests {
    private FormBindingGameTests() {
    }

    private static void expect(GameTestHelper helper, String target, String form) {
        FormProjection.Result result = FormProjection.of(ResourceLocation.parse(target));
        if (result.status() != FormProjection.Status.OK
                || result.form() == null
                || !result.form().getPath().equals(form)) {
            helper.fail(target + " expected form " + form + " got " + result);
        }
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void dyePreservesWoolMaterialAndMass(GameTestHelper helper) {
        var white = ResourceLocation.parse("minecraft:white_wool");
        for (String color : List.of("cyan", "green", "blue", "red")) {
            var wool = ResourceLocation.parse("minecraft:" + color + "_wool");
            if (!CompositionStore.get(white).equals(CompositionStore.get(wool))
                    || BindingSolver.resolve(white).mass() != BindingSolver.resolve(wool).mass()) {
                helper.fail("dye changed the wool substrate " + wool);
                return;
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void reversiblePackingPreservesComposition(GameTestHelper helper) {
        var pairs = RecipeGraph.reversiblePacking();
        if (!pairs.containsKey(ResourceLocation.parse("minecraft:slime_block"))) {
            helper.fail("reversible storage recipes not detected");
            return;
        }
        for (var entry : pairs.entrySet()) {
            var packed = CompositionStore.get(entry.getKey());
            var unit = CompositionStore.get(entry.getValue());
            if (packed.isEmpty() || !packed.equals(unit)) {
                helper.fail("packing changed composition " + entry + " " + unit + " -> " + packed);
                return;
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void metalsKeepTheirIdentityAcrossForms(GameTestHelper helper) {
        List<String> formulas = new ArrayList<>();
        for (String metal : List.of("iron", "gold", "copper", "netherite")) {
            ResourceLocation ingot = ResourceLocation.parse("minecraft:" + metal + "_ingot");
            var binding = BindingSolver.resolve(ingot);
            String formula = binding.formula();
            if (formula.isEmpty() || formulas.contains(formula)) {
                helper.fail("duplicate or missing metal " + ingot + " " + formula);
                return;
            }
            formulas.add(formula);
            List<String> forms = new ArrayList<>(List.of(metal + "_block"));
            if (!metal.equals("netherite")) {
                String mineral = "minecraft:raw_" + metal;
                for (String prefix : List.of("", "deepslate_")) {
                    ResourceLocation ore = ResourceLocation.parse("minecraft:" + prefix + metal + "_ore");
                    var fractions = BindingSolver.resolve(ore).composition().fractions();
                    for (var element : CompositionStore.get(ingot)) {
                        if (CompositionStore.get(ore).stream().noneMatch(count ->
                                count.elementIndex() == element.elementIndex())) {
                            helper.fail("ore missing mineral element " + ore + " " + element);
                            return;
                        }
                    }
                    if (fractions.getOrDefault(mineral, 0.0) <= 0.0 || fractions.size() < 2) {
                        helper.fail("missing mineral or gangue " + ore + " " + fractions);
                        return;
                    }
                }
                forms.add("raw_" + metal);
                forms.add("raw_" + metal + "_block");
            }
            if (metal.equals("iron") || metal.equals("gold")) {
                forms.add(metal + "_nugget");
            }
            for (String form : forms) {
                ResourceLocation item = ResourceLocation.parse("minecraft:" + form);
                double ratio = form.endsWith("_block") ? 9.0 : form.endsWith("_nugget") ? 1.0 / 9.0 : 1.0;
                if (Math.abs(BindingSolver.resolve(item).mass() - binding.mass() * ratio) > 0.0051) {
                    helper.fail("metal mass mismatch " + item + " vs " + ingot);
                    return;
                }
                if (!CompositionStore.get(item).equals(CompositionStore.get(ingot))
                        || !BindingSolver.resolve(item).formula().equals(formula)) {
                    helper.fail("metal mismatch " + item + " " + BindingSolver.resolve(item).formula()
                            + " vs " + ingot + " " + formula);
                    return;
                }
            }
        }
        ResourceLocation alloy = ResourceLocation.parse("minecraft:netherite_ingot");
        if (!BindingSolver.resolve(alloy).composition().fractions().equals(AlloyHolder.bundleOf(alloy).fractions())) {
            helper.fail("alloy lost component fractions");
            return;
        }
        AlloySpec spec = AlloyHolder.byResult(alloy);
        var elements = new TreeMap<Integer, Integer>();
        for (var component : spec.components()) {
            for (var count : CompositionStore.get(component.item())) {
                elements.merge(count.elementIndex(), count.count() * component.count(), Integer::sum);
            }
        }
        if (!Conservation.reduceCounts(elements).equals(CompositionStore.get(alloy))) {
            helper.fail("alloy elements differ from final inputs " + elements + " vs " + CompositionStore.get(alloy));
            return;
        }
        var diamond = CompositionStore.get(ResourceLocation.parse("minecraft:diamond"));
        if (diamond.equals(CompositionStore.get(ResourceLocation.parse("minecraft:redstone")))) {
            helper.fail("distinct minerals collapsed into their gangue");
            return;
        }
        double inputMass = spec.mass(id -> BindingSolver.resolve(id).mass());
        if (Math.abs(inputMass - BindingSolver.resolve(alloy).mass()) > 0.0051) {
            helper.fail("alloy mass does not match ingredients");
            return;
        }
        ResourceLocation upgraded = ResourceLocation.parse("minecraft:netherite_pickaxe");
        var parts = PartLedger.partsOf(upgraded);
        if (parts.size() != 2 || !parts.contains(alloy)
                || !parts.contains(ResourceLocation.parse("minecraft:diamond_pickaxe"))) {
            helper.fail("unexpected smithing materials " + parts);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void formsAlignVanillaItemsAndBlocks(GameTestHelper helper) {
        expect(helper, "minecraft:iron_ingot", "ingot");
        expect(helper, "minecraft:gold_nugget", "nugget");
        expect(helper, "minecraft:glowstone_dust", "dust");
        expect(helper, "minecraft:diamond", "gem");
        expect(helper, "minecraft:raw_iron", "raw");
        expect(helper, "minecraft:stick", "rod");
        expect(helper, "minecraft:brick", "brick");
        expect(helper, "minecraft:amethyst_shard", "shard");
        expect(helper, "minecraft:oak_slab", "slab");
        expect(helper, "minecraft:oak_stairs", "stairs");
        expect(helper, "minecraft:cobblestone_wall", "wall");
        expect(helper, "minecraft:oak_fence", "fence");
        expect(helper, "minecraft:oak_fence_gate", "fence_gate");
        expect(helper, "minecraft:oak_door", "door");
        expect(helper, "minecraft:oak_trapdoor", "trapdoor");
        expect(helper, "minecraft:glass_pane", "pane");
        expect(helper, "minecraft:iron_bars", "bars");
        expect(helper, "minecraft:oak_log", "pillar");
        expect(helper, "minecraft:quartz_pillar", "pillar");
        expect(helper, "minecraft:amethyst_cluster", "cluster");
        expect(helper, "minecraft:white_carpet", "carpet");
        expect(helper, "minecraft:white_wool", "block");
        expect(helper, "minecraft:stone", "block");
        FormProjection.Result apple = FormProjection.of(ResourceLocation.parse("minecraft:apple"));
        if (!apple.unknown()) {
            helper.fail("apple should be form_unknown, got " + apple);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void woolAndCarpetShareMaterialButNotForm(GameTestHelper helper) {
        ResourceLocation wool = ResourceLocation.parse("minecraft:white_wool");
        ResourceLocation carpet = ResourceLocation.parse("minecraft:white_carpet");
        FormProjection.Result woolForm = FormProjection.of(wool);
        FormProjection.Result carpetForm = FormProjection.of(carpet);
        if (woolForm.form() == null || !woolForm.form().getPath().equals("block")) {
            helper.fail("wool form must be block: " + woolForm);
            return;
        }
        if (carpetForm.form() == null || !carpetForm.form().getPath().equals("carpet")) {
            helper.fail("carpet form must be carpet: " + carpetForm);
            return;
        }
        if (!BindingSolver.resolve(wool).formula().equals(BindingSolver.resolve(carpet).formula())) {
            helper.fail("wool and carpet should keep the same material composition");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void snapshotCarriesFormProjection(GameTestHelper helper) {
        BindingSnapshotPayload payload = BindingSnapshotPayload.snapshot(helper.getLevel().getServer());
        String form = null;
        for (BindingSnapshotPayload.Entry entry : payload.entries()) {
            if (entry.id().equals(ResourceLocation.parse("minecraft:iron_ingot"))) {
                form = entry.form();
                break;
            }
        }
        if (!"elesora:ingot".equals(form)) {
            helper.fail("snapshot iron_ingot form=" + form);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void placementMismatchIsViolation(GameTestHelper helper) {
        FormRules saved = FormRulesHolder.get();
        List<String> warnings = new ArrayList<>();
        FormRules synthetic = FormRules.load(JsonParser.parseString("""
                {
                  "forms": [
                    { "id": "elesora:block", "placement": "block",
                      "when": { "condition": "elesora:item_id", "id": "minecraft:iron_ingot" } }
                  ]
                }
                """), warnings::add);
        FormRulesHolder.set(synthetic);
        try {
            FormProjection.Result result = FormProjection.of(ResourceLocation.parse("minecraft:iron_ingot"));
            if (!result.violation()) {
                helper.fail("non-block item classified as block form must be a violation: " + result);
                return;
            }
            if (!warnings.isEmpty()) {
                helper.fail("synthetic form rules produced warnings: " + warnings);
                return;
            }
        } finally {
            FormRulesHolder.set(saved);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void blockItemPredicateOnlyMatchesBlockItems(GameTestHelper helper) {
        var condition = JsonParser.parseString("{\"condition\":\"elesora:block_item\"}");
        if (!Predicates.test(condition, ResourceLocation.parse("minecraft:stone"))) {
            helper.fail("block_item did not match stone");
            return;
        }
        if (Predicates.test(condition, ResourceLocation.parse("minecraft:iron_ingot"))) {
            helper.fail("block_item matched iron_ingot");
            return;
        }
        helper.succeed();
    }
}
