package dev.descrycraft.descrycraft.registry;

import dev.descrycraft.descrycraft.Descrycraft;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

@EventBusSubscriber(modid = Descrycraft.MOD_ID)
public final class DroneEffects {
    public static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, Descrycraft.MOD_ID);

    public static final DeferredHolder<MobEffect, MobEffect> FRAGMENT =
            EFFECTS.register("fragment_hit", () -> new MobEffect(MobEffectCategory.HARMFUL, 0xBC573B) {
                @Override
                public boolean shouldApplyEffectTickThisTick(int remaining, int amplifier) {
                    // 26.3 invokes this before decrementing duration. Tick on 20, 40 and 60.
                    return remaining % 20 == 1;
                }

                @Override
                public boolean applyEffectTick(ServerLevel level, LivingEntity target, int amplifier) {
                    target.hurtServer(level, level.damageSources().magic(), 1.0F);
                    return true;
                }
            });

    public static final DeferredHolder<MobEffect, MobEffect> SUPPRESSED =
            EFFECTS.register("suppressed", () -> new MobEffect(MobEffectCategory.HARMFUL, 0x9384AD) {});

    private record Turn(float start, float step, int elapsed) {}
    private static final Map<LivingEntity, Turn> TURNS = new WeakHashMap<>();

    public static void shock(LivingEntity target) {
        target.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 60));
        target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60));
        // Slowness VII stops walking for the spin, then vanilla resumes the weaker effect.
        target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 20, 6));
        target.setDeltaMovement(target.getDeltaMovement().multiply(0, 1, 0));
        TURNS.put(target, new Turn(target.getYRot(), target.getRandom().nextBoolean() ? 13.5F : -13.5F, 0));
    }

    @SubscribeEvent
    public static void afterTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity target) || !(target.level() instanceof ServerLevel)
                || TURNS.isEmpty()) return;
        Turn turn = TURNS.get(target);
        if (turn == null) return;
        if (!target.isAlive() || target.isSpectator() || !target.hasEffect(MobEffects.SLOWNESS)) {
            TURNS.remove(target);
            return;
        }
        int elapsed = turn.elapsed() + 1;
        float yaw = turn.start() + turn.step() * elapsed;
        // Absolute yaw prevents AI or mouse input from accumulating drift. Preserve pitch.
        target.forceSetRotation(yaw, false, 0, true);
        target.setYBodyRot(yaw);
        if (elapsed == 20) TURNS.remove(target);
        else TURNS.put(target, new Turn(turn.start(), turn.step(), elapsed));
    }

    @SubscribeEvent
    public static void onSpawn(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || event.loadedFromDisk()
                || !(event.getEntity() instanceof Projectile shot)
                || !(shot.getOwner() instanceof LivingEntity owner) || !(owner instanceof Enemy)
                || !owner.hasEffect(SUPPRESSED)) {
            return;
        }
        Vec3 velocity = shot.getDeltaMovement();
        float angle = (level.getRandom().nextBoolean() ? 1 : -1) * (0.85F + level.getRandom().nextFloat() * 0.9F);
        Vec3 skew = velocity.yRot(angle);
        shot.shoot(skew.x, skew.y, skew.z, (float) velocity.length(), 0);
    }

    private DroneEffects() {}
}
