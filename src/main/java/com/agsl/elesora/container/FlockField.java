package com.agsl.elesora.container;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public final class FlockField {
    private static final double SEPARATION_RADIUS = 0.8;
    private static final double COHESION_RADIUS = 2.4;
    private static final double SEPARATION_WEIGHT = 0.45;
    private static final double COHESION_WEIGHT = 0.18;
    private static final double MIN_AMOUNT = 0.01;

    private final List<FieldAgent> agents = new ArrayList<>();
    private int budget = 48;
    private double decayPerTick = 0.012;

    public void setBudget(int budget) {
        this.budget = Math.max(1, budget);
    }

    public void setDecay(double decayPerTick) {
        this.decayPerTick = Math.max(0.0, Math.min(0.5, decayPerTick));
    }

    public int budget() {
        return budget;
    }

    public int size() {
        return agents.size();
    }

    public List<FieldAgent> agents() {
        return List.copyOf(agents);
    }

    public void clear() {
        agents.clear();
    }

    public void inject(double x, double y, double z, double amount, double temperature) {
        if (agents.size() >= budget) {
            return;
        }
        agents.add(new FieldAgent(x, y, z, amount, temperature));
    }

    public void tick(double ambientTemperature, double driftX, double driftY, double driftZ) {
        List<FieldAgent> next = new ArrayList<>(agents.size());
        for (FieldAgent agent : agents) {
            double separationX = 0.0;
            double separationY = 0.0;
            double separationZ = 0.0;
            double cohesionX = 0.0;
            double cohesionY = 0.0;
            double cohesionZ = 0.0;
            double neighborTemperature = 0.0;
            int neighbors = 0;

            for (FieldAgent other : agents) {
                if (other == agent) {
                    continue;
                }
                double distance = agent.distanceTo(other);
                if (distance < SEPARATION_RADIUS && distance > 0.0001) {
                    separationX += (agent.x() - other.x()) / distance;
                    separationY += (agent.y() - other.y()) / distance;
                    separationZ += (agent.z() - other.z()) / distance;
                }
                if (distance < COHESION_RADIUS) {
                    cohesionX += other.x();
                    cohesionY += other.y();
                    cohesionZ += other.z();
                    neighborTemperature += other.temperature();
                    neighbors++;
                }
            }

            double moveX = driftX;
            double moveY = driftY;
            double moveZ = driftZ;
            if (neighbors > 0) {
                cohesionX = cohesionX / neighbors - agent.x();
                cohesionY = cohesionY / neighbors - agent.y();
                cohesionZ = cohesionZ / neighbors - agent.z();
                moveX += separationX * SEPARATION_WEIGHT + cohesionX * COHESION_WEIGHT;
                moveY += separationY * SEPARATION_WEIGHT + cohesionY * COHESION_WEIGHT;
                moveZ += separationZ * SEPARATION_WEIGHT + cohesionZ * COHESION_WEIGHT;
            }

            double targetTemperature = ambientTemperature;
            if (neighbors > 0) {
                targetTemperature = (agent.temperature() * 0.6 + neighborTemperature / neighbors * 0.4 + ambientTemperature * 0.2) / 1.2;
            }
            double temperature = agent.temperature() + (targetTemperature - agent.temperature()) * 0.15;
            double amount = agent.amount() * (1.0 - decayPerTick);

            if (amount <= MIN_AMOUNT) {
                continue;
            }
            next.add(new FieldAgent(agent.x() + moveX, agent.y() + moveY, agent.z() + moveZ, amount, temperature));
        }
        agents.clear();
        agents.addAll(next);
    }

    public double sampleTemperature(double x, double y, double z, double radius) {
        double weighted = 0.0;
        double total = 0.0;
        for (FieldAgent agent : agents) {
            double dx = x - agent.x();
            double dy = y - agent.y();
            double dz = z - agent.z();
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance > radius) {
                continue;
            }
            double weight = agent.amount() / (1.0 + distance);
            weighted += agent.temperature() * weight;
            total += weight;
        }
        return total <= 0.0 ? 0.0 : Math.round(weighted / total * 100.0) / 100.0;
    }

    public double sampleAmount(double x, double y, double z, double radius) {
        double total = 0.0;
        for (FieldAgent agent : agents) {
            double dx = x - agent.x();
            double dy = y - agent.y();
            double dz = z - agent.z();
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance <= radius) {
                total += agent.amount() / (1.0 + distance);
            }
        }
        return Math.round(total * 100.0) / 100.0;
    }

    public void trimToBudget(double nearX, double nearY, double nearZ) {
        if (agents.size() <= budget) {
            return;
        }
        agents.sort((first, second) -> Double.compare(
                squaredDistance(first, nearX, nearY, nearZ),
                squaredDistance(second, nearX, nearY, nearZ)));
        Iterator<FieldAgent> iterator = agents.iterator();
        for (int i = 0; i < budget; i++) {
            iterator.next();
        }
        while (iterator.hasNext()) {
            iterator.remove();
        }
    }

    private static double squaredDistance(FieldAgent agent, double x, double y, double z) {
        double dx = agent.x() - x;
        double dy = agent.y() - y;
        double dz = agent.z() - z;
        return dx * dx + dy * dy + dz * dz;
    }
}
