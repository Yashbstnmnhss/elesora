package com.agsl.elesora.container;

import com.agsl.elesora.Config;
import com.agsl.elesora.materialize.gas.engine.GasSavedData;
import com.agsl.elesora.materialize.gas.engine.PlasmaView;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public final class FieldManager {
    private static final Map<ResourceKey<Level>, FieldState> STATES = new HashMap<>();

    private static int particleBudget = 4096;
    private static double particleDecay = 0.0;

    private FieldManager() {
    }

    public static void applyConfig() {
        particleBudget = Config.GAS_NODE_BUDGET.get();
        particleDecay = Config.GAS_MASS_DECAY.get();
    }

    static int particleBudget() {
        return particleBudget;
    }

    static double particleDecay() {
        return particleDecay;
    }

    public static FieldState state(ServerLevel level) {
        return STATES.computeIfAbsent(level.dimension(), key -> new FieldState(level));
    }

    public static void invalidateSeals(ServerLevel level) {
        FieldState field = STATES.get(level.dimension());
        if (field != null) {
            field.invalidateSeals();
        }
    }

    public static void tick(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            FieldState state = state(level);
            state.tick();
        }
    }

    public static void saveAll(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            GasSavedData.get(level).setDirty();
        }
    }

    public static double temperatureAt(ServerLevel level, BlockPos pos) {
        return state(level).temperatureAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
    }

    public static Optional<PlasmaView> plasmaAt(ServerLevel level, BlockPos pos) {
        return level == null || pos == null ? Optional.empty() : state(level).plasmaAt(pos);
    }

    public static boolean vent(ServerLevel level, BlockPos pos, double amount, double temperature) {
        return state(level).inject(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, amount, temperature);
    }

    public static boolean injectGas(ServerLevel level, double x, double y, double z, double amount,
                                 double temperature, int color, double density) {
        return state(level).inject(x, y, z, amount, temperature, color, density);
    }

    public static boolean injectGas(ServerLevel level, double x, double y, double z, String formula,
                                 double amount, double temperature) {
        return state(level).inject(x, y, z, formula, amount, temperature);
    }

    public static String gasFormulaAt(ServerLevel level, BlockPos pos, double radius) {
        return state(level).gasFormulaAt(pos.getX() + 0.5, pos.getY() + 0.5,
                pos.getZ() + 0.5, radius);
    }

    public static double absorbGas(ServerLevel level, BlockPos pos, double radius, String formula,
                                   double amount) {
        return state(level).absorbGas(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                radius, formula, amount);
    }

    public static double absorbGasExact(ServerLevel level, BlockPos pos, double radius, String formula,
                                        double amount) {
        return state(level).absorbGasExact(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                radius, formula, amount);
    }

    public static Map<String, Double> gasSpeciesAt(ServerLevel level, BlockPos pos,
                                                             double radius) {
        return state(level).gasSpeciesAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                radius);
    }

    public static double gasPartialPressure(ServerLevel level, BlockPos pos, double radius,
                                            String formula) {
        return state(level).gasPartialPressure(pos.getX() + 0.5, pos.getY() + 0.5,
                pos.getZ() + 0.5, radius, formula);
    }

    public static double neutralGasPartialPressure(ServerLevel level, BlockPos pos, double radius,
                                                   String formula) {
        return state(level).gasGrid().neutralPartialPressure(pos.getX() + 0.5, pos.getY() + 0.5,
                pos.getZ() + 0.5, radius, formula);
    }

    public static void clearGas(ServerLevel level) {
        state(level).clearGas();
    }

    public static void pushSystemHeat(ServerLevel level, BlockPos pos, double temperature,
                                      double ambientTemperature, double conductance) {
        double excess = temperature - ambientTemperature;
        if (excess <= 0.0) {
            return;
        }
        state(level).addSystemHeat(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                excess * Math.max(0.0, conductance), 2.0);
    }

    public static void clear() {
        STATES.clear();
    }
}
