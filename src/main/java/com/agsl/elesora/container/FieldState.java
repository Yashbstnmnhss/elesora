package com.agsl.elesora.container;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import com.agsl.elesora.binding.BindingSolver;

public final class FieldState {
    private static final int SCAN_INTERVAL = 40;
    private static final int SCAN_RADIUS = 8;

    private final ServerLevel level;
    private final HeatField heat = new HeatField();
    private final HeatField systemHeat = new HeatField();
    private final FlockField gas = new FlockField();
    private final Set<BlockPos> scanned = new HashSet<>();

    private Ambient ambient;
    private int scanTimer;

    FieldState(ServerLevel level) {
        this.level = level;
        this.ambient = AmbientSampler.sample(level, level.getSharedSpawnPos());
    }

    public void tick() {
        BlockPos anchor = anchor();
        ambient = AmbientSampler.sample(level, anchor);
        if (--scanTimer <= 0) {
            scan();
            scanTimer = SCAN_INTERVAL;
        }
        gas.setBudget(FieldManager.particleBudget());
        gas.setDecay(FieldManager.particleDecay());
        double phase = level.getGameTime() * 0.0025;
        gas.tick(ambient.temperature(),
                Math.sin(phase) * 0.012,
                0.0,
                Math.cos(phase * 0.7) * 0.012);
        systemHeat.clear();
    }

    public void addSystemHeat(double x, double y, double z, double power, double falloff) {
        systemHeat.add(new HeatSource(x, y, z, power, falloff));
    }

    private BlockPos anchor() {
        var players = level.players();
        if (!players.isEmpty()) {
            return players.get(0).blockPosition();
        }
        return level.getSharedSpawnPos();
    }

    private void scan() {
        heat.clear();
        scanned.clear();
        for (ServerPlayer player : level.players()) {
            BlockPos center = player.blockPosition();
            for (BlockPos pos : BlockPos.betweenClosed(
                    center.offset(-SCAN_RADIUS, -SCAN_RADIUS, -SCAN_RADIUS),
                    center.offset(SCAN_RADIUS, SCAN_RADIUS, SCAN_RADIUS))) {
                if (!scanned.add(pos.immutable())) {
                    continue;
                }
                HeatSpec spec = BindingSolver.heatOf(level.getBlockState(pos));
                if (spec == null) {
                    continue;
                }
                heat.add(new HeatSource(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                        spec.power(), spec.falloff()));
            }
        }
    }

    public double temperatureAt(double x, double y, double z) {
        return heat.temperatureAt(ambient.temperature(), x, y, z)
                + systemHeat.temperatureAt(0.0, x, y, z);
    }

    public double ambientTemperature() {
        return ambient.temperature();
    }

    public double gasAmountAt(double x, double y, double z, double radius) {
        return gas.sampleAmount(x, y, z, radius);
    }

    public double gasTemperatureAt(double x, double y, double z, double radius) {
        return gas.sampleTemperature(x, y, z, radius);
    }

    public void inject(double x, double y, double z, double amount, double temperature) {
        gas.inject(x, y, z, amount, temperature);
    }

    public int particleCount() {
        return gas.size();
    }

    public int sourceCount() {
        return heat.size();
    }
}
