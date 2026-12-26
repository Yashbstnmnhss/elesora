package com.agsl.elesora.materialize.form;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CraftingWitness;
import com.agsl.elesora.binding.IngredientInventory;
import com.agsl.elesora.binding.compile.UnitCalibration;
import com.agsl.elesora.binding.query.WorldMassBasisSavedData;
import com.agsl.elesora.substance.element.ElementTableHolder;
import java.util.ArrayList;
import com.agsl.elesora.binding.trait.TraitValue;
import com.agsl.elesora.content.ElesoraComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class CraftingWitnessGameTests {
    private CraftingWitnessGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void actualWoodAlternativesProduceDifferentTypedWitness(GameTestHelper helper) {
        var first = craft(helper, List.of(new ItemStack(Items.OAK_PLANKS), new ItemStack(Items.OAK_PLANKS)), 1, 2);
        var second = craft(helper, List.of(new ItemStack(Items.BIRCH_PLANKS), new ItemStack(Items.BIRCH_PLANKS)), 1, 2);
        var mixed = craft(helper, List.of(new ItemStack(Items.OAK_PLANKS), new ItemStack(Items.BIRCH_PLANKS)), 1, 2);
        var a = first.get(ElesoraComponents.CRAFTING_WITNESS.get());
        var b = second.get(ElesoraComponents.CRAFTING_WITNESS.get());
        var c = mixed.get(ElesoraComponents.CRAFTING_WITNESS.get());
        if (a == null || b == null || c == null || !first.is(Items.STICK) || !second.is(Items.STICK)
                || !mixed.is(Items.STICK)) {
            helper.fail("Actual recipe inputs did not receive witness");
            return;
        }
        var key = ResourceLocation.parse("elesora:wood_species");
        helper.assertTrue(
                new TraitValue.Symbol(ResourceLocation.parse("minecraft:oak"))
                        .equals(a.inferredTraits().values().get(key)),
                "oak input witness did not infer oak");
        helper.assertTrue(
                new TraitValue.Symbol(ResourceLocation.parse("minecraft:birch"))
                        .equals(b.inferredTraits().values().get(key)),
                "birch input witness did not infer birch");
        helper.assertTrue(!c.inferredTraits().values().containsKey(key) && c.inputs().size() == 2,
                "mixed inputs fabricated a single wood type");
        helper.assertTrue(!first.has(ElesoraComponents.INGREDIENT_INVENTORY.get()),
                "uncalibrated recipe invented actual inventory");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void specialRecipeUsesActualInputsRatherThanAdvertisedResult(GameTestHelper helper) {
        var result = craft(helper, List.of(new ItemStack(Items.GUNPOWDER), new ItemStack(Items.RED_DYE)), 2, 1);
        var witness = result.get(ElesoraComponents.CRAFTING_WITNESS.get());
        helper.assertTrue(result.is(Items.FIREWORK_STAR) && witness != null, "special recipe witness absent");
        helper.assertTrue(
                witness.inputs().size() == 2
                        && witness.inputs().stream()
                                .anyMatch(part -> part.item().equals(ResourceLocation.parse("minecraft:gunpowder"))
                                        && part.evidence() == CraftingWitness.Evidence.REFERENCE
                                        && part.observations()
                                                .contains(new CraftingWitness.Observation("material_support",
                                                        "DECLARED_FUNCTIONAL_MODEL")))
                        && witness.inputs().stream()
                                .anyMatch(part -> part.item().equals(ResourceLocation.parse("minecraft:red_dye"))
                                        && part.evidence() != CraftingWitness.Evidence.UNKNOWN),
                "special recipe failed to distinguish observed and declared model sources");
        helper.assertTrue(!result.has(ElesoraComponents.INGREDIENT_INVENTORY.get()),
                "special recipe invented inventory from uncalibrated material");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void verifiedIronPackingAndUnpackingConserveOwnedPlusCalibratedInputs(GameTestHelper helper) {
        var level = helper.getLevel();
        var table = ElementTableHolder.get();
        var basis = WorldMassBasisSavedData.get(level).compatible(table).orElseThrow();
        var units = WorldFormUnits.get(level);
        var plain = new ItemStack(Items.IRON_INGOT);
        var proof = BindingFormCalibration.one(plain, table, basis, units).orElse(null);
        helper.assertTrue(proof != null, "independently calibrated iron ingot proof absent");
        if (proof == null)
            return;
        var identity = proof.proof().identity();
        var initial = new IngredientInventory(basis.basis().fingerprint(),
                List.of(new IngredientInventory.Part(proof.proof().item(), List.of(
                        new IngredientInventory.Entry(identity.species(), proof.quantity().unitMoles(),
                                identity.traits())))));
        var owned = plain.copy();
        owned.set(ElesoraComponents.INGREDIENT_INVENTORY.get(), initial);
        var ingredients = new ArrayList<ItemStack>();
        ingredients.add(owned);
        for (int i = 0; i < 8; i++)
            ingredients.add(plain.copy());
        var block = craft(helper, ingredients, 3, 3);
        var packed = block.get(ElesoraComponents.INGREDIENT_INVENTORY.get());
        helper.assertTrue(block.is(Items.IRON_BLOCK) && packed != null, "actual mixed owned/reference packing failed");
        if (packed == null)
            return;
        helper.assertTrue(UnitCalibration.inventoryMass(packed, 1, basis.basis()).orElseThrow().total()
                .equals(proof.quantity().unitMass().multiply(9)),
                "packing mass differs from nine independently anchored sources");
        var unpacked = craft(helper, List.of(block), 1, 1);
        helper.assertTrue(unpacked.is(Items.IRON_INGOT) && unpacked.getCount() == 9, "unpacking failed");
        var ledger = unpacked.get(ElesoraComponents.INGREDIENT_INVENTORY.get());
        helper.assertTrue(initial.equals(ledger), "unpacked per-item inventory or provenance changed");
        helper.assertTrue(ItemStack.isSameItemSameComponents(owned, unpacked),
                "equivalent owned ingots no longer stack");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void poolOnlyInventoryRetainsMassAndOriginThroughPackingAndStackSplit(GameTestHelper helper) {
        var level = helper.getLevel();
        var table = ElementTableHolder.get();
        var basis = WorldMassBasisSavedData.get(level).compatible(table).orElseThrow().basis();
        var origin = ResourceLocation.parse("elesora:uncharacterized_test_source");
        var mass = com.agsl.elesora.binding.compile.IngredientAllocation.Amount.of(7, 3);
        var inventory = new IngredientInventory(basis.fingerprint(), List.of(), List.of(
                new com.agsl.elesora.binding.compile.MassPool.Pool(basis.fingerprint(), origin, mass)));
        var input = new ArrayList<ItemStack>();
        for (int i = 0; i < 9; i++) {
            var item = new ItemStack(Items.IRON_INGOT);
            item.set(ElesoraComponents.INGREDIENT_INVENTORY.get(), inventory);
            input.add(item);
        }
        var packed = craft(helper, input, 3, 3);
        var ledger = packed.get(ElesoraComponents.INGREDIENT_INVENTORY.get());
        helper.assertTrue(
                ledger != null && ledger.parts().isEmpty() && ledger.poolMassPerItem().equals(mass.multiply(9)),
                "pool-only packing failed or created fake species");
        if (ledger == null)
            return;
        var unpacked = craft(helper, List.of(packed), 1, 1);
        helper.assertTrue(
                unpacked.getCount() == 9
                        && inventory.equals(unpacked.get(ElesoraComponents.INGREDIENT_INVENTORY.get())),
                "pool-only unpacking changed per-item mass or origin");
        var split = unpacked.split(4);
        helper.assertTrue(
                IngredientInventoryBalance.check(input, List.of(split, unpacked),
                        basis.fingerprint()) == IngredientInventoryBalance.Status.BALANCED,
                "real stack split lost or duplicated unresolved mass");
        helper.assertTrue(ItemStack.isSameItemSameComponents(split, unpacked),
                "equal pool-bearing parts cannot rejoin");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void tippedArrowsKeepActualPotionObservationWithoutInventingChemicalInventory(GameTestHelper helper) {
        var poison = net.minecraft.world.item.alchemy.PotionContents.createItemStack(Items.LINGERING_POTION,
                net.minecraft.world.item.alchemy.Potions.POISON);
        var speed = net.minecraft.world.item.alchemy.PotionContents.createItemStack(Items.LINGERING_POTION,
                net.minecraft.world.item.alchemy.Potions.SWIFTNESS);
        var arrows = new ArrayList<ItemStack>();
        for (int i = 0; i < 9; i++)
            arrows.add(new ItemStack(Items.ARROW));
        arrows.set(4, poison);
        var a = craft(helper, arrows, 3, 3);
        arrows.set(4, speed);
        var b = craft(helper, arrows, 3, 3);
        var wa = a.get(ElesoraComponents.CRAFTING_WITNESS.get());
        var wb = b.get(ElesoraComponents.CRAFTING_WITNESS.get());
        helper.assertTrue(a.is(Items.TIPPED_ARROW) && b.is(Items.TIPPED_ARROW) && wa != null && wb != null,
                "tipped arrow runtime witness missing");
        if (wa == null || wb == null)
            return;
        helper.assertTrue(wa.inputs().stream().anyMatch(r -> r.evidence() == CraftingWitness.Evidence.UNKNOWN
                && r.observations().stream()
                        .anyMatch(o -> o.key().equals("potion") && o.value().equals("minecraft:poison"))),
                "actual poison input was replaced by static default");
        helper.assertTrue(wa.outputObservations().stream().anyMatch(o -> o.value().equals("minecraft:poison"))
                && wb.outputObservations().stream().anyMatch(o -> o.value().equals("minecraft:swiftness")),
                "runtime potion variants collapsed");
        helper.assertTrue(
                !a.has(ElesoraComponents.INGREDIENT_INVENTORY.get())
                        && !b.has(ElesoraComponents.INGREDIENT_INVENTORY.get()),
                "effect state incorrectly became owned quantitative material");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void armorDyeRecordsActualRgbRatherThanAnAverageOfUncalibratedInputs(GameTestHelper helper) {
        var armor = craft(helper, List.of(new ItemStack(Items.LEATHER_CHESTPLATE), new ItemStack(Items.RED_DYE),
                new ItemStack(Items.BLUE_DYE)), 3, 1);
        var witness = armor.get(ElesoraComponents.CRAFTING_WITNESS.get());
        var dyed = armor.get(net.minecraft.core.component.DataComponents.DYED_COLOR);
        helper.assertTrue(armor.is(Items.LEATHER_CHESTPLATE) && witness != null && dyed != null,
                "actual armor dye witness absent");
        if (witness == null || dyed == null)
            return;
        var rgb = String.format(java.util.Locale.ROOT, "#%06X", dyed.rgb() & 0xFFFFFF);
        helper.assertTrue(witness.outputObservations().contains(new CraftingWitness.Observation("dyed_rgb", rgb)),
                "actual output RGB was not preserved");
        helper.assertTrue(!armor.has(ElesoraComponents.INGREDIENT_INVENTORY.get()),
                "uncalibrated dye invented quantities");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void templateReplicationRetainsNetDonorModelAndActualRecipeWitness(GameTestHelper helper) {
        var target = net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getKey(Items.SENTRY_ARMOR_TRIM_SMITHING_TEMPLATE);
        var copy = com.agsl.elesora.binding.RecipeGraph.replicas().get(target);
        helper.assertTrue(copy != null && com.agsl.elesora.binding.compile.ReplicaCompile.frozen(target),
                "recognized net replica lacks frozen composition");
        if (copy == null)
            return;
        helper.assertTrue(!com.agsl.elesora.binding.RecipeGraph.derived(target),
                "copy recipe became fake acquisition edge");
        var input = new ArrayList<ItemStack>();
        for (int i = 0; i < 9; i++)
            input.add(new ItemStack(Items.DIAMOND));
        input.set(1, new ItemStack(Items.SENTRY_ARMOR_TRIM_SMITHING_TEMPLATE));
        input.set(4, new ItemStack(Items.COBBLESTONE));
        var result = craft(helper, input, 3, 3);
        var witness = result.get(ElesoraComponents.CRAFTING_WITNESS.get());
        helper.assertTrue(
                result.is(Items.SENTRY_ARMOR_TRIM_SMITHING_TEMPLATE) && result.getCount() == 2 && witness != null,
                "actual two-copy recipe witness absent");
        if (witness == null)
            return;
        helper.assertTrue(witness.inputs().stream().anyMatch(r -> r.item().equals(target) && r.count() == 1),
                "actual copied original lost");
        helper.assertTrue(!result.has(ElesoraComponents.INGREDIENT_INVENTORY.get()),
                "uncalibrated replica was made owned");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void everyAvailableReciprocalAnchorConservesModeledInventory(GameTestHelper helper) {
        var level = helper.getLevel();
        var table = ElementTableHolder.get();
        var basis = WorldMassBasisSavedData.get(level).compatible(table).orElseThrow();
        var units = WorldFormUnits.get(level);
        var proofs = BindingFormCalibration.proofs(basis, units);
        int tested = 0;
        for (var entry : com.agsl.elesora.binding.RecipeGraph.reversiblePacking().entrySet()) {
            var packed = proofs.get(entry.getKey());
            var unit = proofs.get(entry.getValue());
            if (packed == null || unit == null)
                continue;
            int count = packed.moles() / unit.moles();
            int side = (int) Math.sqrt(count);
            helper.assertTrue(side * side == count && count <= 9 && count > 1,
                    "unexpected model packing ratio " + packed.item());
            var plain = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(unit.item()).getDefaultInstance();
            var inventory = new IngredientInventory(basis.basis().fingerprint(), List.of(
                    new IngredientInventory.Part(unit.item(),
                            List.of(new IngredientInventory.Entry(unit.identity().species(),
                                    com.agsl.elesora.binding.compile.IngredientAllocation.Amount.of(unit.moles(), 1),
                                    unit.identity().traits())))));
            var items = new ArrayList<ItemStack>();
            var owned = plain.copy();
            owned.set(ElesoraComponents.INGREDIENT_INVENTORY.get(), inventory);
            items.add(owned);
            for (int i = 1; i < count; i++)
                items.add(plain.copy());
            var block = craft(helper, items, side, side);
            helper.assertTrue(
                    net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(block.getItem()).equals(packed.item())
                            && block.has(ElesoraComponents.INGREDIENT_INVENTORY.get()),
                    "packing failed: " + packed.item());
            var result = craft(helper, List.of(block), 1, 1);
            helper.assertTrue(result.getCount() == count && result.is(plain.getItem()) &&
                    inventory.equals(result.get(ElesoraComponents.INGREDIENT_INVENTORY.get())),
                    "unpacking changed the ledger: " + packed.item());
            tested++;
        }
        helper.assertTrue(tested >= 3, "not enough independently anchored reversible material families");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void lootArmorMatrixUsesObservedRepairIngredientButDoesNotInventQuantity(GameTestHelper helper) {
        var registry = net.minecraft.core.registries.BuiltInRegistries.ITEM;
        for (var item : List.of(Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS,
                Items.CHAINMAIL_BOOTS,
                Items.IRON_HORSE_ARMOR, Items.GOLDEN_HORSE_ARMOR, Items.DIAMOND_HORSE_ARMOR)) {
            var id = registry.getKey(item);
            var evidence = com.agsl.elesora.binding.compile.ArmorMatrix.frozen(id).orElse(null);
            helper.assertTrue(evidence != null, "native armor material evidence absent: " + id);
            if (evidence == null)
                return;
            var view = com.agsl.elesora.binding.query.BindingView.capture();
            var parts = view.partIdentities(id, com.agsl.elesora.binding.view.ContainerView.NONE, true);
            helper.assertTrue(
                    parts.size() == 1 && parts.getFirst().witness()
                            && parts.getFirst().source().equals(evidence.repairSource().toString()),
                    "repair matrix misrepresented as whole owned armor: " + id);
            helper.assertTrue(!item.getDefaultInstance().has(ElesoraComponents.INGREDIENT_INVENTORY.get()),
                    "default loot armor invented owned quantity");
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void partialExperienceBottlePreservesKnownGlassAndUnknownPayload(GameTestHelper helper) {
        var registry = net.minecraft.core.registries.BuiltInRegistries.ITEM;
        var id = registry.getKey(Items.EXPERIENCE_BOTTLE);
        var content = com.agsl.elesora.binding.view.ContainerView.of(id);
        var binding = com.agsl.elesora.binding.compile.BindingSolver.resolve(id);
        helper.assertTrue(
                binding.opaque() && com.agsl.elesora.binding.view.ContainerContentSpec.uncharacterized(content),
                "uncharacterized payload incorrectly received material formula");
        var view = com.agsl.elesora.binding.query.BindingView.capture();
        var parts = view.partIdentities(id, content, false);
        helper.assertTrue(parts.size() == 2 && parts.getFirst().identity().isPresent()
                && parts.getFirst().source().equals(registry.getKey(Items.GLASS_BOTTLE).toString())
                && parts.getLast().identity().isEmpty() && view.identity(id).isEmpty(),
                "known glass or unknown payload was lost or combined");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void actualStewFlowersKeepDifferentEffectsAndReferenceIngredients(GameTestHelper helper) {
        var first = craft(helper, List.of(new ItemStack(Items.BOWL), new ItemStack(Items.RED_MUSHROOM),
                new ItemStack(Items.BROWN_MUSHROOM), new ItemStack(Items.DANDELION)), 2, 2);
        var second = craft(helper, List.of(new ItemStack(Items.BOWL), new ItemStack(Items.RED_MUSHROOM),
                new ItemStack(Items.BROWN_MUSHROOM), new ItemStack(Items.POPPY)), 2, 2);
        var a = first.get(ElesoraComponents.CRAFTING_WITNESS.get());
        var b = second.get(ElesoraComponents.CRAFTING_WITNESS.get());
        helper.assertTrue(first.is(Items.SUSPICIOUS_STEW) && second.is(Items.SUSPICIOUS_STEW)
                && a != null && b != null, "stew recipe actual witness absent");
        if (a == null || b == null)
            return;
        helper.assertTrue(a.outputObservations().stream().anyMatch(o -> o.key().equals("stew_effect"))
                && b.outputObservations().stream().anyMatch(o -> o.key().equals("stew_effect"))
                && !a.outputObservations().equals(b.outputObservations()), "distinct flower effect state collapsed");
        helper.assertTrue(
                a.inputs().stream().anyMatch(r -> r.item().equals(ResourceLocation.parse("minecraft:dandelion")))
                        && b.inputs().stream()
                                .anyMatch(r -> r.item().equals(ResourceLocation.parse("minecraft:poppy"))),
                "actual consumed flower references were lost");
        helper.assertTrue(!first.has(ElesoraComponents.INGREDIENT_INVENTORY.get()) &&
                !second.has(ElesoraComponents.INGREDIENT_INVENTORY.get()), "uncalibrated stew invented quantity");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void nativeAnimalBucketsPreserveLivingContentAndWaterSeparately(GameTestHelper helper) {
        var view = com.agsl.elesora.binding.query.BindingView.capture();
        var registry = net.minecraft.core.registries.BuiltInRegistries.ITEM;
        var living = ResourceLocation.parse("elesora:processing_state");
        var species = ResourceLocation.parse("elesora:biological_species");
        for (var item : List.of(Items.COD_BUCKET, Items.SALMON_BUCKET, Items.PUFFERFISH_BUCKET,
                Items.TROPICAL_FISH_BUCKET,
                Items.AXOLOTL_BUCKET, Items.TADPOLE_BUCKET)) {
            var id = registry.getKey(item);
            var content = com.agsl.elesora.binding.view.ContainerView.of(id);
            var parts = view.partIdentities(id, content, false);
            var body = parts.stream().filter(p -> p.role().equals("content") && p.identity().isPresent()).findFirst()
                    .orElse(null);
            helper.assertTrue(
                    body != null
                            && parts.stream()
                                    .anyMatch(p -> p.role().equals("shell") && p.source().equals("minecraft:bucket"))
                            && parts.stream()
                                    .anyMatch(p -> p.role().equals("additive_content") && p.identity().isPresent()
                                            && p.phase().orElse("").equals("LIQUID")),
                    "animal bucket shell, living body or liquid medium missing: " + id);
            if (body == null)
                return;
            var traits = body.identity().orElseThrow().traits().values();
            helper.assertTrue(new TraitValue.Symbol(ResourceLocation.parse("elesora:living")).equals(traits.get(living))
                    && traits.get(species) instanceof TraitValue.Symbol, "animal content flattened into meat: " + id);
            helper.assertTrue(!item.getDefaultInstance().has(ElesoraComponents.INGREDIENT_INVENTORY.get()),
                    "default animal bucket invented individual quantitative inventory");
        }
        var milk = registry.getKey(Items.MILK_BUCKET);
        var parts = view.partIdentities(milk, com.agsl.elesora.binding.view.ContainerView.of(milk), false);
        helper.assertTrue(parts.size() == 2 && parts.getFirst().source().equals("minecraft:bucket")
                && parts.getLast().source().equals("milk") && parts.getLast().identity().isPresent(),
                "vanilla milk carrier partition missing");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void clientSnapshotDistinguishesConstrainedProvisionalAndPartialMaterialEvidence(
            GameTestHelper helper) {
        var payload = com.agsl.elesora.platform.network.BindingSnapshotPayload.snapshot(helper.getLevel().getServer());
        var entries = new java.util.HashMap<ResourceLocation, com.agsl.elesora.platform.network.BindingSnapshotPayload.Entry>();
        payload.entries().forEach(entry -> entries.put(entry.id(), entry));
        var experience = entries.get(ResourceLocation.parse("minecraft:experience_bottle"));
        helper.assertTrue(experience != null && experience.materialEvidence().equals("PARTIAL_CONTAINER_REFERENCE")
                && experience.formula().isEmpty() && experience.counts().isEmpty()
                && experience.partIdentities().size() == 2, "client lost partial container evidence");
        var disabled = entries.get(ResourceLocation.parse("minecraft:bundle"));
        if (!helper.getLevel().enabledFeatures().contains(net.minecraft.world.flag.FeatureFlags.BUNDLE))
            helper.assertTrue(disabled != null
                    && disabled.materialEvidence().equals("FEATURE_DISABLED") && disabled.formula().isEmpty()
                    && disabled.counts().isEmpty(),
                    "disabled feature was mistaken for missing or known chemistry");
        var sample = entries.get(ResourceLocation.parse("elesora:compound_sample"));
        helper.assertTrue(sample != null && sample.materialEvidence().equals("UNRESOLVED") && sample.formula().isEmpty()
                && sample.counts().isEmpty(), "uncharacterized sample default omitted or fabricated formula");
        var record = entries.get(ResourceLocation.parse("minecraft:music_disc_cat"));
        helper.assertTrue(record != null && record.materialEvidence().equals("DECLARED_FUNCTIONAL_MODEL"),
                "uncharacterized recording carrier appears fully proven to client");
        var armor = entries.get(ResourceLocation.parse("minecraft:chainmail_helmet"));
        helper.assertTrue(armor != null && armor.materialEvidence().equals("REPAIR_MATRIX_ONLY"),
                "repair material mistaken for complete armor assembly");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void compiledMetalVariantsShareRefinedIdentityButNotRawIdentity(GameTestHelper helper) {
        var registry = net.minecraft.core.registries.BuiltInRegistries.ITEM;
        for (var family : List.of(
                List.of(Items.RAW_IRON, Items.RAW_IRON_BLOCK, Items.IRON_INGOT, Items.IRON_BLOCK, Items.IRON_NUGGET),
                List.of(Items.RAW_GOLD, Items.RAW_GOLD_BLOCK, Items.GOLD_INGOT, Items.GOLD_BLOCK, Items.GOLD_NUGGET),
                List.of(Items.RAW_COPPER, Items.RAW_COPPER_BLOCK, Items.COPPER_INGOT, Items.COPPER_BLOCK))) {
            var raw = com.agsl.elesora.binding.query.CompositionStore.identityOf(registry.getKey(family.get(0)))
                    .orElseThrow().species();
            var block = com.agsl.elesora.binding.query.CompositionStore.identityOf(registry.getKey(family.get(1)))
                    .orElseThrow().species();
            var refined = com.agsl.elesora.binding.query.CompositionStore.identityOf(registry.getKey(family.get(2)))
                    .orElseThrow().species();
            helper.assertTrue(raw.equals(block) && !raw.equals(refined),
                    "raw and refined identity collapsed or raw packing changed species");
            for (var item : family.subList(3, family.size())) {
                var variant = com.agsl.elesora.binding.query.CompositionStore.identityOf(registry.getKey(item))
                        .orElseThrow().species();
                helper.assertTrue(refined.equals(variant),
                        "refined physical form changed species: " + registry.getKey(item));
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void decoratedPotRecordsDirectionalSherds(GameTestHelper helper) {
        var e = ItemStack.EMPTY;
        var a = craft(helper, List.of(e, new ItemStack(Items.ANGLER_POTTERY_SHERD), e,
                new ItemStack(Items.BRICK), e, new ItemStack(Items.ARCHER_POTTERY_SHERD),
                e, new ItemStack(Items.BRICK), e), 3, 3);
        var b = craft(helper, List.of(e, new ItemStack(Items.ARCHER_POTTERY_SHERD), e,
                new ItemStack(Items.BRICK), e, new ItemStack(Items.ANGLER_POTTERY_SHERD),
                e, new ItemStack(Items.BRICK), e), 3, 3);
        var first = a.get(ElesoraComponents.CRAFTING_WITNESS.get());
        var second = b.get(ElesoraComponents.CRAFTING_WITNESS.get());
        helper.assertTrue(a.is(Items.DECORATED_POT) && b.is(Items.DECORATED_POT) && first != null && second != null,
                "pot recipe lacked observed witness");
        if (first == null || second == null)
            return;
        helper.assertTrue(first.outputObservations().stream().filter(o -> o.key().equals("pot_side")).count() == 4
                && !first.outputObservations().equals(second.outputObservations()), "distinct pot faces collapsed");
        helper.assertTrue(first.inputs().equals(second.inputs()), "same sherds produced different source identities");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void mapAndBookCopiesRetainActualMetadataAndBookRemainder(GameTestHelper helper) {
        var map = net.minecraft.world.item.MapItem.create(helper.getLevel(), 0, 0, (byte) 0, true, false);
        var cloned = craft(helper, List.of(map, new ItemStack(Items.MAP)), 2, 1);
        var mw = cloned.get(ElesoraComponents.CRAFTING_WITNESS.get());
        helper.assertTrue(cloned.is(Items.FILLED_MAP) && cloned.getCount() == 2 && mw != null
                && mw.outputObservations().stream().anyMatch(o -> o.key().equals("map_id")),
                "map copy lost mapped identity");
        var book = new ItemStack(Items.WRITTEN_BOOK);
        book.set(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT,
                new net.minecraft.world.item.component.WrittenBookContent(
                        net.minecraft.server.network.Filterable.passThrough("test"),
                        "test", 0, List.of(net.minecraft.server.network.Filterable
                                .passThrough(net.minecraft.network.chat.Component.literal("page"))),
                        true));
        var copy = craft(helper, List.of(book, new ItemStack(Items.WRITABLE_BOOK)), 2, 1);
        var bw = copy.get(ElesoraComponents.CRAFTING_WITNESS.get());
        helper.assertTrue(copy.is(Items.WRITTEN_BOOK) && bw != null, "book copy lost actual witness");
        if (bw == null)
            return;
        helper.assertTrue(bw.outputObservations().contains(new CraftingWitness.Observation("book_generation", "1"))
                && bw.returns().stream()
                        .anyMatch(r -> r.item().equals(ResourceLocation.parse("minecraft:written_book"))),
                "book generation or returned original lost");
        helper.assertTrue(!copy.has(ElesoraComponents.INGREDIENT_INVENTORY.get()), "copy invented material quantity");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void recoloringFilledContainerKeepsContentsAsUnknownMaterial(GameTestHelper helper) {
        var box = new ItemStack(Items.SHULKER_BOX);
        box.set(net.minecraft.core.component.DataComponents.CONTAINER,
                net.minecraft.world.item.component.ItemContainerContents
                        .fromItems(List.of(new ItemStack(Items.DIAMOND, 3))));
        var dyed = craft(helper, List.of(box, new ItemStack(Items.BLUE_DYE)), 2, 1);
        var witness = dyed.get(ElesoraComponents.CRAFTING_WITNESS.get());
        helper.assertTrue(dyed.is(Items.BLUE_SHULKER_BOX) && witness != null, "recolored box lost actual witness");
        if (witness == null)
            return;
        helper.assertTrue(witness.inputs().stream()
                .anyMatch(r -> r.item().equals(ResourceLocation.parse("minecraft:shulker_box"))
                        && r.evidence() == CraftingWitness.Evidence.UNKNOWN
                        && r.observations().stream().anyMatch(o -> o.key().equals("contained_stack")))
                && witness.outputObservations().stream().anyMatch(o -> o.value().equals("0|minecraft:diamond|count=3")),
                "filled shulker box was treated as empty or lost contents");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void repairRecordsActualWearWithoutClaimingConservedQuantity(GameTestHelper helper) {
        var first = new ItemStack(Items.IRON_PICKAXE);
        var second = new ItemStack(Items.IRON_PICKAXE);
        first.setDamageValue(200);
        second.setDamageValue(180);
        var result = craft(helper, List.of(first, second), 2, 1);
        var witness = result.get(ElesoraComponents.CRAFTING_WITNESS.get());
        helper.assertTrue(result.is(Items.IRON_PICKAXE) && witness != null, "repair lost witness");
        if (witness == null)
            return;
        helper.assertTrue(
                witness.inputs().size() == 2 && witness.outputObservations().contains(new CraftingWitness.Observation(
                        "durability", result.getDamageValue() + "/" + result.getMaxDamage())),
                "repair wear was omitted or collapsed");
        helper.assertTrue(!result.has(ElesoraComponents.INGREDIENT_INVENTORY.get()), "repair invented actual quantity");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void bannerDuplicationPreservesLayerAndReturnedOriginal(GameTestHelper helper) {
        var banner = new ItemStack(Items.WHITE_BANNER);
        var pattern = helper.getLevel().registryAccess()
                .registryOrThrow(net.minecraft.core.registries.Registries.BANNER_PATTERN)
                .getHolderOrThrow(net.minecraft.world.level.block.entity.BannerPatterns.CROSS);
        banner.set(net.minecraft.core.component.DataComponents.BANNER_PATTERNS,
                new net.minecraft.world.level.block.entity.BannerPatternLayers(
                        List.of(new net.minecraft.world.level.block.entity.BannerPatternLayers.Layer(
                                pattern, net.minecraft.world.item.DyeColor.BLUE))));
        var result = craft(helper, List.of(banner, new ItemStack(Items.WHITE_BANNER)), 2, 1);
        var witness = result.get(ElesoraComponents.CRAFTING_WITNESS.get());
        helper.assertTrue(result.is(Items.WHITE_BANNER) && witness != null, "banner copy lost witness");
        if (witness == null)
            return;
        helper.assertTrue(
                witness.outputObservations().stream()
                        .anyMatch(o -> o.key().equals("banner_layer") && o.value().endsWith("|blue"))
                        && witness.returns().stream().anyMatch(r -> r.evidence() == CraftingWitness.Evidence.UNKNOWN
                                && r.observations().stream().anyMatch(o -> o.key().equals("banner_layer"))),
                "banner's decoration or returned original was lost");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void observedSpecialVisualStateChangesWithActualNativeComponent(GameTestHelper helper) {
        var star = craft(helper, List.of(new ItemStack(Items.GUNPOWDER), new ItemStack(Items.RED_DYE)), 2, 1);
        var changed = craft(helper, List.of(star, new ItemStack(Items.BLUE_DYE)), 2, 1);
        var witness = changed.get(ElesoraComponents.CRAFTING_WITNESS.get());
        helper.assertTrue(
                witness != null && witness.outputObservations().stream().anyMatch(o -> o.key().equals("firework_fade"))
                        && witness.inputs().stream().anyMatch(
                                r -> r.observations().stream().anyMatch(o -> o.key().equals("firework_color"))),
                "native visual-state change did not retain actual previous color and new fading color");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void mapExtensionObservesPendingMapProcessing(GameTestHelper helper) {
        var map = net.minecraft.world.item.MapItem.create(helper.getLevel(), 0, 0, (byte) 0, true, false);
        var paper = new ItemStack(Items.PAPER);
        var result = craft(helper, List.of(paper, paper, paper, paper, map, paper, paper, paper, paper), 3, 3);
        var witness = result.get(ElesoraComponents.CRAFTING_WITNESS.get());
        helper.assertTrue(result.is(Items.FILLED_MAP) && witness != null && witness.outputObservations().stream()
                .anyMatch(o -> o.key().equals("map_processing")),
                "map scaling intent omitted from actual observations");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void acquisitionEvidenceDistinguishesReferenceUseAndDynamicInstance(GameTestHelper helper) {
        var sample = com.agsl.elesora.binding.MaterialEvidenceAudit.inspect(
                ResourceLocation.parse("elesora:compound_sample"),
                java.util.Set.of(), java.util.Map.of());
        var star = com.agsl.elesora.binding.MaterialEvidenceAudit.inspect(
                ResourceLocation.parse("minecraft:firework_star"),
                java.util.Set.of(), java.util.Map.of());
        var fragment = com.agsl.elesora.binding.MaterialEvidenceAudit.inspect(
                ResourceLocation.parse("minecraft:disc_fragment_5"),
                java.util.Set.of(), java.util.Map.of());
        helper.assertTrue(sample.observations().contains("unresolved_reason:instance-component-identity")
                && star.observations().contains("unresolved_reason:dynamic-recipe-output")
                && star.origins().stream().anyMatch(o -> o.startsWith("dynamic_recipe:")),
                "dynamic sample or output confused with acquisition failure");
        helper.assertTrue(
                fragment.support() == com.agsl.elesora.binding.MaterialEvidenceAudit.Support.DECLARED_FUNCTIONAL_MODEL
                        && fragment.observations().stream()
                                .anyMatch(o -> o.startsWith("recipe_use:minecraft:music_disc_5:")
                                        && o.contains("exact_slots=9")),
                "record fragment's actual use missing or treated as proven material");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void potWithOwnedMaterialsConservesTheirExactInventory(GameTestHelper helper) {
        var level = helper.getLevel();
        var table = ElementTableHolder.get();
        var basis = WorldMassBasisSavedData.get(level).compatible(table).orElseThrow().basis();
        var id = ResourceLocation.parse("minecraft:brick");
        var identity = com.agsl.elesora.binding.query.CompositionStore.identityOf(id).orElseThrow();
        var amount = com.agsl.elesora.binding.compile.IngredientAllocation.Amount.of(2, 3);
        var ledger = new IngredientInventory(basis.fingerprint(), List.of(new IngredientInventory.Part(id,
                List.of(new IngredientInventory.Entry(identity.species(), amount, identity.traits())))));
        var brick = new ItemStack(Items.BRICK);
        brick.set(ElesoraComponents.INGREDIENT_INVENTORY.get(), ledger);
        var e = ItemStack.EMPTY;
        var pot = craft(helper, List.of(e, brick.copy(), e, brick.copy(), e, brick.copy(), e, brick.copy(), e), 3, 3);
        var produced = pot.get(ElesoraComponents.INGREDIENT_INVENTORY.get());
        helper.assertTrue(pot.is(Items.DECORATED_POT) && produced != null,
                "owned four-face assembly was not materialized");
        if (produced == null)
            return;
        helper.assertTrue(UnitCalibration.inventoryMass(produced, 1, basis).orElseThrow().total()
                .equals(UnitCalibration.inventoryMass(ledger, 4, basis).orElseThrow().total()),
                "pot did not conserve four owned inputs");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void shieldDecorationRecordsActualBannerBaseColor(GameTestHelper helper) {
        var result = craft(helper, List.of(new ItemStack(Items.SHIELD), new ItemStack(Items.RED_BANNER)), 2, 1);
        var witness = result.get(ElesoraComponents.CRAFTING_WITNESS.get());
        helper.assertTrue(result.is(Items.SHIELD) && witness != null && witness.outputObservations().contains(
                new CraftingWitness.Observation("base_color", "red")), "actual shield color was omitted");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void nativeSpecialVisualCarrierRecordsActualComponent(GameTestHelper helper) {
        var star = craft(helper, List.of(new ItemStack(Items.GUNPOWDER), new ItemStack(Items.RED_DYE)), 2, 1);
        var carrier = craft(helper, List.of(new ItemStack(Items.PAPER), new ItemStack(Items.GUNPOWDER), star), 3, 1);
        var witness = carrier.get(ElesoraComponents.CRAFTING_WITNESS.get());
        helper.assertTrue(carrier.is(Items.FIREWORK_ROCKET) && witness != null
                && witness.outputObservations().stream().anyMatch(o -> o.key().equals("firework_visual"))
                && witness.outputObservations().stream().anyMatch(o -> o.key().equals("firework_color")),
                "native visual carrier lost actual component observations");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void observedLootDurabilityConstrainsActualWorldMaterial(GameTestHelper helper) {
        var id = ResourceLocation.parse("minecraft:trident");
        var table = ElementTableHolder.get();
        var evidence = com.agsl.elesora.binding.compile.ObservedDurabilityCompile.frozen(table, id).orElseThrow();
        var material = com.agsl.elesora.binding.MaterialEvidenceAudit.inspect(id, java.util.Set.of(),
                java.util.Map.of());
        helper.assertTrue(evidence.durability() == Items.TRIDENT.getDefaultInstance().getMaxDamage()
                && evidence.targets().keySet().equals(java.util.Set.of("cohesion", "valence"))
                && material
                        .support() == com.agsl.elesora.binding.MaterialEvidenceAudit.Support.OBSERVED_DURABILITY_MODEL,
                "native durability was ignored or missing properties were invented");
        helper.assertTrue(!com.agsl.elesora.binding.query.CompositionStore.get(id).equals(
                com.agsl.elesora.binding.query.CompositionStore
                        .get(ResourceLocation.parse("minecraft:music_disc_cat"))),
                "durability-constrained loot collapsed into unconstrained default carrier");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void luminousAssemblyConstrainsTheUncharacterizedCentralMaterial(GameTestHelper helper) {
        var table = ElementTableHolder.get();
        var id = ResourceLocation.parse("minecraft:heart_of_the_sea");
        var evidence = com.agsl.elesora.binding.compile.ObservedLuminousAssemblyCompile.frozen(table, id).orElseThrow();
        helper.assertTrue(evidence.output().equals(ResourceLocation.parse("minecraft:conduit")) && evidence.light() > 0
                && evidence.independentInputs().equals(List.of(ResourceLocation.parse("minecraft:nautilus_shell"))),
                "actual passive light and independently modeled shell did not constrain unique material");
        var all = com.agsl.elesora.binding.MaterialEvidenceAudit.inspectAll(java.util.Set.of(), java.util.Map.of());
        helper.assertTrue(
                all.get(id)
                        .support() == com.agsl.elesora.binding.MaterialEvidenceAudit.Support.OBSERVED_LUMINOUS_ASSEMBLY,
                "luminous assembly source was not recognized");
        helper.assertTrue(
                all.get(ResourceLocation.parse("minecraft:music_disc_5"))
                        .support() == com.agsl.elesora.binding.MaterialEvidenceAudit.Support.RECIPE_FUNCTIONAL_MODEL,
                "functional recording fragment incorrectly certified its derived recording carrier");
        for (var material : List.of("raw_iron", "raw_gold", "raw_copper", "raw_iron_block", "raw_gold_block",
                "raw_copper_block")) {
            helper.assertTrue(
                    all.get(ResourceLocation.parse("minecraft:" + material))
                            .support() != com.agsl.elesora.binding.MaterialEvidenceAudit.Support.PROVISIONAL_DEPENDENCY,
                    "independently declared ore lineage incorrectly treated as unanchored packing cycle");
        }
        var payload = com.agsl.elesora.platform.network.BindingSnapshotPayload.snapshot(helper.getLevel().getServer());
        helper.assertTrue(
                payload.entries().stream().anyMatch(e -> e.id().equals(ResourceLocation.parse("minecraft:music_disc_5"))
                        && e.materialEvidence().equals("RECIPE_FUNCTIONAL_MODEL")),
                "client did not receive transitive material model evidence");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void staticRecipeRetainsDeclaredMaterialWithoutAssertingActualQuantity(GameTestHelper helper) {
        var fragments = new ArrayList<ItemStack>();
        for (int i = 0; i < 9; i++)
            fragments.add(new ItemStack(Items.DISC_FRAGMENT_5));
        var disc = craft(helper, fragments, 3, 3);
        var witness = disc.get(ElesoraComponents.CRAFTING_WITNESS.get());
        helper.assertTrue(disc.is(Items.MUSIC_DISC_5) && witness != null && witness.inputs().size() == 1,
                "ordinary exact recipe omitted uncertain source witness");
        if (witness == null)
            return;
        var source = witness.inputs().getFirst();
        helper.assertTrue(
                source.count() == 9 && source.evidence() == CraftingWitness.Evidence.REFERENCE
                        && source.identity().isPresent()
                        && source.observations().contains(
                                new CraftingWitness.Observation("material_support", "DECLARED_FUNCTIONAL_MODEL")),
                "provisional fragments were elevated to actual chemical identity");
        helper.assertTrue(
                witness.outputObservations()
                        .contains(new CraftingWitness.Observation("material_support", "RECIPE_FUNCTIONAL_MODEL"))
                        && !disc.has(ElesoraComponents.INGREDIENT_INVENTORY.get()),
                "ordinary derived item was incorrectly certified");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void nativeStorageReportsActualContentsSeparatelyFromShell(GameTestHelper helper) {
        var bundle = new ItemStack(Items.BUNDLE);
        bundle.set(net.minecraft.core.component.DataComponents.BUNDLE_CONTENTS,
                new net.minecraft.world.item.component.BundleContents(
                        List.of(new ItemStack(Items.RABBIT_HIDE, 3), new ItemStack(Items.STRING, 2))));
        var contents = com.agsl.elesora.binding.query.NativeStorageContents.of(bundle);
        helper.assertTrue(contents.size() == 2 && contents.stream().anyMatch(e -> e.kind().equals("bundle")
                && e.item().equals(ResourceLocation.parse("minecraft:rabbit_hide")) && e.count() == 3),
                "native bundle inventory omitted");
        var box = new ItemStack(Items.SHULKER_BOX);
        box.set(net.minecraft.core.component.DataComponents.CONTAINER,
                net.minecraft.world.item.component.ItemContainerContents.fromItems(
                        List.of(bundle, new ItemStack(Items.DIAMOND, 2))));
        var stored = com.agsl.elesora.binding.query.NativeStorageContents.of(box);
        helper.assertTrue(stored.size() == 2 && stored.stream().anyMatch(e -> e.kind().equals("container")
                && e.item().equals(ResourceLocation.parse("minecraft:bundle"))), "nested storage flattened or lost");
        helper.assertTrue(
                com.agsl.elesora.binding.query.NativeStorageContents.of(new ItemStack(Items.BUNDLE)).isEmpty(),
                "empty storage invented contents");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void declaredPrototypesResolveAllAssignedLootAndPreserveAssemblyModelEvidence(GameTestHelper helper) {
        var all = com.agsl.elesora.binding.MaterialEvidenceAudit.snapshot(helper.getLevel().getServer());
        long roots = all.values().stream().filter(
                e -> e.support() == com.agsl.elesora.binding.MaterialEvidenceAudit.Support.DECLARED_FUNCTIONAL_MODEL)
                .count();
        helper.assertTrue(roots == 26, "not all declared root models resolved: " + roots);
        var models = new java.util.HashSet<String>();
        for (var e : all.values()) {
            if (e.support() != com.agsl.elesora.binding.MaterialEvidenceAudit.Support.DECLARED_FUNCTIONAL_MODEL)
                continue;
            var model = com.agsl.elesora.binding.compile.FunctionalMaterialCompile
                    .frozen(ElementTableHolder.get(), e.item()).orElseThrow();
            models.add(model.counts().toString());
            helper.assertTrue(!model.counts().isEmpty() && model.counts().size() <= 3, "invalid prototype composition");
        }
        helper.assertTrue(models.size() > 1, "all prototypes collapsed into one default composition");
        for (var name : List.of("splash_potion", "lingering_potion", "tipped_arrow")) {
            var entry = all.get(ResourceLocation.parse("minecraft:" + name));
            helper.assertTrue(
                    entry.support() == com.agsl.elesora.binding.MaterialEvidenceAudit.Support.ASSEMBLY_FUNCTIONAL_MODEL,
                    "modeled additive was certified as observed chemistry in " + name);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void predictAndMeasureSeedSpecificMetalPackingMass(GameTestHelper helper) {
        var level = helper.getLevel();
        var table = ElementTableHolder.get();
        var basis = WorldMassBasisSavedData.get(level).compatible(table).orElseThrow();
        var units = WorldFormUnits.get(level);
        var masses = new java.util.ArrayList<com.agsl.elesora.binding.compile.IngredientAllocation.Amount>();
        var predictions = new java.util.ArrayList<com.agsl.elesora.binding.compile.IngredientAllocation.Amount>();
        for (var material : List.of(List.of(Items.IRON_INGOT, Items.IRON_BLOCK),
                List.of(Items.GOLD_INGOT, Items.GOLD_BLOCK))) {
            var plain = new ItemStack(material.getFirst());
            var reference = StackMaterialObservation.observe(level, plain).orElseThrow();
            helper.assertTrue(reference.status() == StackMaterialObservation.Status.REFERENCE_FORM_MODEL,
                    "plain item was mislabeled owned");
            var expected = reference.mass().orElseThrow().multiply(9);
            predictions.add(expected);
            var ingredients = new ArrayList<ItemStack>();
            for (int i = 0; i < 9; i++)
                ingredients.add(plain.copy());
            var block = craft(helper, ingredients, 3, 3);
            var measured = StackMaterialObservation.observe(level, block).orElseThrow();
            helper.assertTrue(
                    block.is(material.getLast()) && measured.status() == StackMaterialObservation.Status.OWNED_INVENTORY
                            && measured.mass().orElseThrow().equals(expected),
                    "actual packed ledger disagrees with precomputed mass");
            var unpack = craft(helper, List.of(block), 1, 1);
            var reversed = StackMaterialObservation.observe(level, unpack).orElseThrow();
            helper.assertTrue(
                    unpack.is(material.getFirst()) && unpack.getCount() == 9
                            && reversed.mass().orElseThrow().equals(expected),
                    "unpacking changed actual owned quantity");
            masses.add(measured.mass().orElseThrow());
            Elesora.LOGGER.info(
                    "binding_mass_field_trial world_seed={} element_seed={} prediction={} result={} reversal={}",
                    level.getSeed(), table.seed(),
                    StackMaterialObservation.lines(reference), StackMaterialObservation.lines(measured),
                    StackMaterialObservation.lines(reversed));
        }
        int predictedOrder = predictions.get(0).numerator().multiply(predictions.get(1).denominator()).compareTo(
                predictions.get(1).numerator().multiply(predictions.get(0).denominator()));
        int measuredOrder = masses.get(0).numerator().multiply(masses.get(1).denominator()).compareTo(
                masses.get(1).numerator().multiply(masses.get(0).denominator()));
        helper.assertTrue(predictedOrder == measuredOrder, "relative mass prediction did not hold");
        Elesora.LOGGER.info("binding_mass_field_order world_seed={} predicted_iron_vs_gold={} measured_iron_vs_gold={}",
                level.getSeed(), predictedOrder, measuredOrder);
        helper.succeed();
    }

    private static ItemStack packedGold(GameTestHelper helper) {
        return craft(helper,
                java.util.stream.IntStream.range(0, 9).mapToObj(i -> new ItemStack(Items.GOLD_INGOT)).toList(), 3, 3);
    }

    private static net.minecraft.world.InteractionResult placeOwned(GameTestHelper helper, Player player,
            net.minecraft.core.BlockPos pos, ItemStack stack) {
        var level = helper.getLevel();
        level.setBlockAndUpdate(pos.below(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
        return stack.useOn(
                new net.minecraft.world.item.context.UseOnContext(player, net.minecraft.world.InteractionHand.MAIN_HAND,
                        new net.minecraft.world.phys.BlockHitResult(
                                net.minecraft.world.phys.Vec3.atCenterOf(pos.below()),
                                net.minecraft.core.Direction.UP, pos.below(), false)));
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void ownedPackedBlockPlacementHarvestPickupConservesExactLedger(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "OwnedField"));
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        var packed = packedGold(helper);
        var ledger = packed.get(ElesoraComponents.INGREDIENT_INVENTORY.get());
        helper.assertTrue(ledger != null, "plain packing did not yield inventory");
        var before = StackMaterialObservation.observe(level, packed).orElseThrow().mass().orElseThrow();
        var pos = helper.absolutePos(new net.minecraft.core.BlockPos(2, 2, 2));
        var held = packed.copyWithCount(2);
        var result = placeOwned(helper, player, pos, held);
        helper.assertTrue(
                result.consumesAction() && held.getCount() == 1
                        && level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.GOLD_BLOCK),
                "placement failed or did not consume exactly one: " + result + " state=" + level.getBlockState(pos)
                        + " hand=" + held);
        com.agsl.elesora.platform.FinishInteractions.flush(level);
        var placed = com.agsl.elesora.binding.query.WorldBindingObservation.observe(level, pos).orElseThrow()
                .ownedInventory().orElseThrow();
        helper.assertTrue(placed.mass().orElseThrow().equals(before), "placed owner mass differs from input");
        var chunk = level.getChunkAt(pos);
        var book = chunk.getData(ElesoraComponents.PLACED_FINISH);
        var row = book.getCompound(Long.toString(pos.asLong()));
        var serialized = ItemStack.parseOptional(level.registryAccess(), row.getCompound("owned_stack"));
        helper.assertTrue(ItemStack.matches(packed, serialized), "persistent stack round-trip lost ledger");
        var state = level.getBlockState(pos);
        var bounds = new net.minecraft.world.phys.AABB(pos).inflate(0.5);
        var existing = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bounds);
        level.removeBlock(pos, false);
        state.getBlock().playerDestroy(level, player, pos, state, null, new ItemStack(Items.DIAMOND_PICKAXE));
        var drops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bounds).stream()
                .filter(e -> !existing.contains(e)).toList();
        helper.assertTrue(drops.size() == 1 && ItemStack.matches(packed, drops.getFirst().getItem()),
                "harvest did not transfer exactly one original owned stack");
        helper.assertTrue(com.agsl.elesora.platform.FinishInteractions.placedOwnedStack(level, pos).isEmpty()
                && !book.contains(Long.toString(pos.asLong())), "location retained a duplicate owner");
        var drop = drops.getFirst();
        drop.setNoPickUpDelay();
        drop.playerTouch(player);
        helper.assertTrue(drop.isRemoved() && held.getCount() == 2, "pickup failed to merge exact same owned identity");
        helper.assertTrue(StackMaterialObservation.observe(level, held).orElseThrow().mass().orElseThrow()
                .equals(before.multiply(2)), "pickup mass mismatch");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void ownedPackedBlockNoDropRetainsUnclaimedReceipt(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var packed = packedGold(helper);
        var pos = helper.absolutePos(new net.minecraft.core.BlockPos(2, 2, 2));
        var one = packed.copy();
        var result = placeOwned(helper, player, pos, one);
        helper.assertTrue(result.consumesAction() && one.isEmpty(), "survival placement did not consume one");
        com.agsl.elesora.platform.FinishInteractions.flush(level);
        var book = level.getChunkAt(pos).getData(ElesoraComponents.PLACED_FINISH);
        int count = book.getList("owned_unclaimed", net.minecraft.nbt.Tag.TAG_COMPOUND).size();
        level.removeBlock(pos, false);
        com.agsl.elesora.platform.FinishInteractions.flush(level);
        var rows = book.getList("owned_unclaimed", net.minecraft.nbt.Tag.TAG_COMPOUND);
        helper.assertTrue(!book.contains(Long.toString(pos.asLong())) && rows.size() == count + 1,
                "no-drop destruction did not quarantine precisely one receipt");
        helper.assertTrue(
                ItemStack
                        .matches(packed,
                                ItemStack.parseOptional(level.registryAccess(),
                                        rows.getCompound(count).getCompound("owned_stack"))),
                "unclaimed receipt changed");
        com.agsl.elesora.platform.FinishInteractions.flush(level);
        helper.assertTrue(book.getList("owned_unclaimed", net.minecraft.nbt.Tag.TAG_COMPOUND).size() == count + 1,
                "repeated flush duplicated receipt");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void ownedPackedBlockCreativePlacementCannotDuplicate(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "OwnedCreative"));
        player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        var packed = packedGold(helper);
        var pos = helper.absolutePos(new net.minecraft.core.BlockPos(2, 2, 2));
        var result = placeOwned(helper, player, pos, packed);
        com.agsl.elesora.platform.FinishInteractions.flush(level);
        helper.assertTrue(!result.consumesAction() && packed.getCount() == 1 && level.getBlockState(pos).isAir()
                && com.agsl.elesora.platform.FinishInteractions.placedOwnedStack(level, pos).isEmpty(),
                "creative placement duplicated or consumed owned ledger: result=" + result + " count="
                        + packed.getCount() + " state=" + level.getBlockState(pos));
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void ownedPackedBlockPistonCannotMoveUntrackedLedger(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var pos = helper.absolutePos(new net.minecraft.core.BlockPos(2, 2, 2));
        var packed = packedGold(helper);
        helper.assertTrue(placeOwned(helper, player, pos, packed.copy()).consumesAction(), "placement failed");
        com.agsl.elesora.platform.FinishInteractions.flush(level);
        var piston = pos.west();
        var power = piston.west();
        level.setBlockAndUpdate(pos.east(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(piston, net.minecraft.world.level.block.Blocks.PISTON.defaultBlockState().setValue(
                net.minecraft.world.level.block.piston.PistonBaseBlock.FACING, net.minecraft.core.Direction.EAST));
        level.setBlockAndUpdate(power, net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK.defaultBlockState());
        helper.runAfterDelay(12, () -> {
            helper.assertTrue(level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.GOLD_BLOCK)
                    && level.getBlockState(pos.east()).isAir()
                    && com.agsl.elesora.platform.FinishInteractions.placedOwnedStack(level, pos)
                            .filter(stack -> ItemStack.matches(packed, stack)).isPresent(),
                    "piston moved the owner without its ledger");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "serial_owned_block_reload")
    public static void ownedPackedBlockSurvivesActualChunkUnloadReload(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var pos = helper.absolutePos(new net.minecraft.core.BlockPos(2, 2, 2)).offset(640, 0, 640);
        var packed = packedGold(helper);
        helper.assertTrue(placeOwned(helper, player, pos, packed.copy()).consumesAction(), "placement failed");
        com.agsl.elesora.platform.FinishInteractions.flush(level);
        helper.assertTrue(com.agsl.elesora.platform.FinishInteractions.placedOwnedStack(level, pos).isPresent(),
                "missing owner before unload");
        int x = pos.getX() >> 4, z = pos.getZ() >> 4;
        level.getChunkSource().save(true);
        level.getChunkSource().tick(() -> true, true);
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(level.getChunkSource().getChunkNow(x, z) == null,
                    "chunk still loaded; persistence not verified");
            level.getChunkAt(pos);
            helper.assertTrue(
                    com.agsl.elesora.platform.FinishInteractions.placedOwnedStack(level, pos)
                            .filter(stack -> ItemStack.matches(packed, stack)).isPresent(),
                    "reload lost exact original inventory");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void allIndependentlyCalibratedPackedBlockFormsHaveExplicitPlacementBoundary(GameTestHelper helper) {
        var level = helper.getLevel();
        var table = ElementTableHolder.get();
        var basis = WorldMassBasisSavedData.get(level).compatible(table).orElseThrow();
        var proofs = BindingFormCalibration.proofs(basis, WorldFormUnits.get(level));
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "PackedFormMatrix"));
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        var pos = helper.absolutePos(new net.minecraft.core.BlockPos(2, 2, 2));
        int accepted = 0, rejected = 0, checked = 0;
        for (var pair : com.agsl.elesora.binding.RecipeGraph.reversiblePacking().entrySet()) {
            var output = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(pair.getKey());
            var source = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(pair.getValue());
            if (!(output instanceof net.minecraft.world.item.BlockItem block) || !proofs.containsKey(pair.getKey())
                    || !proofs.containsKey(pair.getValue()))
                continue;
            int ratio = proofs.get(pair.getKey()).moles() / proofs.get(pair.getValue()).moles();
            helper.assertTrue(ratio == 9 || ratio == 4, "unknown packing ratio for " + pair.getKey());
            int side = ratio == 9 ? 3 : 2;
            var packed = craft(helper,
                    java.util.stream.IntStream.range(0, ratio).mapToObj(i -> new ItemStack(source)).toList(), side,
                    side);
            helper.assertTrue(packed.is(output), "actual packing wrong output " + pair.getKey());
            boolean allowed = OwnedBlockPolicy.supports(packed, block.getBlock().defaultBlockState());
            if (!OwnedBlockPolicy.permitsAutomaticOwnership(packed)) {
                // A plain recipe stays playable; an already owned quantity cannot silently lose
                // its ledger.
                helper.assertTrue(!packed.has(ElesoraComponents.INGREDIENT_INVENTORY.get()),
                        "plain stateful recipe created an unusable owner");
                var plain = packed.copy();
                helper.assertTrue(placeOwned(helper, player, pos, plain).consumesAction() && plain.isEmpty(),
                        "plain stateful block is no longer placeable");
                level.removeBlock(pos, false);
                com.agsl.elesora.platform.FinishInteractions.flush(level);
                var ingots = craft(helper, List.of(new ItemStack(output)), 1, 1);
                helper.assertTrue(ingots.is(source) && ingots.has(ElesoraComponents.INGREDIENT_INVENTORY.get()),
                        "calibrated decompression did not preserve ownership");
                packed = craft(helper,
                        java.util.stream.IntStream.range(0, ratio).mapToObj(i -> ingots.copyWithCount(1)).toList(),
                        side, side);
            }
            helper.assertTrue(packed.has(ElesoraComponents.INGREDIENT_INVENTORY.get()),
                    "actual packing missing ledger " + pair.getKey());
            player.getInventory().clearContent();
            var held = packed.copy();
            var result = placeOwned(helper, player, pos, held);
            com.agsl.elesora.platform.FinishInteractions.flush(level);
            var mass = StackMaterialObservation.observe(level, packed).orElseThrow().mass().orElseThrow();
            if (allowed) {
                helper.assertTrue(
                        result.consumesAction() && held.isEmpty()
                                && ItemStack
                                        .matches(packed,
                                                com.agsl.elesora.platform.FinishInteractions
                                                        .placedOwnedStack(level, pos).orElse(ItemStack.EMPTY)),
                        "accepted form lost owner " + pair.getKey());
                var bounds = new net.minecraft.world.phys.AABB(pos).inflate(0.5);
                var existing = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bounds);
                var state = level.getBlockState(pos);
                level.removeBlock(pos, false);
                state.getBlock().playerDestroy(level, player, pos, state, null, new ItemStack(Items.DIAMOND_PICKAXE));
                var drops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bounds).stream()
                        .filter(e -> !existing.contains(e)).toList();
                helper.assertTrue(drops.size() == 1 && ItemStack.matches(packed, drops.getFirst().getItem()),
                        "harvest lost owned ledger " + pair.getKey());
                var drop = drops.getFirst();
                drop.setNoPickUpDelay();
                drop.playerTouch(player);
                helper.assertTrue(drop.isRemoved(), "pickup failed " + pair.getKey());
                accepted++;
            } else {
                helper.assertTrue(
                        !result.consumesAction() && held.getCount() == 1 && level.getBlockState(pos).isAir()
                                && com.agsl.elesora.platform.FinishInteractions.placedOwnedStack(level, pos).isEmpty(),
                        "unsupported stateful placement was allowed " + pair.getKey());
                rejected++;
            }
            checked++;
            Elesora.LOGGER.info("owned_block_matrix seed={} item={} outcome={} mass={}", level.getSeed(), pair.getKey(),
                    allowed ? "ROUND_TRIP" : "REJECT_UNMODELED_STATE", mass);
        }
        helper.assertTrue(checked > 0 && accepted > 0, "no calibrated packed forms exercised");
        Elesora.LOGGER.info("owned_block_matrix_summary seed={} checked={} round_trip={} rejected={}", level.getSeed(),
                checked, accepted, rejected);
        helper.succeed();
    }

    private static ItemStack ownedCopper(GameTestHelper helper) {
        var ingots = craft(helper, List.of(new ItemStack(Items.COPPER_BLOCK)), 1, 1);
        return craft(helper, java.util.stream.IntStream.range(0, 9).mapToObj(i -> ingots.copyWithCount(1)).toList(), 3,
                3);
    }

    @GameTest(template="empty",timeoutTicks=120)
    public static void stonecutterActualMenuPartitionsMeasuredCopper(GameTestHelper helper) {
        var level=helper.getLevel();
        var player=helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var pos=helper.absolutePos(new net.minecraft.core.BlockPos(2,2,2));
        level.setBlockAndUpdate(pos,net.minecraft.world.level.block.Blocks.STONECUTTER.defaultBlockState());
        var menu=new net.minecraft.world.inventory.StonecutterMenu(3,player.getInventory(),
                net.minecraft.world.inventory.ContainerLevelAccess.create(level,pos));
        var packed=ownedCopper(helper);
        var inventory=packed.get(ElesoraComponents.INGREDIENT_INVENTORY.get());
        menu.getSlot(0).set(packed.copyWithCount(2));
        int selected=-1;
        for(int i=0;i<menu.getRecipes().size();i++)
            if(menu.getRecipes().get(i).value().getResultItem(level.registryAccess()).is(Items.CUT_COPPER))selected=i;
        helper.assertTrue(selected>=0 && menu.clickMenuButton(player,selected),"native stonecutter recipe not selectable");
        var result=menu.getSlot(1).getItem();
        helper.assertTrue(result.is(Items.CUT_COPPER) && result.getCount()==4,"stonecutter did not expose measured native output");
        var partition=IngredientInventory.partitionOwned(inventory,null,0,4);
        var expected=new IngredientInventory(inventory.basisFingerprint(),partition.parts(),partition.pools());
        helper.assertTrue(expected.equals(result.get(ElesoraComponents.INGREDIENT_INVENTORY.get())),"stonecutter did not divide one actual inventory across its four outputs");
        helper.assertTrue(OwnedCopperReaction.validates(level,result.copyWithCount(1)),"quarter-unit cut copper rejected its actual measured amount");
        var first=menu.getSlot(1).remove(4);
        menu.getSlot(1).onTake(player,first);
        helper.assertTrue(menu.getSlot(0).getItem().getCount()==1 && ItemStack.matches(result,first),"stonecutter take did not consume exactly one source");
        var second=menu.getSlot(1).remove(4);
        menu.getSlot(1).onTake(player,second);
        helper.assertTrue(menu.getSlot(0).getItem().isEmpty() && menu.getSlot(1).getItem().isEmpty() && ItemStack.matches(first,second),"repeated stonecutter take lost or duplicated inventory");
        helper.succeed();
    }

    @GameTest(template="empty",timeoutTicks=120)
    public static void stonecutterRejectsPartialShiftClickWithoutLosingMass(GameTestHelper helper) {
        var level=helper.getLevel();
        var player=helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var menu=new net.minecraft.world.inventory.StonecutterMenu(4,player.getInventory());
        var packed=ownedCopper(helper);
        menu.getSlot(0).set(packed.copy());
        int selected=-1;
        for(int i=0;i<menu.getRecipes().size();i++)
            if(menu.getRecipes().get(i).value().getResultItem(level.registryAccess()).is(Items.CUT_COPPER))selected=i;
        helper.assertTrue(selected>=0 && menu.clickMenuButton(player,selected),"stonecutter recipe missing");
        var expected=menu.getSlot(1).getItem().copy();
        for(int i=0;i<36;i++)player.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));
        player.getInventory().setItem(0,expected.copyWithCount(63));
        helper.assertTrue(menu.quickMoveStack(player,1).isEmpty()
                && ItemStack.matches(packed,menu.getSlot(0).getItem())
                && ItemStack.matches(expected,menu.getSlot(1).getItem())
                && player.getInventory().getItem(0).getCount()==63,"partial stonecutter transfer consumed or duplicated measured mass");
        player.getInventory().setItem(1,ItemStack.EMPTY);
        helper.assertTrue(!menu.quickMoveStack(player,1).isEmpty() && menu.getSlot(0).getItem().isEmpty()
                && menu.getSlot(1).getItem().isEmpty(),"stonecutter failed after full capacity became available");
        int total=0;
        for(int i=0;i<36;i++)if(ItemStack.isSameItemSameComponents(player.getInventory().getItem(i),expected))total+=player.getInventory().getItem(i).getCount();
        helper.assertTrue(total==67,"stonecutter shift-click did not deliver every measured output");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void cutCopperActualCraftWeatherScrapePreservesInventory(GameTestHelper helper) {
        var level=helper.getLevel();
        var player=helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var pos=helper.absolutePos(new net.minecraft.core.BlockPos(2,2,2));
        var packed=ownedCopper(helper);
        var cut=craft(helper,java.util.stream.IntStream.range(0,4).mapToObj(i->packed.copy()).toList(),2,2);
        helper.assertTrue(cut.is(Items.CUT_COPPER) && cut.getCount()==4,"native copper reshape recipe missing");
        var core=cut.copyWithCount(1);
        helper.assertTrue(OwnedCopperReaction.validates(level,core),"reshaped copper core is not recognized");
        helper.assertTrue(placeOwned(helper,player,pos,core.copy()).consumesAction(),"reshaped copper placement refused");
        com.agsl.elesora.platform.FinishInteractions.flush(level);
        var state=level.getBlockState(pos);
        var next=((net.minecraft.world.level.block.WeatheringCopper)state.getBlock()).getNext(state).orElseThrow();
        var predicted=OwnedCopperReaction.oxidize(level,pos,core,next).orElseThrow();
        var random=net.minecraft.util.RandomSource.create(112);
        for(int attempt=0;attempt<10000 && level.getBlockState(pos).is(state.getBlock());attempt++)
            ((net.minecraft.world.level.block.WeatheringCopper)state.getBlock()).changeOverTime(state,level,pos,random);
        var exposed=com.agsl.elesora.platform.FinishInteractions.placedOwnedStack(level,pos).orElseThrow();
        helper.assertTrue(ItemStack.matches(predicted.product(),exposed),"reshaped copper oxidation lost source inventory");
        var axe=new ItemStack(Items.IRON_AXE);
        helper.assertTrue(useSurface(helper,player,pos,axe).consumesAction(),"reshaped copper scrape failed");
        com.agsl.elesora.platform.FinishInteractions.flush(level);
        helper.assertTrue(ItemStack.matches(core,com.agsl.elesora.platform.FinishInteractions.placedOwnedStack(level,pos).orElseThrow()),"reshaped copper scrape did not restore copper inventory");
        helper.succeed();
    }

    @GameTest(template="empty",timeoutTicks=120)
    public static void oxidizedCopperReshapeAndScrapeKeepsOriginalIntake(GameTestHelper helper) {
        var level=helper.getLevel();
        var player=helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var pos=helper.absolutePos(new net.minecraft.core.BlockPos(2,2,2));
        var packed=ownedCopper(helper);
        var exposedState=net.minecraft.world.level.block.Blocks.EXPOSED_COPPER.defaultBlockState();
        var exposure=OwnedCopperReaction.oxidize(level,pos,packed,exposedState).orElseThrow();
        var exposedCut=craft(helper,java.util.stream.IntStream.range(0,4).mapToObj(i->exposure.product().copy()).toList(),2,2);
        helper.assertTrue(exposedCut.is(Items.EXPOSED_CUT_COPPER) && exposedCut.getCount()==4,"native exposed reshape recipe missing");
        var core=exposedCut.copyWithCount(1);
        helper.assertTrue(OwnedCopperReaction.validates(level,core),"original atmosphere rejected after shape conversion");
        helper.assertTrue(placeOwned(helper,player,pos,core.copy()).consumesAction(),"exposed cut placement refused");
        com.agsl.elesora.platform.FinishInteractions.flush(level);
        var honey=new ItemStack(Items.HONEYCOMB);
        helper.assertTrue(useSurface(helper,player,pos,honey).consumesAction(),"exposed cut waxing failed");
        com.agsl.elesora.platform.FinishInteractions.flush(level);
        var axe=new ItemStack(Items.IRON_AXE);
        helper.assertTrue(useSurface(helper,player,pos,axe).consumesAction(),"exposed cut unwaxing failed");
        com.agsl.elesora.platform.FinishInteractions.flush(level);
        helper.assertTrue(ItemStack.matches(core,com.agsl.elesora.platform.FinishInteractions.placedOwnedStack(level,pos).orElseThrow()),"waxing changed the actual original intake");
        var scrape=OwnedCopperReaction.scrape(level,core,net.minecraft.world.level.block.Blocks.CUT_COPPER.defaultBlockState()).orElseThrow();
        helper.assertTrue(scrape.exchanged().equals(exposure.exchanged()),"scrape rewrote original atmospheric provenance");
        helper.assertTrue(useSurface(helper,player,pos,axe).consumesAction(),"exposed cut scraping failed");
        com.agsl.elesora.platform.FinishInteractions.flush(level);
        helper.assertTrue(ItemStack.matches(scrape.product(),com.agsl.elesora.platform.FinishInteractions.placedOwnedStack(level,pos).orElseThrow()),"scrape failed to publish preserved core");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void copperNativeWeatheringTransfersExactOpenSystemIntake(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var pos = helper.absolutePos(new net.minecraft.core.BlockPos(2, 2, 2));
        var packed = ownedCopper(helper);
        helper.assertTrue(OwnedCopperReaction.validates(level, packed), "base copper ownership invalid");
        helper.assertTrue(placeOwned(helper, player, pos, packed.copy()).consumesAction(),
                "owned copper placement rejected");
        com.agsl.elesora.platform.FinishInteractions.flush(level);
        var random = net.minecraft.util.RandomSource.create(99);
        for (int i = 0; i < 3; i++) {
            var before = com.agsl.elesora.platform.FinishInteractions.placedOwnedStack(level, pos).orElseThrow();
            var state = level.getBlockState(pos);
            var next = ((net.minecraft.world.level.block.WeatheringCopper) state.getBlock()).getNext(state)
                    .orElseThrow();
            var predicted = OwnedCopperReaction.oxidize(level, pos, before, next).orElseThrow();
            var oldMass = StackMaterialObservation.observe(level, before).orElseThrow().mass().orElseThrow();
            var table = ElementTableHolder.get();
            var basis = WorldMassBasisSavedData.get(level).compatible(table).orElseThrow();
            var intake = UnitCalibration.inventoryMass(predicted.exchanged(), 1, basis.basis()).orElseThrow().total();
            for (int attempt = 0; attempt < 10000 && level.getBlockState(pos).is(state.getBlock()); attempt++)
                ((net.minecraft.world.level.block.WeatheringCopper) state.getBlock()).changeOverTime(state, level, pos,
                        random);
            helper.assertTrue(level.getBlockState(pos).is(next.getBlock()),
                    "native copper weathering did not transition " + state);
            var after = com.agsl.elesora.platform.FinishInteractions.placedOwnedStack(level, pos).orElseThrow();
            var mass = StackMaterialObservation.observe(level, after).orElseThrow().mass().orElseThrow();
            helper.assertTrue(ItemStack.matches(predicted.product(), after) && mass.equals(oldMass.add(intake)),
                    "actual oxidation did not conserve base plus declared atmosphere");
            Elesora.LOGGER.info("owned_copper_field seed={} stage={} input={} atmosphere={} output={}", level.getSeed(),
                    i + 1, oldMass, intake, mass);
        }
        var finalStack = com.agsl.elesora.platform.FinishInteractions.placedOwnedStack(level, pos).orElseThrow();
        var state = level.getBlockState(pos);
        var bounds = new net.minecraft.world.phys.AABB(pos).inflate(0.5);
        var existing = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bounds);
        level.removeBlock(pos, false);
        state.getBlock().playerDestroy(level, player, pos, state, null, new ItemStack(Items.DIAMOND_PICKAXE));
        var drops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bounds).stream()
                .filter(e -> !existing.contains(e)).toList();
        helper.assertTrue(drops.size() == 1 && ItemStack.matches(finalStack, drops.getFirst().getItem()),
                "oxidized harvest lost atmosphere provenance");
        helper.assertTrue(placeOwned(helper, player, pos, finalStack.copy()).consumesAction(),
                "measured oxidized block could not be placed again");
        helper.succeed();
    }

    private static net.minecraft.world.InteractionResult useSurface(GameTestHelper helper, Player player,
            net.minecraft.core.BlockPos pos, ItemStack tool) {
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, tool);
        return tool.useOn(
                new net.minecraft.world.item.context.UseOnContext(player, net.minecraft.world.InteractionHand.MAIN_HAND,
                        new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos),
                                net.minecraft.core.Direction.UP, pos, false)));
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void copperOwnedWaxScrapeHarvestAccountsForBothSurfaceFlows(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var pos = helper.absolutePos(new net.minecraft.core.BlockPos(2, 2, 2));
        var packed = ownedCopper(helper);
        helper.assertTrue(placeOwned(helper, player, pos, packed.copy()).consumesAction(),
                "owned copper placement rejected");
        com.agsl.elesora.platform.FinishInteractions.flush(level);
        var state = level.getBlockState(pos);
        var random = net.minecraft.util.RandomSource.create(99);
        for (int i = 0; i < 10000 && level.getBlockState(pos).is(state.getBlock()); i++)
            ((net.minecraft.world.level.block.WeatheringCopper) state.getBlock()).changeOverTime(state, level, pos,
                    random);
        helper.assertTrue(level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.EXPOSED_COPPER),
                "native stage missing");
        var exposed = com.agsl.elesora.platform.FinishInteractions.placedOwnedStack(level, pos).orElseThrow();
        var mass = StackMaterialObservation.observe(level, exposed).orElseThrow().mass().orElseThrow();
        var book = level.getChunkAt(pos).getData(ElesoraComponents.PLACED_FINISH);
        int waxResidue = book.getList("owned_coating_residue", net.minecraft.nbt.Tag.TAG_COMPOUND).size();
        int reactionResidue = book.getList("owned_oxidation_residue", net.minecraft.nbt.Tag.TAG_COMPOUND).size();
        var honey = new ItemStack(Items.HONEYCOMB, 2);
        var result = useSurface(helper, player, pos, honey);
        com.agsl.elesora.platform.FinishInteractions.flush(level);
        helper.assertTrue(
                result.consumesAction() && honey.getCount() == 1
                        && level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.WAXED_EXPOSED_COPPER),
                "wax native transfer failed " + result + " " + level.getBlockState(pos) + " honey=" + honey);
        var waxed = com.agsl.elesora.platform.FinishInteractions.placedOwnedStack(level, pos).orElseThrow();
        var measurement = StackMaterialObservation.observe(level, waxed).orElseThrow();
        helper.assertTrue(
                measurement.status() == StackMaterialObservation.Status.OWNED_LEDGER_ONLY
                        && measurement.mass().orElseThrow().equals(mass)
                        && measurement.sourceQuantities().stream()
                                .anyMatch(q -> q.contains("unmeasured_coating:minecraft:honeycomb")),
                "wax mass was invented or base quantity lost");
        helper.assertTrue(com.agsl.elesora.materialize.InstanceMass.resolve(level, waxed).isEmpty(),
                "partial mass was accepted as total");
        var waxState = level.getBlockState(pos);
        var bounds = new net.minecraft.world.phys.AABB(pos).inflate(0.5);
        var existing = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bounds);
        level.removeBlock(pos, false);
        waxState.getBlock().playerDestroy(level, player, pos, waxState, null, new ItemStack(Items.DIAMOND_PICKAXE));
        var drops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bounds).stream()
                .filter(e -> !existing.contains(e)).toList();
        helper.assertTrue(drops.size() == 1 && ItemStack.matches(waxed, drops.getFirst().getItem()),
                "waxed harvest lost coating or measured core");
        helper.assertTrue(placeOwned(helper, player, pos, waxed.copy()).consumesAction(),
                "waxed stack could not be placed again");
        com.agsl.elesora.platform.FinishInteractions.flush(level);
        var axe = new ItemStack(Items.IRON_AXE);
        var unwax = useSurface(helper, player, pos, axe);
        com.agsl.elesora.platform.FinishInteractions.flush(level);
        helper.assertTrue(
                unwax.consumesAction()
                        && level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.EXPOSED_COPPER),
                "unwax native transfer failed " + unwax + " " + level.getBlockState(pos));
        helper.assertTrue(
                ItemStack.matches(exposed,
                        com.agsl.elesora.platform.FinishInteractions.placedOwnedStack(level, pos).orElseThrow()),
                "unwax changed the oxidized core");
        var waxRows = book.getList("owned_coating_residue", net.minecraft.nbt.Tag.TAG_COMPOUND);
        helper.assertTrue(
                waxRows.size() == waxResidue + 1
                        && "minecraft:honeycomb".equals(waxRows.getCompound(waxResidue).getString("material")),
                "unwax did not record exactly one actual coating receipt");
        var predicted = OwnedCopperReaction
                .scrape(level, exposed, net.minecraft.world.level.block.Blocks.COPPER_BLOCK.defaultBlockState())
                .orElseThrow();
        var scrape = useSurface(helper, player, pos, axe);
        com.agsl.elesora.platform.FinishInteractions.flush(level);
        helper.assertTrue(
                scrape.consumesAction()
                        && level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.COPPER_BLOCK),
                "scrape native transfer failed " + scrape + " " + level.getBlockState(pos));
        var after = com.agsl.elesora.platform.FinishInteractions.placedOwnedStack(level, pos).orElseThrow();
        helper.assertTrue(ItemStack.matches(packed, after), "scrape did not return original exact core");
        var rows = book.getList("owned_oxidation_residue", net.minecraft.nbt.Tag.TAG_COMPOUND);
        helper.assertTrue(rows.size() == reactionResidue + 1 && IngredientInventory.CODEC
                .parse(net.minecraft.nbt.NbtOps.INSTANCE, rows.getCompound(reactionResidue).get("material"))
                .getOrThrow().equals(predicted.exchanged()), "scrape lost or duplicated atmospheric intake");
        com.agsl.elesora.platform.FinishInteractions.flush(level);
        helper.assertTrue(book.getList("owned_oxidation_residue", net.minecraft.nbt.Tag.TAG_COMPOUND)
                .size() == reactionResidue + 1
                && book.getList("owned_coating_residue", net.minecraft.nbt.Tag.TAG_COMPOUND).size() == waxResidue + 1,
                "repeat flush duplicated surface residue");
        Elesora.LOGGER.info("owned_copper_surface_verified seed={} wax_count=1 wax_mass=UNMEASURED restored_core={}",
                level.getSeed(), StackMaterialObservation.observe(level, after).orElseThrow().mass().orElseThrow());
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void ordinaryCopperPackingAndWaxRecipeRetainActualOwner(GameTestHelper helper) {
        var level = helper.getLevel();
        var packed = craft(helper,
                java.util.stream.IntStream.range(0, 9).mapToObj(i -> new ItemStack(Items.COPPER_INGOT)).toList(), 3, 3);
        helper.assertTrue(packed.has(ElesoraComponents.INGREDIENT_INVENTORY.get()),
                "ordinary ingots did not obtain a measured owner");
        var coated = craft(helper, List.of(packed.copy(), new ItemStack(Items.HONEYCOMB)), 1, 2);
        helper.assertTrue(coated.is(Items.WAXED_COPPER_BLOCK) && coated.has(ElesoraComponents.OWNED_COATING.get())
                && packed.get(ElesoraComponents.INGREDIENT_INVENTORY.get())
                        .equals(coated.get(ElesoraComponents.INGREDIENT_INVENTORY.get())),
                "native wax recipe lost core owner or coating count");
        var pos = helper.absolutePos(new net.minecraft.core.BlockPos(2, 2, 2));
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        helper.assertTrue(placeOwned(helper, player, pos, coated.copy()).consumesAction(),
                "native wax recipe output could not be placed");
        com.agsl.elesora.platform.FinishInteractions.flush(level);
        helper.assertTrue(
                ItemStack.matches(coated,
                        com.agsl.elesora.platform.FinishInteractions.placedOwnedStack(level, pos).orElseThrow()),
                "native wax recipe placement lost receipt");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void ownedCopperDoesNotInventIntakeWithoutAtmosphereOrExposedFace(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var packed = ownedCopper(helper);
        var pos = helper.absolutePos(new net.minecraft.core.BlockPos(2, 2, 2));
        helper.assertTrue(placeOwned(helper, player, pos, packed.copy()).consumesAction(),
                "owned copper placement failed");
        com.agsl.elesora.platform.FinishInteractions.flush(level);
        for (var face : net.minecraft.core.Direction.values())
            level.setBlockAndUpdate(pos.relative(face),
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        var target = net.minecraft.world.level.block.Blocks.EXPOSED_COPPER.defaultBlockState();
        helper.assertTrue(OwnedCopperReaction.oxidize(level, pos, packed, target).isEmpty(),
                "sealed block invented environmental intake");
        var state = level.getBlockState(pos);
        var random = net.minecraft.util.RandomSource.create(99);
        for (int i = 0; i < 1000; i++)
            ((net.minecraft.world.level.block.WeatheringCopper) state.getBlock()).changeOverTime(state, level, pos,
                    random);
        helper.assertTrue(
                level.getBlockState(pos).is(state.getBlock()) && ItemStack.matches(packed,
                        com.agsl.elesora.platform.FinishInteractions.placedOwnedStack(level, pos).orElseThrow()),
                "native sealed weathering changed owner");
        var nether = level.getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        helper.assertTrue(nether != null && OwnedCopperReaction.oxidize(nether, pos, packed, target).isEmpty(),
                "declared oxygen-free dimension supplied oxidizer");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void actualSheepShearToDyePreservesBiologicalSourceWithoutMass(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new net.minecraft.core.BlockPos(2, 2, 2));
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var sheep = net.minecraft.world.entity.EntityType.SHEEP.create(level);
        sheep.setBaby(false);
        sheep.setSheared(false);
        sheep.setColor(net.minecraft.world.item.DyeColor.WHITE);
        sheep.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        level.addFreshEntity(sheep);
        var shears = new ItemStack(Items.SHEARS);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, shears);
        var bounds = new net.minecraft.world.phys.AABB(pos).inflate(2);
        var existing = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bounds);
        var result = shears.interactLivingEntity(player, sheep, net.minecraft.world.InteractionHand.MAIN_HAND);
        var wool = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bounds).stream()
                .filter(e -> !existing.contains(e) && e.getItem().is(Items.WHITE_WOOL)).toList();
        helper.assertTrue(result.consumesAction() && sheep.isSheared() && !wool.isEmpty() && wool.size() <= 3,
                "native sheep shear output missing");
        for (var e : wool) {
            var observed = e.getItem().get(ElesoraComponents.BIOLOGICAL_ACQUISITION.get());
            helper.assertTrue(
                    observed != null && "shear".equals(observed.action())
                            && observed.source().equals(ResourceLocation.parse("minecraft:sheep"))
                            && !e.getItem().has(ElesoraComponents.INGREDIENT_INVENTORY.get()),
                    "sheep output has no actual source or fabricated inventory");
        }
        var sample = wool.getFirst().getItem().copyWithCount(1);
        var dyed = craft(helper, List.of(sample, new ItemStack(Items.RED_DYE)), 2, 1);
        var witness = dyed.get(ElesoraComponents.CRAFTING_WITNESS.get());
        helper.assertTrue(
                dyed.is(Items.RED_WOOL) && witness != null
                        && witness.inputs().stream().flatMap(ref -> ref.observations().stream())
                                .anyMatch(o -> o.key().equals("biological_acquisition")
                                        && o.value().contains("shear|minecraft:sheep")),
                "biological-to-dye witness lost actual acquisition");
        int size = wool.size();
        shears.interactLivingEntity(player, sheep, net.minecraft.world.InteractionHand.MAIN_HAND);
        helper.assertTrue(
                level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bounds).stream()
                        .filter(e -> !existing.contains(e) && e.getItem().is(Items.WHITE_WOOL)).count() == size,
                "already shorn sheep produced extra wool");
        Elesora.LOGGER.info("cross_system_sheep_dye seed={} wool_outputs={} source=OBSERVED mass=UNMEASURED",
                level.getSeed(), size);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void actualHiveCombToCopperWaxAndHoneyToSugarKeepSource(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var pos = helper.absolutePos(new net.minecraft.core.BlockPos(2, 2, 2));
        var hive = net.minecraft.world.level.block.Blocks.BEEHIVE.defaultBlockState()
                .setValue(net.minecraft.world.level.block.BeehiveBlock.HONEY_LEVEL, 5);
        level.setBlockAndUpdate(pos.below(), net.minecraft.world.level.block.Blocks.CAMPFIRE.defaultBlockState());
        level.setBlockAndUpdate(pos, hive);
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos),
                net.minecraft.core.Direction.UP, pos, false);
        var shears = new ItemStack(Items.SHEARS);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, shears);
        var bounds = new net.minecraft.world.phys.AABB(pos).inflate(1);
        var existing = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bounds);
        hive.useItemOn(shears, level, player, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        var drops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bounds).stream()
                .filter(e -> !existing.contains(e) && e.getItem().is(Items.HONEYCOMB)).toList();
        helper.assertTrue(drops.stream().mapToInt(e -> e.getItem().getCount()).sum() == 3
                && level.getBlockState(pos).getValue(net.minecraft.world.level.block.BeehiveBlock.HONEY_LEVEL) == 0,
                "native hive comb harvest not exactly three");
        var comb = drops.getFirst().getItem().copyWithCount(1);
        var source = comb.get(ElesoraComponents.BIOLOGICAL_ACQUISITION.get());
        helper.assertTrue(
                source != null && "hive_comb".equals(source.action())
                        && !comb.has(ElesoraComponents.INGREDIENT_INVENTORY.get()),
                "comb actual acquisition missing or guessed mass");
        level.getBlockState(pos).useItemOn(shears, level, player, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bounds).stream()
                .filter(e -> !existing.contains(e) && e.getItem().is(Items.HONEYCOMB))
                .mapToInt(e -> e.getItem().getCount()).sum() == 3, "immature hive duplicated harvest");
        var copper = ownedCopper(helper);
        var waxed = craft(helper, List.of(copper, comb), 1, 2);
        helper.assertTrue(waxed.is(Items.WAXED_COPPER_BLOCK)
                && source.equals(waxed.get(ElesoraComponents.COATING_ACQUISITION.get()))
                && waxed.has(ElesoraComponents.OWNED_COATING.get()), "hive-to-coating source did not persist");
        var copperPos = helper.absolutePos(new net.minecraft.core.BlockPos(4, 2, 2));
        helper.assertTrue(placeOwned(helper, player, copperPos, waxed.copy()).consumesAction(),
                "observed waxed block could not be placed");
        com.agsl.elesora.platform.FinishInteractions.flush(level);
        var book = level.getChunkAt(copperPos).getData(ElesoraComponents.PLACED_FINISH);
        int before = book.getList("owned_coating_residue", net.minecraft.nbt.Tag.TAG_COMPOUND).size();
        useSurface(helper, player, copperPos, new ItemStack(Items.IRON_AXE));
        com.agsl.elesora.platform.FinishInteractions.flush(level);
        var residue = book.getList("owned_coating_residue", net.minecraft.nbt.Tag.TAG_COMPOUND);
        helper.assertTrue(residue.size() == before + 1 && com.agsl.elesora.materialize.BiologicalAcquisition.CODEC
                .parse(net.minecraft.nbt.NbtOps.INSTANCE,
                        residue.getCompound(before).getCompound("material").get("acquisition"))
                .getOrThrow().equals(source), "coating removal lost hive provenance");
        level.setBlockAndUpdate(pos, hive);
        var bottle = new ItemStack(Items.GLASS_BOTTLE);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, bottle);
        hive.useItemOn(bottle, level, player, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        var honey = player.getMainHandItem();
        var honeySource = honey.get(ElesoraComponents.BIOLOGICAL_ACQUISITION.get());
        helper.assertTrue(
                honey.is(Items.HONEY_BOTTLE) && honeySource != null && "hive_honey".equals(honeySource.action()),
                "native honey bottle source missing");
        var sugar = craft(helper, List.of(honey), 1, 1);
        var witness = sugar.get(ElesoraComponents.CRAFTING_WITNESS.get());
        helper.assertTrue(
                sugar.is(Items.SUGAR) && witness != null
                        && witness.inputs().stream().flatMap(ref -> ref.observations().stream())
                                .anyMatch(o -> o.key().equals("biological_acquisition")
                                        && o.value().contains("hive_honey|minecraft:beehive")),
                "hive-to-food source lost");
        var pie = craft(helper, List.of(new ItemStack(Items.PUMPKIN), new ItemStack(Items.EGG), sugar.copyWithCount(1)),
                3, 1);
        var upstream = pie.get(ElesoraComponents.CRAFTING_WITNESS.get());
        helper.assertTrue(
                pie.is(Items.PUMPKIN_PIE) && upstream != null
                        && upstream.inputs().stream().flatMap(ref -> ref.observations().stream())
                                .anyMatch(o -> o.key().equals("upstream_biological_acquisition")
                                        && o.value().contains("hive_honey|minecraft:beehive")),
                "multi-stage hive food provenance lost");
        Elesora.LOGGER.info(
                "cross_system_hive_copper_food seed={} comb=3 wax_residue=1 honey=1 source=OBSERVED mass=UNMEASURED",
                level.getSeed());
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void actualCropHarvestToBreadAndNativeEatingKeepsUnmeasuredSource(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new net.minecraft.core.BlockPos(2, 2, 2));
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "CropFoodField"));
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        var wheat = net.minecraft.world.level.block.Blocks.WHEAT.defaultBlockState()
                .setValue(net.minecraft.world.level.block.CropBlock.AGE, 7);
        var input = new ArrayList<ItemStack>();
        var bounds = new net.minecraft.world.phys.AABB(pos).inflate(1);
        level.setBlockAndUpdate(pos.below(), net.minecraft.world.level.block.Blocks.FARMLAND.defaultBlockState());
        for (int i = 0; i < 3; i++) {
            var existing = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bounds);
            level.setBlockAndUpdate(pos, wheat);
            level.removeBlock(pos, false);
            wheat.getBlock().playerDestroy(level, player, pos, wheat, null, ItemStack.EMPTY);
            var actual = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bounds).stream()
                    .filter(e -> !existing.contains(e) && e.getItem().is(Items.WHEAT)).toList();
            helper.assertTrue(actual.size() == 1, "mature crop did not yield native wheat");
            var sample = actual.getFirst().getItem().copyWithCount(1);
            var source = sample.get(ElesoraComponents.BIOLOGICAL_ACQUISITION.get());
            helper.assertTrue(
                    source != null && "crop_harvest".equals(source.action())
                            && source.source().equals(ResourceLocation.parse("minecraft:wheat"))
                            && !sample.has(ElesoraComponents.INGREDIENT_INVENTORY.get()),
                    "mature crop source missing or fabricated mass");
            input.add(sample);
        }
        var bread = craft(helper, input, 3, 1);
        var witness = bread.get(ElesoraComponents.CRAFTING_WITNESS.get());
        helper.assertTrue(
                bread.is(Items.BREAD) && witness != null
                        && witness.inputs().stream().flatMap(ref -> ref.observations().stream())
                                .anyMatch(o -> o.key().equals("biological_acquisition")
                                        && o.value().contains("crop_harvest|minecraft:wheat")),
                "crop-to-food source lost");
        helper.assertTrue(!bread.has(ElesoraComponents.INGREDIENT_INVENTORY.get()),
                "unmeasured crop became invented owned matter");
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, bread);
        player.getFoodData().setFoodLevel(10);
        bread.finishUsingItem(level, player);
        var receipt = com.agsl.elesora.materialize.FoodAcquisitionObservation.latest(player).orElseThrow();
        helper.assertTrue(
                bread.isEmpty() && player.getFoodData().getFoodLevel() > 10 && receipt.getInt("count") == 1
                        && "UNMEASURED".equals(receipt.getString("quantity"))
                        && receipt.getList("sources", net.minecraft.nbt.Tag.TAG_STRING).getString(0)
                                .contains("crop_harvest|minecraft:wheat"),
                "actual ingestion did not retain source or invented quantity");
        Elesora.LOGGER.info(
                "cross_system_crop_food_ingestion seed={} wheat=3 bread_consumed=1 source=OBSERVED mass=UNMEASURED",
                level.getSeed());
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void actualCowNativeDeathDropsRecordOnlyObservedBiologicalOutput(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new net.minecraft.core.BlockPos(2, 2, 2));
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "CowField"));
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        var cow = net.minecraft.world.entity.EntityType.COW.create(level);
        cow.setBaby(false);
        cow.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        level.addFreshEntity(cow);
        var bounds = new net.minecraft.world.phys.AABB(pos).inflate(2);
        var existing = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bounds);
        cow.hurt(level.damageSources().playerAttack(player), 1000f);
        var actual = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bounds).stream()
                .filter(e -> !existing.contains(e) && e.getItem().is(Items.BEEF)).toList();
        helper.assertTrue(!actual.isEmpty(), "native cow beef drop did not occur");
        for (var drop : actual) {
            var source = drop.getItem().get(ElesoraComponents.BIOLOGICAL_ACQUISITION.get());
            helper.assertTrue(
                    source != null && "death_drop".equals(source.action())
                            && source.source().equals(ResourceLocation.parse("minecraft:cow"))
                            && !drop.getItem().has(ElesoraComponents.INGREDIENT_INVENTORY.get()),
                    "death drop provenance missing or invented mass");
        }
        Elesora.LOGGER.info("cross_system_cow_death seed={} beef_count={} source=OBSERVED mass=UNMEASURED",
                level.getSeed(), actual.stream().mapToInt(e -> e.getItem().getCount()).sum());
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void actualMossCoverRecipesKeepAlternateBiologicalSource(GameTestHelper helper) {
        var moss = craft(helper, List.of(new ItemStack(Items.STONE_BRICKS), new ItemStack(Items.MOSS_BLOCK)), 2, 1);
        var vines = craft(helper, List.of(new ItemStack(Items.STONE_BRICKS), new ItemStack(Items.VINE)), 2, 1);
        var a = moss.get(ElesoraComponents.CRAFTING_WITNESS.get());
        var b = vines.get(ElesoraComponents.CRAFTING_WITNESS.get());
        helper.assertTrue(
                moss.is(Items.MOSSY_STONE_BRICKS) && vines.is(Items.MOSSY_STONE_BRICKS) && a != null && b != null
                        && a.inputs().stream()
                                .anyMatch(x -> x.item().equals(ResourceLocation.parse("minecraft:moss_block")))
                        && b.inputs().stream().anyMatch(x -> x.item().equals(ResourceLocation.parse("minecraft:vine"))),
                "actual cover recipe erased distinct source");
        helper.assertTrue(
                !moss.has(ElesoraComponents.INGREDIENT_INVENTORY.get())
                        && !vines.has(ElesoraComponents.INGREDIENT_INVENTORY.get()),
                "unmeasured cover fabricated mass");
        Elesora.LOGGER.info("cross_system_moss_cover seed={} native_recipe_sources=moss_block,vine mass=UNMEASURED",
                helper.getLevel().getSeed());
        helper.succeed();
    }

    private static boolean dyeReceipt(ItemStack stack, String key, String value) {
        var witness = stack.get(ElesoraComponents.CRAFTING_WITNESS.get());
        return witness != null
                && witness.outputObservations().stream().anyMatch(o -> o.key().equals(key) && o.value().equals(value));
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void nativeDyeRedyeWashRedyePreservesHistoricalActualInputs(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var color = net.minecraft.core.component.DataComponents.DYED_COLOR;
        var red = craft(helper, List.of(new ItemStack(Items.LEATHER_HELMET), new ItemStack(Items.RED_DYE)), 2, 1);
        helper.assertTrue(red.has(color) && dyeReceipt(red, "native_dye_input_count", "minecraft:red_dye|1")
                && dyeReceipt(red, "dye_retained_quantity", "UNMEASURED"), "first dye input not recorded");
        var second = craft(helper, List.of(red.copy(), new ItemStack(Items.BLUE_DYE)), 2, 1);
        helper.assertTrue(
                second.has(color) && dyeReceipt(second, "native_dye_input_count", "minecraft:blue_dye|1")
                        && dyeReceipt(second, "historical_dye_input_count", "minecraft:red_dye|1"),
                "redye discarded or duplicated first source");
        var pos = helper.absolutePos(new net.minecraft.core.BlockPos(2, 2, 2));
        var water = net.minecraft.world.level.block.Blocks.WATER_CAULDRON.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 2);
        level.setBlockAndUpdate(pos, water);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, second);
        var result = net.minecraft.core.cauldron.CauldronInteraction.DYED_ITEM.interact(water, level, pos, player,
                net.minecraft.world.InteractionHand.MAIN_HAND, second);
        helper.assertTrue(
                result.consumesAction() && !second.has(color)
                        && dyeReceipt(second, "native_dye_wash", "COLOR_REMOVED_MASS_UNMEASURED_NO_RECOVERY")
                        && dyeReceipt(second, "historical_dye_input_count", "minecraft:red_dye|1"),
                "actual wash did not preserve boundary and source history");
        var witness = second.get(ElesoraComponents.CRAFTING_WITNESS.get());
        helper.assertTrue(
                witness.outputObservations().stream().noneMatch(o -> o.key().equals("dyed_rgb"))
                        && !second.has(ElesoraComponents.INGREDIENT_INVENTORY.get()),
                "wash retained stale current color or fabricated inventory");
        var third = craft(helper, List.of(second.copy(), new ItemStack(Items.RED_DYE)), 2, 1);
        helper.assertTrue(
                third.has(color) && dyeReceipt(third, "native_dye_input_count", "minecraft:red_dye|1")
                        && dyeReceipt(third, "historical_dye_input_count", "minecraft:red_dye|1")
                        && dyeReceipt(third, "historical_dye_input_count", "minecraft:blue_dye|1"),
                "post-wash dye history not exact");
        var fourth = craft(helper, List.of(third.copy(), new ItemStack(Items.GREEN_DYE)), 2, 1);
        helper.assertTrue(
                dyeReceipt(fourth, "historical_dye_input_count", "minecraft:red_dye|2")
                        && dyeReceipt(fourth, "historical_dye_input_count", "minecraft:blue_dye|1")
                        && dyeReceipt(fourth, "native_dye_input_count", "minecraft:green_dye|1")
                        && !fourth.has(ElesoraComponents.INGREDIENT_INVENTORY.get()),
                "repeated dye counts not exact or mass invented");
        Elesora.LOGGER.info("cross_system_dye_wash seed={} observed_dye_inputs=4 wash=1 recoverable_mass=UNMEASURED",
                level.getSeed());
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void nativeWoolDyeCountsUnmeasuredCoatingAndRecolorHistory(GameTestHelper helper) {
        var red = craft(helper, List.of(new ItemStack(Items.WHITE_WOOL), new ItemStack(Items.RED_DYE)), 2, 1);
        helper.assertTrue(
                red.is(Items.RED_WOOL) && dyeReceipt(red, "native_dye_input_count", "minecraft:red_dye|1")
                        && !red.has(ElesoraComponents.INGREDIENT_INVENTORY.get()),
                "ordinary wool dye missed actual unmeasured input");
        var blue = craft(helper, List.of(red, new ItemStack(Items.BLUE_DYE)), 2, 1);
        helper.assertTrue(
                blue.is(Items.BLUE_WOOL) && dyeReceipt(blue, "native_dye_input_count", "minecraft:blue_dye|1")
                        && dyeReceipt(blue, "historical_dye_input_count", "minecraft:red_dye|1")
                        && dyeReceipt(blue, "dye_retained_quantity", "UNMEASURED"),
                "native wool recolor lost evidence");
        Elesora.LOGGER.info("cross_system_wool_redye seed={} dye_inputs=2 retention=UNMEASURED",
                helper.getLevel().getSeed());
        helper.succeed();
    }

    private static ItemStack measuredDyeFixture(GameTestHelper helper, net.minecraft.world.item.Item item, int amount) {
        var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
        var reference = com.agsl.elesora.binding.query.CompositionStore.identityOf(id).orElseThrow();
        var basis = WorldMassBasisSavedData.get(helper.getLevel()).compatible(ElementTableHolder.get()).orElseThrow();
        var ledger = new IngredientInventory(basis.basis().fingerprint(),
                List.of(new IngredientInventory.Part(id,
                        List.of(new IngredientInventory.Entry(reference.species(),
                                com.agsl.elesora.binding.compile.IngredientAllocation.Amount.of(amount, 1),
                                reference.traits())))));
        var stack = new ItemStack(item);
        stack.set(ElesoraComponents.INGREDIENT_INVENTORY.get(), ledger);
        return stack;
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void measuredDyeAndWoolConserveBaseAndBothDyesThroughCarpetDivision(GameTestHelper helper) {
        var body = measuredDyeFixture(helper, Items.WHITE_WOOL, 12);
        var red = measuredDyeFixture(helper, Items.RED_DYE, 3);
        var blue = measuredDyeFixture(helper, Items.BLUE_DYE, 5);
        var basis = body.get(ElesoraComponents.INGREDIENT_INVENTORY.get()).basisFingerprint();
        var first = craft(helper, List.of(body, red), 2, 1);
        helper.assertTrue(first.is(Items.RED_WOOL) && IngredientInventoryBalance.check(List.of(body, red),
                List.of(first), basis) == IngredientInventoryBalance.Status.BALANCED,
                "measured wool dye not conserved");
        var next = craft(helper, List.of(first, blue), 2, 1);
        helper.assertTrue(
                next.is(Items.BLUE_WOOL) && IngredientInventoryBalance.check(List.of(body, red, blue), List.of(next),
                        basis) == IngredientInventoryBalance.Status.BALANCED,
                "measured redye lost old input or added matter");
        var owned = next.get(ElesoraComponents.INGREDIENT_INVENTORY.get());
        helper.assertTrue(owned != null && owned.parts().size() >= 3, "measured dye retention not separately sourced");
        var carpet = craft(helper, List.of(next.copy(), next.copy()), 2, 1);
        helper.assertTrue(
                carpet.is(Items.BLUE_CARPET) && carpet.getCount() == 3
                        && IngredientInventoryBalance.check(List.of(next, next), List.of(carpet),
                                basis) == IngredientInventoryBalance.Status.BALANCED,
                "carpet division lost quantified dye inventory");
        var split = carpet.copy();
        var piece = split.split(1);
        helper.assertTrue(IngredientInventoryBalance.check(List.of(carpet), List.of(piece, split),
                basis) == IngredientInventoryBalance.Status.BALANCED, "carpet stack split duplicated material");
        Elesora.LOGGER.info(
                "cross_system_measured_dye_carpet seed={} known_test_fixture=true retained_parts={} output_count=3 conserved=true",
                helper.getLevel().getSeed(), owned.parts().size());
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void measuredArmorDyeRetainsAllInputsAndRefusesUnmodeledWash(GameTestHelper helper) {
        var level = helper.getLevel();
        var body = measuredDyeFixture(helper, Items.LEATHER_HELMET, 20);
        var dye = measuredDyeFixture(helper, Items.RED_DYE, 3);
        var basis = body.get(ElesoraComponents.INGREDIENT_INVENTORY.get()).basisFingerprint();
        var dyed = craft(helper, List.of(body, dye), 2, 1);
        helper.assertTrue(
                dyed.has(net.minecraft.core.component.DataComponents.DYED_COLOR) && IngredientInventoryBalance
                        .check(List.of(body, dye), List.of(dyed), basis) == IngredientInventoryBalance.Status.BALANCED,
                "owned armor dye copied old ledger and lost dye input");
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var pos = helper.absolutePos(new net.minecraft.core.BlockPos(2, 2, 2));
        var water = net.minecraft.world.level.block.Blocks.WATER_CAULDRON.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 2);
        level.setBlockAndUpdate(pos, water);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, dyed);
        var before = dyed.copy();
        var result = net.minecraft.core.cauldron.CauldronInteraction.DYED_ITEM.interact(water, level, pos, player,
                net.minecraft.world.InteractionHand.MAIN_HAND, dyed);
        helper.assertTrue(
                !result.consumesAction() && ItemStack.matches(before, dyed) && level.getBlockState(pos).equals(water),
                "unmodeled wash consumed material or color");
        Elesora.LOGGER.info(
                "cross_system_measured_armor seed={} known_test_fixture=true wash=REJECT_UNMODELED_SOLVENT conserved=true",
                level.getSeed());
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void measuredTextilesKeepAllDyesAcrossActualPlacementAndHarvest(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var pos = helper.absolutePos(new net.minecraft.core.BlockPos(2, 2, 2));
        var body = measuredDyeFixture(helper, Items.WHITE_WOOL, 12);
        var red = measuredDyeFixture(helper, Items.RED_DYE, 3);
        var blue = measuredDyeFixture(helper, Items.BLUE_DYE, 5);
        var wool = craft(helper, List.of(craft(helper, List.of(body, red), 2, 1), blue), 2, 1);
        var carpet = craft(helper, List.of(wool.copy(), wool.copy()), 2, 1).copyWithCount(1);
        for (var original : List.of(wool, carpet)) {
            var held = original.copy();
            var placed = placeOwned(helper, player, pos, held);
            com.agsl.elesora.platform.FinishInteractions.flush(level);
            helper.assertTrue(
                    placed.consumesAction() && held.isEmpty() && ItemStack.matches(original,
                            com.agsl.elesora.platform.FinishInteractions.placedOwnedStack(level, pos).orElseThrow()),
                    "placed textile lost measured dye");
            var bounds = new net.minecraft.world.phys.AABB(pos).inflate(1);
            var existing = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bounds);
            var state = level.getBlockState(pos);
            level.removeBlock(pos, false);
            state.getBlock().playerDestroy(level, player, pos, state, null, new ItemStack(Items.SHEARS));
            var drops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bounds).stream()
                    .filter(e -> !existing.contains(e)).toList();
            helper.assertTrue(
                    drops.size() == 1 && ItemStack.matches(original, drops.getFirst().getItem())
                            && com.agsl.elesora.platform.FinishInteractions.placedOwnedStack(level, pos).isEmpty(),
                    "textile harvest lost or duplicated measured dye");
        }
        Elesora.LOGGER.info(
                "cross_system_measured_textile_placement seed={} wool=1 carpet=1 known_test_fixture=true conserved=true",
                level.getSeed());
        helper.succeed();
    }

    private static ItemStack craft(GameTestHelper helper, List<ItemStack> items, int width, int height) {
        var menu = new AbstractContainerMenu(null, 0) {
            @Override
            public boolean stillValid(Player player) {
                return true;
            }

            @Override
            public ItemStack quickMoveStack(Player player, int slot) {
                return ItemStack.EMPTY;
            }
        };
        var grid = new TransientCraftingContainer(menu, width, height);
        for (int i = 0; i < items.size(); i++) {
            grid.setItem(i, items.get(i));
        }
        var input = grid.asPositionedCraftInput().input();
        var level = helper.getLevel();
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow();
        var output = recipe.value().assemble(input, level.registryAccess());
        return CraftingInventoryOutput.attach(level, grid, recipe, output);
    }
}
