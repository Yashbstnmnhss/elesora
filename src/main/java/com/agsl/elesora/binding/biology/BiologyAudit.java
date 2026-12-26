package com.agsl.elesora.binding.biology;

import com.agsl.elesora.binding.BiologyRules;
import com.agsl.elesora.binding.medium.RoleHolder;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class BiologyAudit {
    private BiologyAudit() {
    }

    public static List<String> audit(BiologyRules rules) {
        List<String> errors = new ArrayList<>();
        Set<ResourceLocation> ids = new LinkedHashSet<>();
        Set<ResourceLocation> duplicates = new LinkedHashSet<>();
        Map<String, ResourceLocation> tagOwners = new LinkedHashMap<>();
        for (OrganSpec organ : OrganHolder.all()) {
            if (!ids.add(organ.id())) {
                errors.add("duplicate organ id: " + organ.id());
            }
            if (organ.elementTag() == null || organ.elementTag().isBlank()) {
                errors.add("organ without element tag: " + organ.id());
            }
            if (organ.environment() != null && EnvironmentHolder.byId(organ.environment()) == null) {
                errors.add("organ " + organ.id() + " uses unknown environment: " + organ.environment());
            }
            for (var role : organ.labileRoles().entrySet()) {
                if (role.getValue() <= 0 || RoleHolder.of(role.getKey()) == null) {
                    errors.add("organ " + organ.id() + " uses invalid labile role: " + role.getKey());
                }
            }
            for (String modifier : organ.modifiers()) {
                if (!rules.modifierTags().contains(modifier)) {
                    errors.add("organ " + organ.id() + " uses unknown modifier: " + modifier);
                }
            }
            for (String tag : organ.tags()) {
                ResourceLocation previous = tagOwners.putIfAbsent(tag, organ.id());
                if (previous != null && !previous.equals(organ.id())) {
                    errors.add("biomass tag " + tag + " is shared by organs " + previous + " and " + organ.id());
                }
            }
            for (ResourceLocation id : organ.ids()) {
                if (!duplicates.add(id)) {
                    continue;
                }
                List<OrganSpec> hits = OrganHolder.matches(id, Set.of());
                if (hits.size() != 1) {
                    errors.add("biomass item hits " + hits.size() + " organs: " + id);
                }
            }
        }
        for (EnvironmentSpec environment : EnvironmentHolder.all()) {
            if (environment.count() < 0) {
                errors.add("negative environment count: " + environment.id());
            }
            if (environment.role() != null && RoleHolder.of(environment.role()) == null) {
                errors.add("environment " + environment.id() + " uses unknown role: " + environment.role());
            }
        }
        if (rules.defaultEnvironment() != null
                && EnvironmentHolder.byId(rules.defaultEnvironment()) == null) {
            errors.add("default environment is not declared: " + rules.defaultEnvironment());
        }
        return List.copyOf(errors);
    }
}
