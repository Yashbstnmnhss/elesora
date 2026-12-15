package com.agsl.elesora.container;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Optional;

public final class ContainerResolver {
    private ContainerResolver() {
    }

    public static Optional<ContainerKind> resolve(String blockName) {
        ResourceLocation id = blockName.contains(":")
                ? ResourceLocation.tryParse(blockName)
                : ResourceLocation.tryParse("minecraft:" + blockName);
        return resolve(id);
    }

    public static Optional<ContainerKind> resolve(ResourceLocation id) {
        if (id == null) {
            return Optional.empty();
        }
        return ContainerRulesHolder.get().kindOf(id);
    }

    public static Optional<ContainerKind> resolve(BlockState state) {
        return resolve(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
    }

    public static Optional<ContainerKind> resolve(Block block) {
        return resolve(BuiltInRegistries.BLOCK.getKey(block));
    }

    public static ThermoSystem systemFor(ContainerKind kind, Ambient ambient) {
        return new ThermoSystem(kind.massBoundary(), kind.thermalBoundary(),
                ambient.temperature() * kind.temperatureFactor(), ambient.pressure(), 8);
    }

    public static ThermoSystem reactorSystem(Enclosure enclosure, Ambient ambient, ThermalBoundary thermal) {
        Boundary boundary = enclosure.sealed() ? Boundary.SEALED : Boundary.SEMI;
        return new ThermoSystem(boundary, thermal, ambient.temperature(), ambient.pressure(), enclosure.volume());
    }

    public static ThermoSystem reactorSystem(ServerLevel level, Enclosure enclosure, Ambient ambient,
                                             ThermalBoundary thermal) {
        ThermoSystem system = reactorSystem(enclosure, ambient, thermal);
        EnclosureThermal.loadWall(level, enclosure, system);
        return system;
    }
}
