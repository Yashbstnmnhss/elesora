package com.agsl.elesora.container;

import com.agsl.elesora.ThermoRulesExtension;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ThermoRulesExtension.class)
class WorkstationContainerTest {
    private static final ResourceLocation FURNACE = ResourceLocation.parse("minecraft:furnace");
    private static final ResourceLocation BARREL = ResourceLocation.parse("minecraft:barrel");
    private static final ResourceLocation STONE = ResourceLocation.parse("minecraft:stone");

    @BeforeEach
    void installRules() {
        Map<ResourceLocation, ContainerSpec> specs = new LinkedHashMap<>();
        specs.put(FURNACE, new ContainerSpec("FURNACE", 0.8));
        specs.put(BARREL, new ContainerSpec("BARREL", 0.5));
        ContainerRulesHolder.set(new ContainerRules(Map.copyOf(specs)));
    }

    @AfterEach
    void restoreRules() {
        ContainerRulesHolder.set(ContainerRules.EMPTY);
        ContainerSpace.resetNotice();
    }

    @Test
    void resolvesVanillaWorkstationsFromDataMapping() {
        assertEquals(ContainerKind.FURNACE, ContainerResolver.resolve(FURNACE).orElseThrow());
        assertEquals(ContainerKind.BARREL, ContainerResolver.resolve(BARREL).orElseThrow());
        assertFalse(ContainerResolver.resolve(STONE).isPresent());
        assertEquals(ContainerKind.FURNACE, ContainerResolver.resolve("furnace").orElseThrow());
    }

    @Test
    void thermoSystemComesFromContainerKind() {
        Ambient ambient = new Ambient(300.0, 1.0, 0.0, "overworld", 0.0F);
        ThermoSystem furnace = ContainerResolver.systemFor(ContainerKind.FURNACE, ambient);
        assertEquals(Boundary.SEMI, furnace.boundary());
        assertEquals(ThermalBoundary.CONDUCTIVE, furnace.thermal());

        ThermoSystem barrel = ContainerResolver.systemFor(ContainerKind.BARREL, ambient);
        assertEquals(Boundary.SEALED, barrel.boundary());
        assertEquals(ThermalBoundary.INSULATING, barrel.thermal());
    }

    @Test
    void spaceIdentityIsPositionalAndDeterministic() {
        BlockPos pos = new BlockPos(12, 64, -7);
        String id = ContainerSpace.of(pos);
        assertEquals("cell:" + pos.asLong(), id);
        assertEquals(pos, ContainerSpace.posOf(id));
        assertEquals(id, ContainerSpace.of(pos));
        assertNull(ContainerSpace.posOf("other:1"));
    }

    @Test
    void failedScanIsReportedWithoutAWorld() {
        BlockPos pos = new BlockPos(1, 2, 3);
        assertEquals(ContainerSpace.Scan.FAILED, ContainerSpace.scan(null, pos, null));
    }

    @Test
    void noticeIsRestorable() {
        StringBuilder seen = new StringBuilder();
        ContainerSpace.setNotice(seen::append);
        ContainerSpace.warn("warned");
        assertEquals("warned", seen.toString());
        ContainerSpace.resetNotice();
    }
}
