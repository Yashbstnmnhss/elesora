package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import net.createmod.ponder.api.registration.IndexExclusionHelper;
import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.registration.PonderTagRegistrationHelper;
import net.createmod.ponder.foundation.PonderIndex;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

public final class PonderBootstrap {
    private static boolean registered;

    private PonderBootstrap() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        PonderIndex.addPlugin(new ElesoraPonderPlugin());
        registered = true;
    }

    private static final class ElesoraPonderPlugin implements PonderPlugin {
        @Override
        public String getModId() {
            return Elesora.MODID;
        }

        @Override
        public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
            PonderScenes.registerScenes(helper);
        }

        @Override
        public void registerTags(PonderTagRegistrationHelper<ResourceLocation> helper) {
            PonderScenes.registerTags(helper);
        }

        @Override
        public void indexExclusions(IndexExclusionHelper helper) {
            helper.exclude(item -> !BuiltInRegistries.ITEM.getKey(item.asItem())
                    .getNamespace().equals(Elesora.MODID));
        }
    }
}
