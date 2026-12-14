package com.agsl.elesora.thermo;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.util.GsonHelper;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public final class ThermoRulesFixture {
    public static final ThermoRules RULES = load();

    private ThermoRulesFixture() {
    }

    public static void install() {
        ThermoHolder.set(RULES);
    }

    private static ThermoRules load() {
        try (InputStream stream = ThermoRulesFixture.class.getResourceAsStream(
                "/data/elesora/rules/thermodynamics.json")) {
            if (stream == null) {
                throw new IllegalStateException("thermodynamics.json missing from test classpath");
            }
            JsonElement json = GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
            return ThermoRules.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }
}
