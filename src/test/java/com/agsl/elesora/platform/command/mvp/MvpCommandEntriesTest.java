package com.agsl.elesora.platform.command.mvp;

import com.agsl.elesora.binding.AlloyHolder;
import com.agsl.elesora.binding.EquipmentHolder;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.conversion.ConversionHolder;
import com.agsl.elesora.binding.domain.food.FoodSystem;
import com.agsl.elesora.binding.firework.FireworkSnapshot;
import com.agsl.elesora.binding.query.CompositionStore;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MvpCommandEntriesTest {
    private static final ResourceLocation PROBE = ResourceLocation.parse("elesora:probe");

    @Test
    void registrationMountsAllSubsystems() {
        CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("elesora");
        root.then(MvpCommandEntries.command());
        dispatcher.register(root);

        CommandNode<CommandSourceStack> mvp = child(dispatcher.getRoot(), "elesora", "inspect");
        assertNotNull(mvp);
        for (String name : List.of("biology", "food", "brewing", "fireworks",
                "equipment", "crops", "notation")) {
            assertNotNull(mvp.getChild(name), name);
        }
        assertNotNull(child(dispatcher.getRoot(), "elesora", "inspect", "biology", "at"));
        assertNotNull(child(dispatcher.getRoot(), "elesora", "inspect", "crops", "at"));
        assertNotNull(child(dispatcher.getRoot(), "elesora", "inspect", "crops", "list"));
        assertNotNull(child(dispatcher.getRoot(), "elesora", "inspect", "notation", "text"));
    }

    @Test
    void reportsAreDeterministic() {
        String notation = NotationCommand.report("$1-v2.$1=v3");
        assertEquals(notation, NotationCommand.report("$1-v2.$1=v3"));
        assertTrue(notation.contains("predicate="));
        assertTrue(notation.contains("bindings=1"));
        assertTrue(notation.contains("motif[0]="));

        FireworkSnapshot snapshot = new FireworkSnapshot(PROBE, "sphere",
                new FireworkSnapshot.Params(0.5, 0.75, 0.25, 3), 42L, 8, 2, 3, 4,
                true, false, List.of(1, 2, 3));
        Map<ResourceLocation, FireworkSnapshot> snapshots = Map.of(PROBE, snapshot);
        assertEquals(FireworksCommand.report(PROBE, snapshots),
                FireworksCommand.report(PROBE, snapshots));
        assertTrue(FireworksCommand.report(PROBE, snapshots).contains("seed=42"));

        assertEquals(EquipmentCommand.report(PROBE), EquipmentCommand.report(PROBE));
        assertEquals(PlantsCommand.report(PROBE), PlantsCommand.report(PROBE));
        assertEquals(PlantsCommand.list(), PlantsCommand.list());
        assertEquals(BiologyCommand.report(PROBE, Set.of(), "", PROBE, 1.0),
                BiologyCommand.report(PROBE, Set.of(), "", PROBE, 1.0));
    }

    @Test
    void reportsDoNotMutateRuntimeState() {
        int before = stateSize();
        NotationCommand.report("$1-v2.$1=v3");
        FireworksCommand.report(PROBE, Map.of());
        EquipmentCommand.report(PROBE);
        PlantsCommand.report(PROBE);
        PlantsCommand.list();
        BiologyCommand.report(PROBE, Set.of(), "", PROBE, 1.0);
        assertEquals(before, stateSize());
    }

    private static int stateSize() {
        return CompositionStore.all().size() + PartLedger.size() + ConversionHolder.size()
                + AlloyHolder.size() + EquipmentHolder.size() + FoodSystem.observableCount();
    }

    private static CommandNode<CommandSourceStack> child(CommandNode<CommandSourceStack> node,
                                                         String... names) {
        CommandNode<CommandSourceStack> current = node;
        for (String name : names) {
            if (current == null) {
                return null;
            }
            current = current.getChild(name);
        }
        return current;
    }
}
