package com.agsl.elesora.platform.command.mvp;

import com.agsl.elesora.binding.AlloyHolder;
import com.agsl.elesora.binding.AlloySpec;
import com.agsl.elesora.binding.Bundle;
import com.agsl.elesora.binding.EquipmentDerivation;
import com.agsl.elesora.binding.EquipmentHolder;
import com.agsl.elesora.binding.EquipmentRules;
import com.agsl.elesora.binding.EquipmentRulesHolder;
import com.agsl.elesora.binding.EquipmentSpec;
import com.agsl.elesora.binding.PartLedger;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class EquipmentCommand {
    private EquipmentCommand() {
    }

    public static void addTo(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(Commands.literal("equipment")
                .executes(context -> {
                    ItemStack stack = MvpTargets.held(context.getSource());
                    send(context.getSource(), report(MvpTargets.itemId(stack)));
                    return 1;
                }));
    }

    public static String report(ResourceLocation id) {
        EquipmentSpec spec = EquipmentHolder.byId(id);
        AlloySpec alloy = AlloyHolder.byResult(id);
        if (spec == null && alloy == null) {
            return "equipment " + id + " no equipment/alloy binding";
        }
        EquipmentRules rules = EquipmentRulesHolder.get();
        StringBuilder text = new StringBuilder("equipment ").append(id);
        if (spec != null) {
            text.append(" kind=").append(spec.kind())
                    .append(" durability=").append(spec.durability())
                    .append(" speed=").append(spec.speed())
                    .append(" defense=").append(spec.totalDefense())
                    .append(" toughness=").append(spec.toughness());
        }
        if (alloy != null) {
            text.append(" alloyParts=").append(alloy.parts())
                    .append(" alloyMass=").append(round(alloy.mass(part -> rules.density(part.toString()))));
        }
        if (spec != null) {
            Bundle bundle = alloy == null ? partsBundle(id) : alloy.bundle();
            EquipmentDerivation.Stats stats = EquipmentDerivation.derive(bundle, rules);
            List<String> deviations = EquipmentDerivation.audit(spec, bundle, rules);
            text.append(" derivedDurability=").append(stats.durability())
                    .append(" derivedSpeed=").append(stats.speed())
                    .append(" derivedDefense=").append(stats.defense())
                    .append(" derivedToughness=").append(stats.toughness())
                    .append(" audit=").append(deviations);
        }
        return text.toString();
    }

    private static Bundle partsBundle(ResourceLocation id) {
        Map<String, Double> raw = new LinkedHashMap<>();
        for (ResourceLocation part : PartLedger.partsOf(id)) {
            raw.merge(part.toString(), 1.0, Double::sum);
        }
        return Bundle.normalize(raw);
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private static void send(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), false);
    }
}
