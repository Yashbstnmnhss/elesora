package com.agsl.elesora.presentation.client;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;

import com.agsl.elesora.Elesora;
import org.jetbrains.annotations.NotNull;

public final class PaletteReloadListener extends SimplePreparableReloadListener<Palette> {
    private static final ResourceLocation LOCATION =
            ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "palette.json");

    @Override
    protected @NotNull Palette prepare(@NotNull ResourceManager manager, @NotNull ProfilerFiller profiler) {
        try {
            Resource resource = manager.getResource(LOCATION).orElse(null);
            if (resource == null) {
                Elesora.LOGGER.warn("palette {} missing, using defaults", LOCATION);
                return Palette.DEFAULT;
            }
            try (InputStream stream = resource.open()) {
                JsonElement json = GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
                return Palette.CODEC.parse(JsonOps.INSTANCE, json).result().orElse(Palette.DEFAULT);
            }
        } catch (Exception e) {
            Elesora.LOGGER.warn("failed to load palette {}: {}", LOCATION, e.getMessage());
            return Palette.DEFAULT;
        }
    }

    @Override
    protected void apply(@NotNull Palette palette, @NotNull ResourceManager manager, @NotNull ProfilerFiller profiler) {
        PaletteHolder.set(palette);
    }
}
