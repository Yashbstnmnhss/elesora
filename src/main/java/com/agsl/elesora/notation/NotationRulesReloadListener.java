package com.agsl.elesora.notation;

import com.agsl.elesora.Elesora;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.NotNull;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public final class NotationRulesReloadListener extends SimplePreparableReloadListener<NotationRules> {
    public static final NotationRulesReloadListener INSTANCE = new NotationRulesReloadListener();

    private static final ResourceLocation LOCATION =
            ResourceLocation.parse(Elesora.MODID + ":rules/notation.json");

    private NotationRulesReloadListener() {
    }

    @Override
    protected @NotNull NotationRules prepare(@NotNull ResourceManager manager, @NotNull ProfilerFiller profiler) {
        try {
            Resource resource = manager.getResource(LOCATION).orElse(null);
            if (resource == null) {
                Elesora.LOGGER.warn("notation rules {} missing, using defaults", LOCATION);
                return NotationRules.DEFAULT;
            }
            try (InputStream stream = resource.open()) {
                JsonElement json = GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
                return NotationRules.CODEC.parse(JsonOps.INSTANCE, json)
                        .result().orElse(NotationRules.DEFAULT);
            }
        } catch (Exception error) {
            Elesora.LOGGER.warn("failed to load notation rules {}: {}", LOCATION, error.getMessage());
            return NotationRules.DEFAULT;
        }
    }

    @Override
    protected void apply(@NotNull NotationRules rules, @NotNull ResourceManager manager,
                         @NotNull ProfilerFiller profiler) {
        NotationRulesHolder.set(rules);
        Elesora.LOGGER.info("notation: {} tags, {} shortcuts", rules.tags().size(), rules.shortcuts().size());
    }
}
