package com.agsl.elesora.materialize.liquid.presentation;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.FluidProperties;
import com.agsl.elesora.materialize.liquid.equilibrium.AqueousView;
import com.agsl.elesora.materialize.liquid.equilibrium.LiquidEquilibrium;
import com.agsl.elesora.materialize.liquid.equilibrium.LiquidEquilibriumCache;
import com.agsl.elesora.materialize.liquid.equilibrium.PhaseAllocation;
import com.agsl.elesora.materialize.liquid.world.LiquidFlowSystem;
import com.agsl.elesora.materialize.liquid.world.LiquidProjection;
import com.agsl.elesora.rules.RulesReloadListener;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class LiquidViewBuilder {
    private LiquidViewBuilder() {
    }

    public static LiquidView build(ElementTable table, Map<BlockPos, FluidContent> snapshot,
                                   Set<CompositionData> waterLikeSpecies,
                                   CompositionData primaryWater,
                                   LiquidFlowSystem.Geometry geometry) {
        if (table == null || snapshot == null || snapshot.isEmpty() || geometry == null) {
            return LiquidView.empty();
        }
        return build(table, snapshot, waterLikeSpecies, primaryWater, geometry,
                LiquidEquilibriumCacheHolder.cache);
    }

    public static LiquidView build(ElementTable table, Map<BlockPos, FluidContent> snapshot,
                                   Set<CompositionData> waterLikeSpecies,
                                   CompositionData primaryWater,
                                   LiquidFlowSystem.Geometry geometry,
                                   LiquidEquilibriumCache cache) {
        if (table == null || snapshot == null || snapshot.isEmpty() || geometry == null) {
            return LiquidView.empty();
        }
        FluidRules rules = FluidRules.get();
        FluidRules.Aqueous aqueousRules = rules.v1().aqueous();
        FluidRules.Interaction interaction = rules.v1().interaction();
        LiquidEquilibriumCache equilibriumCache = cache == null
                ? LiquidEquilibriumCacheHolder.cache : cache;
        long ruleHash = RulesReloadListener.contentHash();
        TreeMap<BlockPos, FluidContent> ordered = new TreeMap<>();
        for (Map.Entry<BlockPos, FluidContent> entry : snapshot.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null && !entry.getValue().empty()) {
                ordered.put(entry.getKey(), entry.getValue());
            }
        }
        List<LiquidView.Cell> cells = new ArrayList<>(ordered.size());
        for (Map.Entry<BlockPos, FluidContent> entry : ordered.entrySet()) {
            BlockPos pos = entry.getKey();
            FluidContent content = entry.getValue();
            LiquidProjection.View projection = LiquidProjection.of(table, content,
                    geometry.capacity(pos));
            AqueousView aqueous = AqueousView.of(table, content, waterLikeSpecies, primaryWater,
                    aqueousRules);
            LiquidEquilibrium.Result equilibrium = equilibriumCache.solve(table, content,
                    interaction, ruleHash);
            FluidProperties properties = aqueous.properties();
            int phaseCount = equilibrium.evaluated() ? equilibrium.phases().size() : 0;
            List<LiquidView.Layer> layers = new ArrayList<>();
            if (equilibrium.evaluated() && !equilibrium.phases().isEmpty()) {
                for (PhaseAllocation phase : equilibrium.phases()) {
                    if (!(phase.volume() > 0.0)) {
                        continue;
                    }
                    FluidContent phaseContent = new FluidContent(phase.amounts(), content.temperature());
                    AqueousView phaseView = AqueousView.of(table, phaseContent, waterLikeSpecies,
                            primaryWater, aqueousRules);
                    layers.add(new LiquidView.Layer(phase.volume(),
                            anchorTint(projection.anchorRole(), phaseView.properties().tint())));
                }
            } else if (projection.volume() > 0.0) {
                layers.add(new LiquidView.Layer(projection.volume(),
                        anchorTint(projection.anchorRole(), properties.tint())));
            }
            cells.add(new LiquidView.Cell(pos.asLong(), projection.volume(), projection.fraction(),
                    projection.vanillaLevel(), projection.source(), aqueous.aqueous(),
                    properties.hot(), aqueous.waterLikeFraction(), aqueous.temperature(),
                    phaseCount, anchorTint(projection.anchorRole(), properties.tint()), layers));
        }
        return new LiquidView(cells);
    }

    private static int anchorTint(String role, int fallback) {
        if (role == null || "neutral".equals(role) || "hot".equals(role)) {
            return fallback;
        }
        FluidRules.Anchor anchor = FluidRules.get().anchor(role);
        return anchor == null ? fallback : anchor.tint();
    }

    private static final class LiquidEquilibriumCacheHolder {
        private static final LiquidEquilibriumCache cache = new LiquidEquilibriumCache(64);
    }
}
