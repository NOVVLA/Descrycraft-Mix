package dev.descrycraft.descrycraft.server;

import dev.descrycraft.descrycraft.Descrycraft;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/** Server-side smoke only affects mob AI, never player visibility flags or damage immunity. */
@EventBusSubscriber(modid = Descrycraft.MOD_ID)
public final class SmokeAi {
    private static final List<MemoryModuleType<LivingEntity>> PLAYER_TARGETS = List.of(
            MemoryModuleType.ATTACK_TARGET, MemoryModuleType.ROAR_TARGET);

    public interface BrainOwner {
        void descrycraft$bind(Mob owner);
    }

    public interface DragonTarget {
        LivingEntity descrycraft$target();
    }

    private SmokeAi() {}

    public static boolean blocked(Mob mob, LivingEntity target) {
        return target instanceof Player && (SmokeClouds.inside(target) || SmokeClouds.inside(mob));
    }

    @SubscribeEvent
    public static void target(LivingChangeTargetEvent event) {
        if (event.getEntity() instanceof Mob mob && blocked(mob, event.getNewAboutToBeSetTarget())) {
            event.setNewAboutToBeSetTarget(null);
        }
    }

    // Only on expansion or a player crossing the boundary. A distant pursuer can be outside
    // the smoke's bounding box, so a nearby-entity query would leave its old target intact.
    public static void refresh(ServerLevel level) {
        for (var entity : level.getAllEntities()) {
            if (entity instanceof Mob mob) update(mob);
        }
    }

    @SubscribeEvent
    public static void beforeTick(EntityTickEvent.Pre event) {
        if (event.getEntity() instanceof Mob mob && mob.level() instanceof ServerLevel level
                && SmokeClouds.active(level)) update(mob);
    }

    private static void update(Mob mob) {
        boolean pinned = SmokeClouds.inside(mob);
        boolean lost = blocked(mob, mob.getTargetUnchecked());
        var brain = mob.getBrain();
        if (!brain.isBrainDead()) {
            for (var type : PLAYER_TARGETS) {
                if (brain.hasMemoryValue(type) && blocked(mob, brain.getMemory(type).orElse(null))) {
                    brain.eraseMemory(type);
                    lost = true;
                }
            }
        }
        if (mob instanceof EnderDragon dragon
                && dragon.getPhaseManager().getCurrentPhase() instanceof DragonTarget phase
                && blocked(mob, phase.descrycraft$target())) {
            dragon.getPhaseManager().setPhase(EnderDragonPhase.HOLDING_PATTERN);
        }
        if (mob instanceof WitherBoss wither) {
            for (int head = 0; head < 3; head++) {
                int id = wither.getAlternativeTarget(head);
                if (id > 0 && mob.level().getEntity(id) instanceof Player player && blocked(mob, player)) {
                    wither.setAlternativeTarget(head, 0);
                }
            }
        }
        if (!pinned && !lost) return;
        if (lost) {
            // Some running goals cache a target independently of Mob.target.
            for (var goal : mob.targetSelector.getAvailableGoals()) if (goal.isRunning()) goal.stop();
            for (var goal : mob.goalSelector.getAvailableGoals()) if (goal.isRunning()) goal.stop();
            mob.setTarget(null);
            mob.setAggressive(false);
            if (mob instanceof Creeper creeper && !creeper.isIgnited()) creeper.setSwellDir(-1);
        }
        brain.eraseMemory(MemoryModuleType.WALK_TARGET);
        brain.eraseMemory(MemoryModuleType.LOOK_TARGET);
        brain.eraseMemory(MemoryModuleType.PATH);
        if (pinned) hold(mob);
        else mob.getNavigation().stop();
    }

    public static void hold(Mob mob) {
        mob.stopInPlace();
        mob.setJumping(false);
    }
}
