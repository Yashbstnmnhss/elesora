package com.agsl.elesora.platform;

import com.agsl.elesora.binding.BindingRulesHolder;
import com.agsl.elesora.binding.compile.BindingSolver;
import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.materialize.liquid.HeatLedger;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.BlockGetter;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;

public final class PlasmaInteractions {
    private PlasmaInteractions() {
    }

    public static boolean isPlasma(Entity entity) {
        return entity != null && BindingSolver.plasmaAnchorOfEntity(
                BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()));
    }

    public static void impact(ProjectileImpactEvent event) {
        var projectile = event.getProjectile();
        HitResult hit = event.getRayTraceResult();
        if (event.isCanceled() || hit.getType() == HitResult.Type.MISS
                || !(projectile.level() instanceof ServerLevel level)
                || hit instanceof EntityHitResult entityHit && projectile.getOwner() == entityHit.getEntity()) {
            return;
        }
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(projectile.getType());
        if (!isPlasma(projectile)) {
            return;
        }
        double energy = 0.0;
        double radius = 0.0;
        for (var contribution : BindingRulesHolder.get().contributions()) {
            if (!"elesora:heat".equals(contribution.type()) || !contribution.entities().contains(id.toString())) {
                continue;
            }
            double candidate = contribution.output("impact_energy", id);
            double candidateRadius = contribution.output("impact_radius", id);
            if (Double.isFinite(candidate) && Double.isFinite(candidateRadius)
                    && candidate > energy && candidateRadius > 0.0 && candidateRadius <= 32.0) {
                energy = candidate;
                radius = candidateRadius;
            }
        }
        if (energy <= 0.0) {
            return;
        }
        var point = hit.getLocation();
        double accepted = FieldManager.state(level).gasGrid().depositHeat(point.x, point.y, point.z,
                radius, energy, ElementTableHolder.get(), node -> clearPath(level, projectile, point,
                        new Vec3(node.x() + 0.5, node.y() + 0.5, node.z() + 0.5)));
        HeatLedger.addEnvironment(level, -accepted);
    }

    private static boolean clearPath(ServerLevel level, Entity source, Vec3 point, Vec3 target) {
        Vec3 delta = target.subtract(point);
        Vec3 start = delta.lengthSqr() > 1.0e-12 ? point.add(delta.normalize().scale(1.0e-4)) : point;
        boolean loaded = BlockGetter.traverseBlocks(start, target, level,
                (world, pos) -> world.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null
                        ? Boolean.FALSE : null, world -> Boolean.TRUE);
        if (!loaded) {
            return false;
        }
        return level.clip(new ClipContext(start, target, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, source)).getType() == HitResult.Type.MISS;
    }
}
