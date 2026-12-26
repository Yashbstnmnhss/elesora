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
        var saved=CompositionStore.allIdentities();
        var savedBundles=com.agsl.elesora.binding.BundleComponentStore.all();
        CompositionStore.clear();
        try {
            BindingSolver.resolve(STONE);
            Map<ResourceLocation, List<ElementCount>> after = CompositionStore.all();
            if (!after.isEmpty()) {
                helper.fail("query published compositions: " + after.keySet());
                return;
            }
        } finally {
            restore(saved,savedBundles);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "serial_bindin_compilePublishesComposition")
    public static void compilePublishesComposition(GameTestHelper helper) {        var saved=CompositionStore.allIdentities();
        var savedBundles=com.agsl.elesora.binding.BundleComponentStore.all();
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
            restore(saved,savedBundles);
        }
        helper.succeed();
    }

    private static void restore(Map<ResourceLocation, com.agsl.elesora.binding.BindingIdentity> saved,Map<String,List<ElementCount>> bundles) {
        CompositionStore.clear();
        saved.forEach(CompositionStore::putIdentity);
        com.agsl.elesora.binding.BundleComponentStore.install(bundles);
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

    @GameTest(template="empty",timeoutTicks=60)
    public static void bindingResetCommandIsOperatorOnly(GameTestHelper helper) {
        var server=helper.getLevel().getServer();var before=BindingSavedData.get(helper.getLevel()).fingerprint();
        var source=server.createCommandSourceStack().withSuppressedOutput().withPermission(0);
        var parsed=server.getCommands().getDispatcher().parse("elesora binding reset",source);
        helper.assertTrue(!parsed.getReader().getRemaining().isEmpty() && BindingSavedData.get(helper.getLevel()).fingerprint()==before,"ordinary player can resolve a destructive world reset command");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400, batch = "serial_bindin_rebuildCommandRepublishes")
    public static void rebuildCommandRepublishes(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        var saved=CompositionStore.allIdentities();
        var savedBundles=com.agsl.elesora.binding.BundleComponentStore.all();
        var archive=BindingSavedData.get(helper.getLevel()).save(new net.minecraft.nbt.CompoundTag(),server.registryAccess());
        MassAudit.classify();
        var flags=MassAudit.flagged();
        CompositionStore.clear();
        try {
            try {
                int result=server.getCommands().getDispatcher().execute("elesora binding reset",
                        server.createCommandSourceStack().withSuppressedOutput().withPermission(4));
                helper.assertTrue(result==1,"valid same-seed reset was rejected");
            } catch(com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                throw new IllegalStateException(e);
            }
            if (BindingSavedData.get(helper.getLevel()).compositions() <= 0) {
                helper.fail("bindings reset stored no compositions");
                return;
            }
            if (CompositionStore.all().isEmpty()) {
                helper.fail("bindings reset published nothing");
                return;
            }
            helper.assertTrue(BindingSavedData.get(helper.getLevel()).matchesCompiledContent(),"compiled bundle or provenance does not match saved archive");
            helper.assertTrue(flags.equals(MassAudit.flagged()),"same-seed reset changed mass audit classification");
            helper.assertTrue(archive.equals(BindingSavedData.get(helper.getLevel()).save(new net.minecraft.nbt.CompoundTag(),server.registryAccess())),"same-seed reset changed complete archive");
            var rebuilt=CompositionStore.allIdentities();
            var mismatches=saved.entrySet().stream().filter(entry->!entry.getValue().equals(rebuilt.get(entry.getKey()))).map(entry->entry.getKey()+": "+entry.getValue()+" => "+rebuilt.get(entry.getKey())).limit(1).toList();
            helper.assertTrue(mismatches.isEmpty() && rebuilt.keySet().equals(saved.keySet()),"same-seed reset changed frozen identities: "+mismatches+" before="+saved.size()+" after="+rebuilt.size());
        } finally {
            if (CompositionStore.all().isEmpty()) {
                restore(saved,savedBundles);
            }
        }
        helper.succeed();
    }
}
