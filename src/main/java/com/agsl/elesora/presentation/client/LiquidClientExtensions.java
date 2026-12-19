package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.materialize.liquid.LiquidProbe;
import com.agsl.elesora.materialize.liquid.LiquidProperties;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.content.ModFluids;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import org.joml.Vector3f;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class LiquidClientExtensions {
    private static final ResourceLocation STILL_COOL =
            ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "block/fluid_still_cool");
    private static final ResourceLocation FLOW_COOL =
            ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "block/fluid_flow_cool");
    private static final ResourceLocation STILL_HOT =
            ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "block/fluid_still_hot");
    private static final ResourceLocation FLOW_HOT =
            ResourceLocation.fromNamespaceAndPath(Elesora.MODID, "block/fluid_flow_hot");

    private LiquidClientExtensions() {
    }

    @SubscribeEvent
    public static void register(RegisterClientExtensionsEvent event) {
        event.registerFluidType(new IClientFluidTypeExtensions() {
            @Override
            public ResourceLocation getStillTexture() {
                return STILL_COOL;
            }

            @Override
            public ResourceLocation getFlowingTexture() {
                return FLOW_COOL;
            }

            @Override
            public ResourceLocation getStillTexture(FluidState state, BlockAndTintGetter level,
                                                    BlockPos pos) {
                return LiquidProbe.properties(level, pos).hot() ? STILL_HOT : STILL_COOL;
            }

            @Override
            public ResourceLocation getFlowingTexture(FluidState state, BlockAndTintGetter level,
                                                      BlockPos pos) {
                return LiquidProbe.properties(level, pos).hot() ? FLOW_HOT : FLOW_COOL;
            }

            @Override
            public int getTintColor(FluidState state, BlockAndTintGetter level, BlockPos pos) {
                int tint = LiquidProbe.tint(level, pos);
                if (tint == FluidRules.get().anchor("neutral").tint()) {
                    int biome = BiomeColors.getAverageWaterColor(level, pos);
                    tint = biome < 0 ? FluidRules.get().anchor("neutral").tint() : biome;
                }
                return 0xFF000000 | tint;
            }

            @Override
            public ResourceLocation getRenderOverlayTexture(Minecraft mc) {
                return ResourceLocation.withDefaultNamespace("textures/misc/underwater.png");
            }

            @Override
            public Vector3f modifyFogColor(Camera camera, float partialTick, ClientLevel level,
                                           int renderDistance, float darkenWorldAmount,
                                           Vector3f fogColor) {
                LiquidProperties properties = LiquidProbe.properties(level,
                        camera.getBlockPosition());
                int tint = properties.tint();
                if (tint == FluidRules.get().anchor("neutral").tint()) {
                    int biome = BiomeColors.getAverageWaterColor(level,
                            camera.getBlockPosition());
                    tint = biome < 0 ? FluidRules.get().anchor("neutral").tint() : biome;
                }
                float viscosity = Math.min(1.0F, properties.viscosity() / 6000.0F);
                float r = ((tint >> 16) & 0xFF) / 255.0F;
                float g = ((tint >> 8) & 0xFF) / 255.0F;
                float b = (tint & 0xFF) / 255.0F;
                float murk = 0.25F + 0.35F * viscosity;
                fogColor.set(r * (1.0F - murk) + 0.02F,
                        g * (1.0F - murk) + 0.02F,
                        b * (1.0F - murk) + 0.02F);
                return fogColor;
            }
        }, ModFluids.SUBSTANCE_TYPE.get());
    }
}
