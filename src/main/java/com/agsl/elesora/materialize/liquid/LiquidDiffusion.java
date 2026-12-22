package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

final class LiquidDiffusion {
    record Exchange(ContentCell first, ContentCell second) {}

    private LiquidDiffusion() {}

    static Exchange plan(ElementTable table, ContentCell first, List<AABB> firstShape,
                         ContentCell second, List<AABB> secondShape, Direction direction) {
        if (table == null || first.empty() || second.empty()) {
            return null;
        }
        var firstLayers = LiquidLayers.of(table, first);
        var secondLayers = LiquidLayers.of(table, second);
        var firstFaces = new WettedFaces(firstLayers, firstShape);
        var secondFaces = new WettedFaces(secondLayers, secondShape);
        double[][] areas = firstFaces.contactAreas(secondFaces, direction);
        int firstIndex = -1;
        int secondIndex = -1;
        double best = 0.0;
        for (int i = 0; i < firstLayers.size(); i++) {
            var a = firstLayers.get(i);
            for (int j = 0; j < secondLayers.size(); j++) {
                var b = secondLayers.get(j);
                double score = areas[i][j] * Math.min(a.volume(), b.volume());
                if (!(score > best)) {
                    continue;
                }
                ContentCell left = new ContentCell(a.volume(), a.amounts(), first.temperature());
                ContentCell right = new ContentCell(b.volume(), b.amounts(), second.temperature());
                if (!different(left, right) || !LiquidReaction.matches(table, left, right)
                        && !Miscibility.miscible(table, left, right)) {
                    continue;
                }
                best = score;
                firstIndex = i;
                secondIndex = j;
            }
        }
        if (firstIndex < 0) {
            return null;
        }
        var firstContact = new ArrayList<Double>(firstLayers.size());
        var secondContact = new ArrayList<Double>(secondLayers.size());
        for (int i = 0; i < firstLayers.size(); i++) {
            firstContact.add(i == firstIndex ? 1.0 : 0.0);
        }
        for (int i = 0; i < secondLayers.size(); i++) {
            secondContact.add(i == secondIndex ? 1.0 : 0.0);
        }
        double volume = best * Math.clamp(FluidRules.get().mixing().diffusionRate(), 0.0, 1.0);
        var fromFirst = LiquidTransfer.planContact(table, first, volume, firstContact);
        var fromSecond = LiquidTransfer.planContact(table, second, volume, secondContact);
        if (fromFirst == null || fromSecond == null
                || Math.abs(fromFirst.target().volume() - fromSecond.target().volume()) > volume * 1.0e-9) {
            return null;
        }
        ContentCell nextFirst = LiquidTransfer.credit(table, fromFirst.source(), fromSecond.target());
        ContentCell nextSecond = LiquidTransfer.credit(table, fromSecond.source(), fromFirst.target());
        return nextFirst == null || nextSecond == null ? null : new Exchange(nextFirst, nextSecond);
    }

    private static boolean different(ContentCell first, ContentCell second) {
        var species = new HashSet<>(first.moles().keySet());
        species.addAll(second.moles().keySet());
        for (CompositionData part : species) {
            double a = first.moles().getOrDefault(part, 0.0) / first.volume();
            double b = second.moles().getOrDefault(part, 0.0) / second.volume();
            if (Math.abs(a - b) > Math.max(a, b) * 1.0e-4) {
                return true;
            }
        }
        return false;
    }
}
