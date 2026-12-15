package com.agsl.elesora.materialize.form;

import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

public final class FormExplosive {
    private FormExplosive() {
    }

    public static boolean explosive(FormProperties properties) {
        return explosive(properties, FormCapabilitiesRules.Holder.get());
    }

    public static boolean explosive(FormProperties properties, FormCapabilitiesRules rules) {
        return properties != null && rules != null
                && FormCapabilities.of(properties, rules).contains(FormCapabilities.EXPLOSIVE);
    }

    public static double power(FormProperties properties) {
        return power(properties, FormCapabilitiesRules.Holder.get());
    }

    public static double power(FormProperties properties, FormCapabilitiesRules rules) {
        if (properties == null || rules == null || !explosive(properties, rules)) {
            return 0.0;
        }
        FormCapabilitiesRules.Explosive explosive = rules.explosive();
        double radius = explosive.radiusBase() + properties.energy() * explosive.radiusEnergyScale();
        return Math.max(0.0, Math.min(explosive.radiusMax(), radius));
    }

    public static boolean detonate(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null
                || !(level.getBlockState(pos).getBlock() instanceof FormBlock form)
                || !(level.getBlockEntity(pos) instanceof FormBlockEntity entity)
                || entity.composition().empty()) {
            return false;
        }
        ElementTable table = ElementTableHolder.get();
        if (table == null || table.elements().isEmpty()) {
            return false;
        }
        double radius = power(FormProperties.of(form.formId(), entity.composition()));
        if (radius <= 0.0) {
            return false;
        }
        level.removeBlock(pos, false);
        level.explode(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                (float) radius, Level.ExplosionInteraction.TNT);
        return true;
    }
}
