package com.agsl.elesora.binding.form;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;

public final class FormProjection {
    public enum Status {
        OK,
        UNKNOWN,
        VIOLATION
    }

    public record Result(ResourceLocation form, FormRules.Placement placement, Status status) {
        public boolean unknown() {
            return status == Status.UNKNOWN;
        }

        public boolean violation() {
            return status == Status.VIOLATION;
        }
    }

    private FormProjection() {
    }

    public static Result of(ResourceLocation target) {
        FormRules.Rule rule = FormRulesHolder.get().match(target);
        if (rule == null) {
            return new Result(null, null, Status.UNKNOWN);
        }
        return new Result(rule.id(), rule.placement(),
                compatible(rule.placement(), target) ? Status.OK : Status.VIOLATION);
    }

    private static boolean compatible(FormRules.Placement placement, ResourceLocation target) {
        Item item = target == null ? null : BuiltInRegistries.ITEM.get(target);
        boolean blockItem = item instanceof BlockItem;
        return switch (placement) {
            case ITEM -> item != null;
            case BLOCK -> blockItem;
        };
    }
}
