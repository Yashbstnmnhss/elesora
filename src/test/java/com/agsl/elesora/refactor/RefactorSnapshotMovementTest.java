package com.agsl.elesora.refactor;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefactorSnapshotMovementTest {
    private static final Path SRC = Path.of("src/main/java/com/agsl/elesora/rules");
    private static final Path LISTENER = SRC.resolve("RulesReloadListener.java");
    private static final Path SNAPSHOT = SRC.resolve("RulesSnapshot.java");
    private static final Path VIEWS = SRC.resolve("ViewSpecs.java");
    private static final String RELOAD_REGION_HASH =
            "ed59280fcae97c54df9e00a5704f2c804b62639b5ba0cb729a4bae4df62962ce";

    private static final List<String> VIEW_BASELINE = List.of(
            "blockProperties : Map<ResourceLocation, BlockProperties>",
            "reactions : List<ReactionSpec>",
            "roles : List<RoleSpec>",
            "media : List<MediumSpec>",
            "conversions : List<ConversionSpec>",
            "domains : List<DomainSpec>",
            "traitRules : List<TraitRuleSpec>",
            "palette : Map<String, String>",
            "assets : Map<String, String>",
            "containerViews : List<ContainerViewSpec>",
            "containerContents : List<ContainerContentSpec>",
            "primitiveSpecs : List<PrimitiveSpec>",
            "fieldSpecs : List<FieldSpec>",
            "structureSpecs : List<StructureSpec>",
            "classSpecs : List<ClassSpec>",
            "absorbents : List<AbsorbentSpec>",
            "motifs : List<MotifSpec>",
            "sources : List<SourceSpec>",
            "atmospheres : List<AtmosphereSpec>",
            "recipeOutputs : Set<ResourceLocation>",
            "recipeInputs : Set<ResourceLocation>",
            "jsonRecipes : List<RecipeJsonHolder.JsonRecipe>",
            "isotopes : IsotopeRules",
            "potionContents : PotionContentRules",
            "potions : List<PotionSpec>",
            "solverStages : List<String>",
            "gas : GasRules",
            "fluid : FluidRules",
            "extraction : ExtractionRules",
            "heat : HeatRules",
            "porosity : PorosityRules",
            "reservoir : ReservoirRules",
            "debugScene : DebugSceneRules",
            "formProperties : FormPropertiesRules",
            "formKinetics : FormKineticsRules",
            "formConversions : FormConversionRules",
            "formCapabilities : FormCapabilitiesRules",
            "fireworkRules : FireworkRules",
            "contentHash : long"
    );

    private static final List<String> SNAPSHOT_BASELINE = List.of(
            "law : PeriodicLaw",
            "names : MarkovNames",
            "tags : TagRules",
            "localized : Map<String, Map<String, String>>",
            "thermo : ThermoRules",
            "kinetics : KineticsRules",
            "binding : BindingRules",
            "ambient : AmbientProfile",
            "containers : ContainerRules",
            "mass : MassRules",
            "properties : PropertyRules",
            "biology : BiologyRules",
            "objects : ObjectRules",
            "continuity : ContinuityRules",
            "axes : AxisMap",
            "niches : List<NicheSpec>",
            "volumes : VolumeRules",
            "minerals : MineralRules",
            "lootItems : Set<ResourceLocation>",
            "entityDrops : Set<ResourceLocation>",
            "values : Map<ResourceLocation, NumberProvider>",
            "counts : Map<ResourceLocation, NumberProvider>",
            "predicates : Map<ResourceLocation, JsonElement>",
            "materialClasses : MaterialClasses",
            "forms : FormRules",
            "alloys : List<AlloySpec>",
            "storage : List<StorageSpec>",
            "geoEnvironments : List<GeoEnvironmentSpec>",
            "equipmentRules : EquipmentRules",
            "equipment : Map<ResourceLocation, EquipmentSpec>",
            "views : ViewSpecs",
            "organs : List<OrganSpec>",
            "environments : List<EnvironmentSpec>",
            "enchantRules : EnchantRules",
            "namingRules : NamingRules",
            "biomassGenerated : boolean",
            "entitySources : Map<ResourceLocation, Set<ResourceLocation>>"
    );

    private static final List<String> PUBLISH_BASELINE = List.of(
            "ElesoraRules.set",
            "TagRegistry.set",
            "LocalizedNames.set",
            "EnchantRules.Holder.set",
            "NamingRules.Holder.set",
            "ThermoHolder.set",
            "KineticsHolder.set",
            "BindingRulesHolder.set",
            "NumberProviders.set",
            "AmbientProfileHolder.set",
            "ContainerRulesHolder.set",
            "MassRulesHolder.set",
            "PropertyRulesHolder.set",
            "BiologyRulesHolder.set",
            "OrganHolder.set",
            "EnvironmentHolder.set",
            "ObjectRulesHolder.set",
            "ContinuityHolder.set",
            "AxisMapHolder.set",
            "NicheHolder.set",
            "VolumeHolder.set",
            "MineralHolder.set",
            "AlloyHolder.set",
            "StorageHolder.set",
            "GeoEnvironmentHolder.set",
            "EquipmentRulesHolder.set",
            "EquipmentHolder.set",
            "LootSourceHolder.set",
            "PredicateSpecs.set",
            "MaterialClassesHolder.set",
            "BlockPropertiesHolder.set",
            "ReactionHolder.set",
            "RoleHolder.set",
            "MediumHolder.set",
            "ConversionHolder.set",
            "DomainHolder.set",
            "TraitRules.set",
            "ColorRules.set",
            "AssetIndex.set",
            "ContainerViewSpec.Holder.set",
            "ContainerContentSpec.Holder.set",
            "PrimitiveSpec.Holder.set",
            "FieldSpec.Holder.set",
            "StructureSpec.Holder.set",
            "ClassSpec.Holder.set",
            "AbsorbentSpec.Holder.set",
            "MotifSpec.Holder.set",
            "SourceHolder.set",
            "AtmosphereHolder.set",
            "RecipeJsonHolder.set",
            "IsotopeRules.set",
            "PotionContentRules.set",
            "PotionBinding.Holder.set",
            "SolverStages.set",
            "GasRulesHolder.set",
            "FluidRules.set",
            "ExtractionRules.Holder.set",
            "HeatRules.Holder.set",
            "PorosityRules.Holder.set",
            "ReservoirRules.Holder.set",
            "DebugSceneRules.Holder.set",
            "FormRulesHolder.set",
            "FormPropertiesRules.Holder.set",
            "FormKineticsRules.Holder.set",
            "FormConversionRules.Holder.set",
            "FormCapabilitiesRules.Holder.set",
            "FireworkRulesHolder.set"
    );

    @Test
    void viewSpecsFieldsMatchBaselineInOrder() throws Exception {
        List<String> actual = parseFields(SRC.resolve("ViewSpecs.java"), "ViewSpecs");
        assertEquals(VIEW_BASELINE, actual, "ViewSpecs field order/types changed");
        assertShape("com.agsl.elesora.rules.ViewSpecs", VIEW_BASELINE);
    }

    @Test
    void rulesSnapshotFieldsMatchBaselineInOrder() throws Exception {
        List<String> actual = parseFields(SRC.resolve("RulesSnapshot.java"), "RulesSnapshot");
        assertEquals(SNAPSHOT_BASELINE, actual, "RulesSnapshot field order/types changed");
        assertShape("com.agsl.elesora.rules.RulesSnapshot", SNAPSHOT_BASELINE);
    }

    @Test
    void recordsAreTopLevelAndDeclaredOnce() throws IOException {
        for (String line : Files.readAllLines(LISTENER, StandardCharsets.UTF_8)) {
            assertFalse(line.contains("record ViewSpecs") || line.contains("record RulesSnapshot"),
                    "records must not stay nested in the listener: " + line);
        }
        int viewCount = 0;
        int snapshotCount = 0;
        try (var walk = Files.walk(Path.of("src/main/java"))) {
            for (Path path : walk.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
                for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                    if (line.contains("record ViewSpecs(")) {
                        viewCount++;
                    }
                    if (line.contains("record RulesSnapshot(")) {
                        snapshotCount++;
                    }
                }
            }
        }
        assertEquals(1, viewCount, "exactly one ViewSpecs declaration");
        assertEquals(1, snapshotCount, "exactly one RulesSnapshot declaration");
        for (String name : List.of("ViewSpecs", "RulesSnapshot")) {
            Path file = SRC.resolve(name + ".java");
            assertTrue(Files.isRegularFile(file), "missing " + file);
            String text = Files.readString(file, StandardCharsets.UTF_8);
            assertTrue(text.contains("package com.agsl.elesora.rules;"), name + " package");
            assertTrue(text.contains("record " + name + "("), name + " declaration");
            assertFalse(text.contains("private record"), name + " must not be private");
        }
    }

    @Test
    void prepareConstructOrderUnchanged() throws IOException {
        String text = Files.readString(LISTENER, StandardCharsets.UTF_8);
        int view = text.indexOf("new ViewSpecs(");
        int snapshot = text.indexOf("new RulesSnapshot(");
        assertTrue(view >= 0 && snapshot >= 0, "both records must be constructed in prepare");
        assertTrue(view < snapshot, "ViewSpecs must be constructed before RulesSnapshot");
        assertEquals(view, text.lastIndexOf("new ViewSpecs("), "single ViewSpecs construction");
        assertEquals(snapshot, text.lastIndexOf("new RulesSnapshot("), "single RulesSnapshot construction");
        int join = text.indexOf("RulesSnapshot snapshot = prepared.join();");
        int views = text.indexOf("ViewSpecs views = snapshot.views();");
        assertTrue(join >= 0 && views > join, "apply must read the snapshot before its views");
    }

    @Test
    void applyPublishOrderUnchanged() throws IOException {
        String text = Files.readString(LISTENER, StandardCharsets.UTF_8);
        int from = text.indexOf("RulesSnapshot snapshot = prepared.join();");
        int to = text.indexOf("}, applyExecutor);");
        assertTrue(from >= 0 && to > from, "apply block not found");
        List<String> actual = new ArrayList<>();
        for (String line : text.substring(from, to).lines().toList()) {
            String trimmed = line.trim();
            if (trimmed.matches("[A-Za-z_][A-Za-z0-9_.]*\\.set\\(.*")) {
                actual.add(trimmed.substring(0, trimmed.indexOf('(')));
            }
        }
        assertEquals(PUBLISH_BASELINE, actual, "apply publish order changed");
    }

    @Test
    void recordsStayOutOfTheListener() throws Exception {
        String text = Files.readString(LISTENER, StandardCharsets.UTF_8);
        assertFalse(text.contains("private record RulesSnapshot"),
                "RulesSnapshot must stay out of the listener (R12/R13 invariant)");
        assertFalse(text.contains("private record ViewSpecs"),
                "ViewSpecs must stay out of the listener (R12/R13 invariant)");
        assertTrue(Files.isRegularFile(SNAPSHOT), "top-level RulesSnapshot must exist");
        assertTrue(Files.isRegularFile(VIEWS), "top-level ViewSpecs must exist");
    }

    private static void assertShape(String className, List<String> baseline) throws Exception {
        Class<?> type = Class.forName(className);
        assertTrue(type.isRecord(), className + " must be a record");
        assertEquals(null, type.getEnclosingClass(), className + " must be top-level");
        assertEquals("com.agsl.elesora.rules", type.getPackageName(), className + " package");
        int modifiers = type.getModifiers();
        assertFalse(Modifier.isPublic(modifiers), className + " must stay package-private");
        assertFalse(Modifier.isPrivate(modifiers), className + " must be visible to the listener");
        RecordComponent[] components = type.getRecordComponents();
        assertEquals(baseline.size(), components.length, className + " component count");
        for (int i = 0; i < components.length; i++) {
            String expected = baseline.get(i);
            int split = expected.indexOf(" : ");
            String name = expected.substring(0, split);
            String erasure = expected.substring(split + 3).split("<", 2)[0].trim();
            assertEquals(name, components[i].getName(), className + " component " + i);
            assertEquals(erasure, components[i].getType().getSimpleName(), className + " type of " + name);
        }
    }

    private static List<String> parseFields(Path file, String name) throws IOException {
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        int start = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).contains("record " + name + "(")) {
                start = i;
                break;
            }
        }
        assertTrue(start >= 0, "record " + name + " not found in " + file);
        String first = lines.get(start);
        StringBuilder body = new StringBuilder(first.substring(first.indexOf('(') + 1));
        for (int i = start + 1; i < lines.size(); i++) {
            body.append(' ').append(lines.get(i).trim());
        }
        List<String> result = new ArrayList<>();
        for (String part : splitTopLevel(beforeTopLevelClose(body.toString()))) {
            String normalized = part.replaceAll("\\s+", " ").trim();
            if (normalized.isEmpty()) {
                continue;
            }
            int space = normalized.lastIndexOf(' ');
            result.add(normalized.substring(space + 1) + " : " + normalized.substring(0, space));
        }
        return result;
    }

    private static String beforeTopLevelClose(String text) {
        int depth = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '<') {
                depth++;
            } else if (c == '>') {
                depth--;
            } else if (c == ')' && depth == 0) {
                return text.substring(0, i);
            }
        }
        return text;
    }

    private static List<String> splitTopLevel(String text) {
        List<String> parts = new ArrayList<>();
        int depth = 0;
        int from = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '<') {
                depth++;
            } else if (c == '>') {
                depth--;
            } else if (c == ',' && depth == 0) {
                parts.add(text.substring(from, i));
                from = i + 1;
            }
        }
        parts.add(text.substring(from));
        return parts;
    }
}
