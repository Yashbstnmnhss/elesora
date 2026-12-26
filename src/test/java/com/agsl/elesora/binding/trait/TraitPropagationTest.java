package com.agsl.elesora.binding.trait;

import com.agsl.elesora.binding.BindingIdentity;
import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.domain.DomainSpec;
import com.agsl.elesora.binding.domain.DomainHolder;
import com.agsl.elesora.binding.domain.Domains;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class TraitPropagationTest {
    private static final ResourceLocation COLOR = ResourceLocation.parse("elesora:color");
    private static final ResourceLocation SPECIES = ResourceLocation.parse("elesora:wood_species");
    private static final TraitValue WHITE = new TraitValue.Vector(List.of(233.0, 236.0, 236.0));
    private static final TraitValue RED = new TraitValue.Vector(List.of(161.0, 39.0, 34.0));
    private static final TraitValue OAK = symbol("oak");
    private static final TraitValue BIRCH = symbol("birch");

    private static TraitValue symbol(String value) {
        return new TraitValue.Symbol(ResourceLocation.parse("minecraft:" + value));
    }

    @Test
    void inheritsUndeclaredInvariantButKeepsAllowedColor() {
        var base = new TraitSet(Map.of(COLOR, WHITE, SPECIES, OAK));
        var member = new TraitSet(Map.of(COLOR, RED));
        var result = TraitPropagation.exact(base, member, Set.of(COLOR), Set.of(COLOR));
        assertTrue(result.issues().isEmpty());
        assertEquals(new TraitSet(Map.of(COLOR, RED, SPECIES, OAK)), result.traits());
    }

    @Test
    void conflictDoesNotCommitAnyPartialInheritance() {
        var base = new TraitSet(Map.of(COLOR, WHITE, SPECIES, OAK));
        var member = new TraitSet(Map.of(SPECIES, BIRCH));
        var result = TraitPropagation.exact(base, member, Set.of(), Set.of());
        assertEquals(Map.of(SPECIES, TraitMath.Issue.INCOMPATIBLE), result.issues());
        assertEquals(member, result.traits());
    }

    @Test
    void allowedDifferenceNeverCopiesBaseAndRequiredMissingIsDiagnosed() {
        var base = new TraitSet(Map.of(COLOR, WHITE));
        var optional = TraitPropagation.exact(base, TraitSet.EMPTY, Set.of(COLOR), Set.of());
        assertTrue(optional.issues().isEmpty());
        assertEquals(TraitSet.EMPTY, optional.traits());
        var required = TraitPropagation.exact(base, TraitSet.EMPTY, Set.of(COLOR), Set.of(COLOR));
        assertEquals(Map.of(COLOR, TraitMath.Issue.MISSING_INPUT), required.issues());
    }

    @Test
    void targetOnlyTraitRequiresExplicitAllowance() {
        var member = new TraitSet(Map.of(COLOR, RED));
        assertEquals(Map.of(COLOR, TraitMath.Issue.INCOMPATIBLE),
                TraitPropagation.exact(TraitSet.EMPTY, member, Set.of(), Set.of()).issues());
        var allowed = TraitPropagation.exact(TraitSet.EMPTY, member, Set.of(COLOR), Set.of(COLOR));
        assertTrue(allowed.issues().isEmpty());
        assertEquals(member, allowed.traits());
    }

    @Test
    void exactDomainCommitsCompatibleFullIdentityAndLeavesRejectedMemberUntouched() {
        var base = ResourceLocation.parse("elesora:exact_probe_base");
        var good = ResourceLocation.parse("elesora:exact_probe_good");
        var bad = ResourceLocation.parse("elesora:exact_probe_bad");
        var before = CompositionStore.allIdentities();
        var previousDomains = DomainHolder.all();
        var previousParts = PartLedger.slotsAll();
        var baseSpecies = new SpeciesIdentity(List.of(new ElementCount(0, 2)), Optional.empty());
        var originalSpecies = new SpeciesIdentity(List.of(new ElementCount(1, 3)), Optional.empty());
        var badIdentity = new BindingIdentity(originalSpecies, new TraitSet(Map.of(COLOR, RED, SPECIES, BIRCH)));
        try {
            CompositionStore.putIdentity(base, new BindingIdentity(baseSpecies, new TraitSet(Map.of(COLOR, WHITE, SPECIES, OAK))));
            CompositionStore.putIdentity(good, new BindingIdentity(originalSpecies, new TraitSet(Map.of(COLOR, RED))));
            CompositionStore.putIdentity(bad, badIdentity);
            PartLedger.put(bad, List.of(base));
            DomainHolder.set(List.of(new DomainSpec(ResourceLocation.parse("elesora:exact_probe"), "exact", base,
                    List.of(good.toString(), bad.toString()), List.of(), 0.0, null, Set.of(COLOR), Set.of(COLOR))));
            var report = Domains.apply();
            assertEquals(1, report.members());
            assertEquals(new BindingIdentity(baseSpecies, new TraitSet(Map.of(COLOR, RED, SPECIES, OAK))),
                    CompositionStore.identityOf(good).orElseThrow());
            assertEquals(base, Domains.exactBase(good));
            assertEquals(badIdentity, CompositionStore.identityOf(bad).orElseThrow());
            assertNull(Domains.exactBase(bad));
            assertEquals(List.of(base), PartLedger.slotsOf(bad));
        } finally {
            CompositionStore.clear();
            before.forEach(CompositionStore::putIdentity);
            CompositionSolver.clear();
            PartLedger.clear();
            previousParts.forEach(PartLedger::put);
            DomainHolder.set(previousDomains);
            Domains.apply();
        }
    }

    @Test
    void exactAssemblyPreservationRequiresResolvedPartsAndKeepsMultiplicity() {
        var before = CompositionStore.allIdentities();
        var previousParts = PartLedger.slotsAll();
        var previousDomains = DomainHolder.all();
        var base = ResourceLocation.parse("elesora:assembly_base");
        var member = ResourceLocation.parse("elesora:assembly_member");
        var part = ResourceLocation.parse("elesora:assembly_part");
        try {
            CompositionStore.put(base, List.of(new ElementCount(0, 2)));
            CompositionStore.put(part, List.of(new ElementCount(0, 1)));
            CompositionStore.put(member, List.of(new ElementCount(1, 1)));
            DomainHolder.set(List.of(new DomainSpec(ResourceLocation.parse("elesora:assembly_probe"),
                    "exact", base, List.of(member.toString()), List.of(), 0, null, Set.of(), Set.of(), true)));
            PartLedger.remove(base);
            assertEquals(0, Domains.apply().members());
            assertNull(Domains.exactBase(member));
            PartLedger.put(base, List.of(part, part));
            assertEquals(1, Domains.apply().members());
            assertEquals(List.of(part, part), PartLedger.slotsOf(member));
            assertEquals(Set.of(member), Domains.unitExactMembers());
            assertEquals(CompositionStore.get(base), CompositionStore.get(member));
        } finally {
            CompositionStore.clear();
            before.forEach(CompositionStore::putIdentity);
            CompositionSolver.clear();
            PartLedger.clear();
            previousParts.forEach(PartLedger::put);
            DomainHolder.set(previousDomains);
            Domains.apply();
        }
    }

    @Test
    void acceptedLinkInheritsLateBaseTraitAndRespectsAllowedDifference() {
        var member = new TraitSet(Map.of(COLOR, RED));
        var source = new TraitPropagation.Source(new TraitSet(Map.of(COLOR, WHITE, SPECIES, OAK)),
                Set.of(COLOR), Set.of(COLOR));
        var result = TraitPropagation.reconcile(member, List.of(source), new TraitMath.Result(TraitSet.EMPTY, Map.of()));
        assertTrue(result.issues().isEmpty());
        assertEquals(new TraitSet(Map.of(COLOR, RED, SPECIES, OAK)), result.traits());
    }

    @Test
    void unresolvedLinkedBaseBlocksRecipeGuessAndConflictDoesNotOverwrite() {
        var oak = new TraitSet(Map.of(SPECIES, OAK));
        var birch = new TraitSet(Map.of(SPECIES, BIRCH));
        var absent = new TraitPropagation.Source(TraitSet.EMPTY, Set.of(), Set.of());
        var known = new TraitPropagation.Source(oak, Set.of(), Set.of());
        var recipe = new TraitMath.Result(birch, Map.of());
        var pending = TraitPropagation.reconcile(TraitSet.EMPTY, List.of(absent), recipe);
        assertEquals(TraitSet.EMPTY, pending.traits());
        assertEquals(TraitMath.Issue.MISSING_INPUT, pending.issues().get(SPECIES));
        var conflict = TraitPropagation.reconcile(TraitSet.EMPTY, List.of(known), recipe);
        assertEquals(TraitSet.EMPTY, conflict.traits());
        assertEquals(TraitMath.Issue.INCOMPATIBLE, conflict.issues().get(SPECIES));
        var declared = TraitPropagation.reconcile(birch, List.of(known), new TraitMath.Result(TraitSet.EMPTY, Map.of()));
        assertEquals(birch, declared.traits());
        assertEquals(TraitMath.Issue.INCOMPATIBLE, declared.issues().get(SPECIES));
    }

    @Test
    void missingRecipeTraitIsDiagnosedButDeclaredTargetColorIsNotReplaced() {
        var target = new TraitSet(Map.of(COLOR, RED));
        var result = TraitPropagation.reconcile(target, List.of(),
                new TraitMath.Result(TraitSet.EMPTY, Map.of(COLOR, TraitMath.Issue.INCOMPATIBLE,
                        SPECIES, TraitMath.Issue.MISSING_INPUT)));
        assertEquals(target, result.traits());
        assertEquals(Map.of(SPECIES, TraitMath.Issue.MISSING_INPUT), result.issues());
    }

    @Test
    void onlyDeclaredColorDomainsAllowAndRequireColor() throws Exception {
        var dir = Path.of("src/main/resources/data/elesora/binding/domain");
        for (var name : List.of("concrete", "concrete_powder", "glazed_terracotta", "stained_glass",
                "stained_glass_pane", "terracotta", "wool")) {
            var spec = DomainSpec.decode(JsonParser.parseString(Files.readString(dir.resolve(name + ".json"))))
                    .getOrThrow();
            assertEquals(Set.of(COLOR), spec.traitDifferences(), name);
            assertEquals(Set.of(COLOR), spec.requiredTraits(), name);
        }
        var old = DomainSpec.decode(JsonParser.parseString("""
                {"id":"elesora:test","base":"minecraft:oak_log","members":["minecraft:oak_wood"]}
                """)).getOrThrow();
        assertTrue(old.traitDifferences().isEmpty());
        assertTrue(old.requiredTraits().isEmpty());
    }
}
