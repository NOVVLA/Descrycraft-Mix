package dev.descrycraft.descrycraft.server;

import dev.descrycraft.descrycraft.Descrycraft;
import dev.descrycraft.descrycraft.entity.ReconDroneEntity;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.monster.Monster;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;

@EventBusSubscriber(modid = Descrycraft.MOD_ID)
public final class Decoy {
    private record Attention(WeakReference<ReconDroneEntity> drone, long until) {}
    private static final Map<Monster, Attention> DRAWN = new WeakHashMap<>();

    private Decoy() {}

    public static void pulse(ServerLevel level, ReconDroneEntity drone) {
        if (drone.tickCount % 4 != 0) return;
        level.sendParticles(DustParticleOptions.REDSTONE, drone.getX(), drone.getY() + 0.25,
                drone.getZ(), 6, 0.22, 0.12, 0.22, 0);
        if (drone.tickCount % 20 != 0) return;
        int remaining = 12;
        var attention = new Attention(new WeakReference<>(drone), level.getGameTime() + 21);
        for (Monster mob : level.getEntitiesOfClass(Monster.class, drone.getBoundingBox().inflate(14),
                m -> m.isAlive() && !m.isNoAi() && m.distanceToSqr(drone) <= 196 && !SmokeClouds.inside(m))) {
            DRAWN.put(mob, attention);
            mob.setTarget(null);
            mob.getNavigation().moveTo(drone.getX(), drone.getY(), drone.getZ(), 1.15);
            if (--remaining == 0) break;
        }
    }

    /** Stop normal target goals immediately undoing the navigation between pulses. */
    @SubscribeEvent
    public static void target(LivingChangeTargetEvent event) {
        if (event.getNewAboutToBeSetTarget() == null || !(event.getEntity() instanceof Monster mob)
                || !(mob.level() instanceof ServerLevel level)) return;
        var attention = DRAWN.get(mob);
        if (attention == null) return;
        var drone = attention.drone.get();
        if (level.getGameTime() >= attention.until || drone == null || drone.isRemoved() || !drone.isLuring()
                || drone.level() != level || mob.distanceToSqr(drone) > 196) DRAWN.remove(mob);
        else event.setNewAboutToBeSetTarget(null);
    }
}
