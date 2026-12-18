package com.agsl.elesora.binding.compile;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.MaterialKey;
import com.agsl.elesora.binding.query.BindingSavedData;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class BindingCompileGameTests {
    private static final ResourceLocation STONE = ResourceLocation.parse("minecraft:stone");

    private BindingCompileGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "serial_bindin_queryDoesNotPublishComposition")
    public static void queryDoesNotPublishComposition(GameTestHelper helper) {
        Map<ResourceLocation, List<ElementCount>> saved = CompositionStore.all();
        CompositionStore.clear();
        try {
            BindingSolver.resolve(STONE);
            Map<ResourceLocation, List<ElementCount>> after = CompositionStore.all();
            if (!after.isEmpty()) {
                helper.fail("query published compositions: " + after.keySet());
                return;
            }
        } finally {
            restore(saved);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "serial_bindin_compilePublishesComposition")
    public static void compilePublishesComposition(GameTestHelper helper) {        Map<ResourceLocation, List<ElementCount>> saved = CompositionStore.all();
        CompositionStore.clear();
        try {
            BindingCompile.begin();
            try {
                BindingSolver.resolve(STONE);
            } finally {
                BindingCompile.end();
            }
            if (!CompositionStore.all().containsKey(STONE)) {
                helper.fail("compile did not publish: " + CompositionStore.all().keySet());
                return;
            }
        } finally {
            restore(saved);
        }
        helper.succeed();
    }

    private static void restore(Map<ResourceLocation, List<ElementCount>> saved) {
        CompositionStore.clear();
        saved.forEach(CompositionStore::put);
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void materialKeyIgnoresViewFingerprints(GameTestHelper helper) {
        ResourceLocation wooden = ResourceLocation.parse("minecraft:wooden_sword");
        ResourceLocation stone = ResourceLocation.parse("minecraft:stone_sword");
        String first = MaterialKey.of(wooden).id();
        String second = MaterialKey.of(stone).id();
        if (!first.equals(second)) {
            helper.fail("coarse material class still depends on durability/tag views: "
                    + first + " vs " + second);
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400, batch = "serial_bindin_rebuildCommandRepublishes")
    public static void rebuildCommandRepublishes(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Map<ResourceLocation, List<ElementCount>> saved = CompositionStore.all();
        CompositionStore.clear();
        try {
            server.getCommands().performPrefixedCommand(
                    server.createCommandSourceStack().withSuppressedOutput().withPermission(4),
                    "elesora binding reset");
            if (BindingSavedData.get(helper.getLevel()).compositions() <= 0) {
                helper.fail("bindings reset stored no compositions");
                return;
            }
            if (CompositionStore.all().isEmpty()) {
                helper.fail("bindings reset published nothing");
                return;
            }
        } finally {
            if (CompositionStore.all().isEmpty()) {
                restore(saved);
            }
        }
        helper.succeed();
    }
}
