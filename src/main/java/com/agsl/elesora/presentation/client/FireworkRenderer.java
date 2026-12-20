package com.agsl.elesora.presentation.client;

import com.agsl.elesora.Config;
import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.firework.FireworkBudget;
import com.agsl.elesora.binding.firework.FireworkSnapshot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@EventBusSubscriber(modid = Elesora.MODID, value = Dist.CLIENT)
public final class FireworkRenderer {
    private static final double RANGE_SQ = 96.0 * 96.0;
    private static final Map<UUID, Seen> SEEN = new HashMap<>();
    private static Object trackedLevel;

    private FireworkRenderer() {
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (trackedLevel != level) {
            SEEN.clear();
            trackedLevel = level;
        }
        if (level == null || minecraft.player == null) {
            return;
        }
        Vec3 player = minecraft.player.position();
        Map<UUID, Seen> current = new HashMap<>();
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof FireworkRocketEntity rocket)) {
                continue;
            }
            if (rocket.getItem().has(DataComponents.FIREWORKS)
                    || rocket.getItem().has(DataComponents.FIREWORK_EXPLOSION)) {
                SEEN.remove(rocket.getUUID());
                continue;
            }
            Vec3 position = rocket.position();
            if (position.distanceToSqr(player) > RANGE_SQ) {
                continue;
            }
            current.put(rocket.getUUID(), new Seen(position.x(), position.y(), position.z(),
                    itemId(rocket)));
        }
        Set<UUID> exploded = new HashSet<>(SEEN.keySet());
        exploded.removeAll(current.keySet());
        for (UUID id : exploded) {
            render(level, SEEN.get(id));
        }
        SEEN.clear();
        SEEN.putAll(current);
    }

    private static void render(ClientLevel level, Seen seen) {
        if (seen == null || seen.itemId() == null) {
            return;
        }
        FireworkSnapshot snapshot = FireworkView.of(seen.itemId());
        if (snapshot == null) {
            return;
        }
        FireworkBudget budget = FireworkBudget.of(Config.FIREWORK_RAY_LAYER_BUDGET.get(),
                Config.FIREWORK_MAX_LAYERS.get(), Config.FIREWORK_MAX_COLORS.get());
        List<FireworkPattern.Spark> sparks = FireworkPattern.of(snapshot, budget);
        for (FireworkPattern.Spark spark : sparks) {
            int tint = spark.color();
            float red = ((tint >> 16) & 0xFF) / 255.0F;
            float green = ((tint >> 8) & 0xFF) / 255.0F;
            float blue = (tint & 0xFF) / 255.0F;
            float scale = spark.twinkle() ? 0.6F : 1.0F;
            double drift = spark.trail() ? 1.3 : 1.0;
            level.addParticle(new DustParticleOptions(new Vector3f(red, green, blue), scale),
                    seen.x() + spark.x(), seen.y() + spark.y(), seen.z() + spark.z(),
                    spark.vx() * drift, spark.vy() * drift, spark.vz() * drift);
        }
    }

    private static ResourceLocation itemId(FireworkRocketEntity rocket) {
        return BuiltInRegistries.ITEM.getKey(rocket.getItem().getItem());
    }

    private record Seen(double x, double y, double z, ResourceLocation itemId) {
    }
}
