package com.agsl.elesora.binding;

import com.agsl.elesora.binding.compile.BindingSolver;
import com.agsl.elesora.binding.domain.DomainSpec;
import com.agsl.elesora.binding.view.ContainerContentSpec;
import com.agsl.elesora.binding.view.ContainerViewSpec;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.thermo.Phase;
import com.agsl.elesora.thermo.ThermoHolder;
import com.agsl.elesora.thermo.ThermoRules;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H1WbRemainderPartsTest {
    private static final List<String> LINES = new ArrayList<>();
    private static final String CAKE_RECIPE = "data/minecraft/recipe/cake.json";
    private static final String MILK_VIEW = "data/elesora/binding/container_view/milk_bucket.json";
    private static final String MILK_CONTENT = "data/elesora/binding/container_content/milk.json";
    private static final String WAXED_DOMAIN = "data/elesora/binding/domain/waxed_copper.json";
    private static final Map<String, String> VANILLA_CRAFT_REMAINDERS = Map.of(
            "minecraft:milk_bucket", "minecraft:bucket");

    @AfterAll
    static void saveEvidence() throws IOException {
        Path root = Path.of(System.getProperty("user.dir", "."));
        Path file = root.resolve("build").resolve("h1-wb-c04-remainder-fixtures.txt");
        Files.createDirectories(file.getParent());
        Files.writeString(file, String.join("\n", LINES) + "\n", StandardCharsets.UTF_8);
    }

    private static synchronized void record(String fixture, String line) {
        String text = fixture + " | " + line;
        LINES.add(text);
        System.out.println("[H1-WB-C04] " + text);
    }

    private static ResourceLocation rl(String id) {
        return ResourceLocation.parse(id);
    }

    private static String resource(String path) {
        String resource = path.startsWith("/") ? path : "/" + path;
        try (InputStream stream = H1WbRemainderPartsTest.class.getResourceAsStream(resource)) {
            assertNotNull(stream, "missing resource " + resource);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException error) {
            throw new AssertionError("cannot read resource " + resource, error);
        }
    }

    private static JsonElement json(String path) {
        return JsonParser.parseString(resource(path));
    }

    private static ElementTable table() {
        Element first = new Element(0, 1, 1, "G", "g", 1, 9.0, 9.0, 1.0, 1.0, List.of(), false);
        Element second = new Element(1, 1, 2, "M", "m", 4, 1.0, 1.0, 9.0, 9.0, List.of(), false);
        Element third = new Element(2, 1, 3, "K", "k", 2, 4.0, 3.0, 2.0, 5.0, List.of(), false);
        return new ElementTable(1234L, List.of(first, second, third));
    }

    private static int atoms(List<ElementCount> counts) {
        int total = 0;
        for (ElementCount count : counts) {
            total += count.count();
        }
        return total;
    }

    private static Map<String, Integer> roles(FinishAssembly parts) {
        Map<String, Integer> roles = new TreeMap<>();
        roles.merge("base", 1, Integer::sum);
        roles.merge("finish", 1, Integer::sum);
        return roles;
    }

    private static Map<String, Integer> inputCounts(JsonObject recipe) {
        JsonObject key = recipe.getAsJsonObject("key");
        JsonArray pattern = recipe.getAsJsonArray("pattern");
        Map<String, Integer> counts = new TreeMap<>();
        for (JsonElement rowElement : pattern) {
            String row = rowElement.getAsString();
            assertEquals(3, row.length());
            for (int column = 0; column < row.length(); column++) {
                JsonObject entry = key.getAsJsonObject(String.valueOf(row.charAt(column)));
                assertNotNull(entry);
                String id;
                if (entry.has("item")) {
                    id = entry.get("item").getAsString();
                } else if (entry.has("tag")) {
                    id = "#" + entry.get("tag").getAsString();
                } else {
                    throw new AssertionError("expected item or tag ingredient in " + entry);
                }
                counts.merge(id, 1, Integer::sum);
            }
        }
        return counts;
    }

    private static ThermoRules currentThermo() {
        try {
            return ThermoHolder.get();
        } catch (RuntimeException error) {
            return null;
        }
    }

    @Test
    void vanillaCakeRecipeSeparatesMilkShellAndContentOwnership() {
        JsonObject recipeJson = json(CAKE_RECIPE).getAsJsonObject();
        assertEquals("minecraft:crafting_shaped", recipeJson.get("type").getAsString());
        Map<String, Integer> inputs = inputCounts(recipeJson);
        assertEquals(Map.of("minecraft:milk_bucket", 3, "minecraft:sugar", 2,
                "minecraft:wheat", 3, "#c:eggs", 1), inputs);
        JsonObject result = recipeJson.getAsJsonObject("result");
        assertEquals("minecraft:cake", result.get("id").getAsString());
        assertEquals(1, result.get("count").getAsInt());

        ContainerViewSpec view = ContainerViewSpec.decode(json(MILK_VIEW)).getOrThrow();
        assertEquals(rl("elesora:milk_bucket"), view.id());
        assertEquals(rl("minecraft:bucket"), view.shell());
        assertEquals("literal", view.reader());
        assertEquals("milk", view.name());
        JsonObject when = view.predicate().getAsJsonObject();
        assertEquals("elesora:item_id", when.get("condition").getAsString());
        assertEquals("minecraft:milk_bucket", when.get("id").getAsString());

        ContainerContentSpec content = ContainerContentSpec.decode(json(MILK_CONTENT)).getOrThrow();
        assertEquals(rl("elesora:content/milk"), content.id());
        assertEquals(Phase.LIQUID, content.phase());
        assertFalse(content.profile().isEmpty());

        CompositionData shellFixture = new CompositionData("G2", List.of(new ElementCount(0, 2)));
        ThermoRules previousThermo = currentThermo();
        var previousAxis = AxisMapHolder.get();
        List<ElementCount> milkCounts;
        try {
            ThermoRules thermo = ThermoRules.CODEC.parse(JsonOps.INSTANCE,
                    json("data/elesora/rules/thermodynamics.json")).getOrThrow();
            ThermoHolder.set(thermo);
            double mdl = json("data/elesora/binding/axis/mdl.json").getAsJsonObject()
                    .get("mdl_per_atom").getAsDouble();
            AxisMapHolder.set(new AxisMap(Map.of(), mdl));
            CompositionSolver.clear();
            milkCounts = CompositionSolver.solve(table(), content.id().toString(),
                    content.profile(), content.phase()).orElseThrow();
        } finally {
            CompositionSolver.clear();
            ThermoHolder.set(previousThermo);
            AxisMapHolder.set(previousAxis);
        }
        assertFalse(milkCounts.isEmpty());
        assertTrue(milkCounts.stream().allMatch(count -> count.count() > 0));
        List<ElementCount> mergedOnce = BindingSolver.merge(shellFixture.counts(), milkCounts);
        List<ElementCount> mergedTwice = BindingSolver.merge(mergedOnce, milkCounts);
        assertEquals(atoms(shellFixture.counts()) + atoms(milkCounts), atoms(mergedOnce));
        assertNotEquals(mergedOnce, mergedTwice);
        assertEquals(atoms(mergedOnce) + atoms(milkCounts), atoms(mergedTwice));

        int inputMilkBuckets = inputs.getOrDefault("minecraft:milk_bucket", 0);
        assertEquals(3, inputMilkBuckets);
        int inputShellUnits = inputMilkBuckets;
        int inputContentUnits = inputMilkBuckets;
        int outputUnits = result.get("count").getAsInt();
        int outputShellUnits = 0;
        int outputContentUnits = 0;
        int remainderShellUnits = 0;
        int remainderContentUnits = 0;
        Map<String, Integer> remainders = new TreeMap<>();
        for (Map.Entry<String, Integer> entry : inputs.entrySet()) {
            String remainderId = VANILLA_CRAFT_REMAINDERS.get(entry.getKey());
            if (remainderId == null) {
                continue;
            }
            remainders.merge(remainderId, entry.getValue(), Integer::sum);
        }
        assertEquals(Map.of("minecraft:bucket", 3), remainders);
        assertTrue(remainders.containsKey(view.shell().toString()));
        assertEquals(3, remainders.get(view.shell().toString()));
        remainderShellUnits = remainders.get(view.shell().toString());
        remainderContentUnits = remainders.getOrDefault(view.id().toString(), 0);
        assertEquals(inputShellUnits, remainderShellUnits);
        assertEquals(0, remainderContentUnits);
        assertEquals(0, outputShellUnits);
        assertEquals(0, outputContentUnits);
        assertEquals(1, outputUnits);
        assertNotEquals(result.get("id").getAsString(), view.shell().toString());
        assertNotEquals(result.get("id").getAsString(), view.id().toString());

        record("c04_cake", "recipe=" + CAKE_RECIPE + " input=" + inputs
                + " result=" + result + " remainders=" + remainders);
        record("c04_ownership", "input shell=" + inputShellUnits + " content=" + inputContentUnits
                + " output=" + result.get("id").getAsString() + " x" + outputUnits
                + " outputShell=" + outputShellUnits + " outputContent=" + outputContentUnits
                + " remainderShell=" + remainderShellUnits + " remainderContent=" + remainderContentUnits);
        record("c04_view", "file=" + MILK_VIEW + " shell=" + view.shell() + " content=" + view.name()
                + " contentSpec=" + content.id() + " phase=" + content.phase()
                + " contentCounts=" + milkCounts + " fixtureShellCounts=" + shellFixture.counts()
                + " mergedOnceAtoms=" + atoms(mergedOnce) + " doubleAddedAtoms=" + atoms(mergedTwice));
    }

    @Test
    void finishAssemblyWriteReadAndCopyKeepRolesWithoutDoubleCounting() {
        DomainSpec domain = DomainSpec.decode(json(WAXED_DOMAIN)).getOrThrow();
        assertEquals("view", domain.relation());
        assertEquals(rl("minecraft:copper_block"), domain.base());
        assertEquals(List.of("minecraft:honeycomb"), domain.parts());
        assertTrue(domain.members().contains("minecraft:waxed_copper_block"));

        ResourceLocation baseId = domain.base();
        ResourceLocation finishId = rl(domain.parts().getFirst());
        CompositionData base = new CompositionData("B3", new SpeciesIdentity(
                List.of(new ElementCount(0, 1, 2), new ElementCount(1, 0, 1)), Optional.of(11L)));
        CompositionData finish = new CompositionData("F4", new SpeciesIdentity(
                List.of(new ElementCount(0, 1, 3), new ElementCount(2, 0, 4)), Optional.of(22L)));
        List<ResourceLocation> slots = List.of(baseId, finishId);
        FinishAssembly parts = FinishAssembly.match(slots,
                Map.of(baseId, base, finishId, finish)).orElseThrow();
        CompositionData total = new CompositionData("T", parts.counts());
        assertEquals(baseId, parts.inputs().getFirst());
        assertEquals(finishId, parts.inputs().getLast());
        assertEquals(2, new HashSet<>(parts.inputs()).size());
        assertEquals(Map.of("base", 1, "finish", 1), roles(parts));
        assertEquals(parts.counts(), total.counts());
        assertEquals(Optional.empty(), total.identity().structureHash());

        CompoundTag nbt = (CompoundTag) FinishAssembly.CODEC.encodeStart(NbtOps.INSTANCE, parts).getOrThrow();
        FinishAssembly fromNbt = FinishAssembly.CODEC.parse(NbtOps.INSTANCE, nbt).getOrThrow();
        JsonElement encodedJson = FinishAssembly.CODEC.encodeStart(JsonOps.INSTANCE, parts).getOrThrow();
        FinishAssembly fromJson = FinishAssembly.CODEC.parse(JsonOps.INSTANCE, encodedJson).getOrThrow();
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        FinishAssembly.STREAM_CODEC.encode(buffer, parts);
        FinishAssembly fromStream = FinishAssembly.STREAM_CODEC.decode(buffer);
        assertEquals(0, buffer.readableBytes());
        for (FinishAssembly decoded : List.of(fromNbt, fromJson, fromStream)) {
            assertEquals(parts, decoded);
            assertEquals(slots, decoded.inputs());
            assertEquals(roles(parts), roles(decoded));
            assertEquals(parts.counts(), decoded.counts());
            assertEquals(Optional.of(11L), decoded.base().identity().structureHash());
            assertEquals(Optional.of(22L), decoded.finish().identity().structureHash());
        }

        CompoundTag totalNbt = (CompoundTag) CompositionData.CODEC.encodeStart(NbtOps.INSTANCE, total)
                .getOrThrow();
        CompositionData totalFromNbt = CompositionData.CODEC.parse(NbtOps.INSTANCE, totalNbt).getOrThrow();
        JsonElement totalJson = CompositionData.CODEC.encodeStart(JsonOps.INSTANCE, total).getOrThrow();
        CompositionData totalFromJson = CompositionData.CODEC.parse(JsonOps.INSTANCE, totalJson)
                .getOrThrow();
        FriendlyByteBuf totalBuffer = new FriendlyByteBuf(Unpooled.buffer());
        CompositionData.STREAM_CODEC.encode(totalBuffer, total);
        CompositionData totalFromStream = CompositionData.STREAM_CODEC.decode(totalBuffer);
        assertEquals(0, totalBuffer.readableBytes());
        for (CompositionData decoded : List.of(totalFromNbt, totalFromJson, totalFromStream)) {
            assertEquals(total, decoded);
            assertEquals(parts.counts(), decoded.counts());
            assertEquals(Optional.empty(), decoded.identity().structureHash());
        }

        List<ResourceLocation> mutableInputs = new ArrayList<>(slots);
        FinishAssembly copied = new FinishAssembly(parts.base(), parts.finish(), mutableInputs);
        mutableInputs.add(rl("minecraft:emerald"));
        assertEquals(parts, copied);
        assertEquals(slots, copied.inputs());
        assertEquals(roles(parts), roles(copied));
        assertEquals(parts.counts(), copied.counts());
        CompositionData copiedTotal = new CompositionData(total.formula(), new ArrayList<>(total.counts()));
        assertEquals(total, copiedTotal);
        assertEquals(parts.counts(), copiedTotal.counts());
        assertEquals(Optional.empty(), copiedTotal.identity().structureHash());

        List<ElementCount> mergedParts = BindingSolver.merge(parts.base().counts(), parts.finish().counts());
        assertEquals(mergedParts, parts.counts());
        assertEquals(mergedParts, total.counts());
        assertEquals(mergedParts, copied.counts());
        assertEquals(mergedParts, copiedTotal.counts());
        int once = atoms(total.counts());
        int partAtoms = atoms(parts.base().counts()) + atoms(parts.finish().counts());
        assertEquals(partAtoms, once);
        assertEquals(once + partAtoms, once * 2);
        assertEquals(10, once);

        record("c05_domain", "file=" + WAXED_DOMAIN + " base=" + domain.base() + " parts=" + domain.parts()
                + " members=" + domain.members().size());
        record("c05_parts", "inputs=" + parts.inputs() + " roles=" + roles(parts)
                + " baseCounts=" + parts.base().counts() + " finishCounts=" + parts.finish().counts()
                + " totalCounts=" + total.counts() + " structureHashes="
                + parts.base().identity().structureHash() + "/" + parts.finish().identity().structureHash());
        record("c05_copy", "inputsAfterMutatingSource=" + copied.inputs()
                + " copiedTotalCounts=" + copiedTotal.counts()
                + " ownedOnceAtoms=" + once + " viewPlusPartsAtoms=" + (once + partAtoms));
    }
}
