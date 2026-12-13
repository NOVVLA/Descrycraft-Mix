package dev.descrycraft.descrycraft.server;

import dev.descrycraft.descrycraft.Descrycraft;
import dev.descrycraft.descrycraft.item.PatrolItem;
import dev.descrycraft.descrycraft.network.BayonetState;
import dev.descrycraft.descrycraft.network.BayonetEvent;
import dev.descrycraft.descrycraft.registry.ModDataComponents;
import dev.descrycraft.descrycraft.registry.ModItems;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import static dev.descrycraft.descrycraft.network.BayonetState.*;
import static dev.descrycraft.descrycraft.network.DroneActionPayload.*;

@EventBusSubscriber(modid = Descrycraft.MOD_ID)
public final class BayonetCharge {
    private static final Map<ServerPlayer, BayonetCharge> ACTIVE = new WeakHashMap<>();
    private static final ThreadLocal<LivingEntity> REWARD = new ThreadLocal<>();
    private static final Map<ServerPlayer, Lock> LOCKED = new WeakHashMap<>();
    private record Lock(UUID target, long expires) {}
    private final int slot;
    private final ItemStack rifle;
    private int phase, elapsed, sprintTicks, jumpWindow;
    private boolean jumping;
    private Vec3 heading = Vec3.ZERO;
    private float yaw;

    public static void toggleLock(ServerPlayer player) {
        if (!eligible(player) || busy(player)) return;
        var target = ChargePath.sight(player);
        UUID next = target == null ? null : target.getUUID();
        Lock previous = LOCKED.get(player);
        UUID old = previous == null ? null : previous.target();
        if (next != null && next.equals(old)) next = null;
        if (next == null) LOCKED.remove(player);
        else {
            LOCKED.put(player, new Lock(next, player.level().getGameTime() + 600));
            ScopeMarks.spot(player.level(), target);
        }
        int id = next == null ? -1 : player.level().getEntity(next).getId();
        PacketDistributor.sendToPlayer(player, new BayonetEvent(BayonetEvent.LOCKED, id, Vec3.ZERO));
        player.sendOverlayMessage(Component.translatable(next == null
                ? "bayonet.descrycraft.lock_cleared" : "bayonet.descrycraft.locked"));
    }

    private void syncFocus(ServerPlayer player, boolean enabled) {
        var lock = LOCKED.get(player);
        UUID focus = enabled && lock != null ? lock.target() : null;
        var target = focus == null ? null : player.level().getEntity(focus);
        PacketDistributor.sendToPlayer(player, new BayonetEvent(BayonetEvent.FOCUS,
                target == null ? -1 : target.getId(), Vec3.ZERO));
    }

    private BayonetCharge(ServerPlayer p) {
        slot = p.getInventory().getSelectedSlot();
        rifle = p.getMainHandItem();
    }

    public static boolean busy(ServerPlayer player) {
        var state = ACTIVE.get(player);
        return state != null && state.phase != IDLE;
    }

    static boolean accelerating(ServerPlayer player) {
        var state = ACTIVE.get(player);
        return state != null && state.phase == LAST_WIND;
    }

    public static void cancel(ServerPlayer p) {
        var state = ACTIVE.remove(p);
        if (state != null && state.phase != IDLE) state.change(p, IDLE, Vec3.ZERO);
    }

    @SubscribeEvent
    public static void reduceDamage(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        var state = ACTIVE.get(p);
        if (state != null && state.phase == RUN
                && !event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setNewDamage(event.getNewDamage() * .5F);
        }
    }

    private static boolean eligible(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !p.isPassenger() && !p.isSleeping()
                && p.getCamera() == p && p.containerMenu == p.inventoryMenu && p.getMainHandItem().is(ModItems.PATROL.get());
    }

    private static ItemStack supply(Player p) {
        for (var item : p.getInventory().getNonEquipmentItems()) {
            if (item.is(ModItems.BAYONET.get())) return item;
        }
        return p.getOffhandItem().is(ModItems.BAYONET.get()) ? p.getOffhandItem() : ItemStack.EMPTY;
    }

    private static void award(ServerPlayer player, String name) {
        var advancement = player.level().getServer().getAdvancements()
                .get(Identifier.fromNamespaceAndPath(Descrycraft.MOD_ID, "adventure/" + name));
        if (advancement != null) player.getAdvancements().award(advancement, "done");
    }

    private void change(ServerPlayer p, int next, Vec3 point) {
        phase = next;
        elapsed = 0;
        if (phase != WIND) sprintTicks = 0;
        if (phase == IDLE) syncFocus(p, false);
        else if (phase == RUN || phase == LAST_WIND) syncFocus(p, true);
        PacketDistributor.sendToPlayer(p, new BayonetState(slot, phase, point));
    }

    static boolean atSpeed(ServerPlayer p) {
        var input = p.getLastClientInput();
        return input.forward() && !input.backward() && !input.shift() && !input.jump()
                && ChargePath.fullSprint(p, p.getKnownMovement());
    }

    public static void request(ServerPlayer p, int action, int selected) {
        if (!eligible(p) || p.getInventory().getSelectedSlot() != selected) return;
        var state = ACTIVE.computeIfAbsent(p, BayonetCharge::new);
        if (state.slot != selected || state.rifle != p.getMainHandItem()) return;
        if (action == ACTION_RELEASE) {
            if (state.phase == WIND || state.phase == LAST_WIND) state.change(p, IDLE, Vec3.ZERO);
            return;
        }
        boolean emergency = action == ACTION_WIND && LastCharge.canStart(p);
        if (state.phase != IDLE || !emergency && (PatrolItem.coolingDown(p) || p.isUsingItem())) return;
        boolean fixed = PatrolItem.fixed(state.rifle);
        if (action == ACTION_BAYONET) {
            if (!fixed && supply(p).isEmpty()) {
                p.sendOverlayMessage(Component.translatable("bayonet.descrycraft.missing"));
                return;
            }
            state.change(p, fixed ? REMOVE : FIT, Vec3.ZERO);
        } else if (action == ACTION_WIND && fixed) {
            if (emergency && p.onGround() && !p.isInLiquid() && !p.getAbilities().flying) {
                p.stopUsingItem();
                p.setSprinting(true);
                state.yaw = p.getYRot();
                state.heading = ChargePath.forward(p);
                state.change(p, LAST_WIND, state.heading);
            } else if (state.sprintTicks >= 3 && atSpeed(p)) {
                state.change(p, WIND, Vec3.ZERO);
            } else {
                p.sendOverlayMessage(Component.translatable("bayonet.descrycraft.sprint"));
            }
        }
    }

    private void fit(ServerPlayer p) {
        if (phase == FIT && !PatrolItem.fixed(rifle)) {
            var blade = supply(p);
            if (blade.isEmpty()) return;
            rifle.set(ModDataComponents.BAYONET.get(), ItemStackTemplate.fromNonEmptyStack(blade, 1));
            blade.shrink(1);
            award(p, "fix_bayonet");
        } else if (phase == REMOVE && PatrolItem.fixed(rifle)) {
            var blade = rifle.get(ModDataComponents.BAYONET.get()).create();
            if (!blade.is(ModItems.BAYONET.get()) || blade.getCount() != 1) return;
            rifle.remove(ModDataComponents.BAYONET.get());
            p.getInventory().placeItemBackInInventory(blade, Prediction.SERVER_ONLY);
        }
        p.containerMenu.broadcastChanges();
    }

    private void miss(ServerPlayer p) {
        p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 18 * 20));
        p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60 * 20));
        p.sendOverlayMessage(Component.translatable("bayonet.descrycraft.miss"));
        change(p, IDLE, Vec3.ZERO);
        LastCharge.fail(p);
    }

    private static void commit(ServerPlayer p, Vec3 pos) {
        p.connection.teleport(new PositionMoveRotation(pos, Vec3.ZERO, 0, 0), Relative.ROTATION);
        p.connection.resetPosition();
        p.setOnGround(true);
        p.resetFallDistance();
        if (p.level().players().contains(p)) p.level().getChunkSource().move(p);
    }

    private void steer(ServerPlayer p) {
        float turn = Mth.wrapDegrees(p.getYRot() - yaw);
        yaw += Mth.clamp(turn, -ChargePath.TURN_PER_TICK, ChargePath.TURN_PER_TICK);
        p.setYRot(yaw);
        p.setYHeadRot(yaw);
        heading = ChargePath.forward(p);
    }

    private boolean move(ServerPlayer p, double speed, boolean jump) {
        var from = p.getBoundingBox();
        var move = ChargePath.plan(p, from, heading, speed, false, java.util.Set.of());
        if (move == null && jump) {
            move = ChargePath.plan(p, from, heading, speed, true, java.util.Set.of());
            jumpWindow = 0;
        }
        if (move == null) return false;
        for (var pos : move.blocks()) {
            if (!p.mayBuild() || !p.level().mayInteract(p, pos)
                    || NeoForge.EVENT_BUS.post(new BreakBlockEvent(p.level(), pos,
                            p.level().getBlockState(pos), p)).isCanceled()) return false;
        }
        for (var pos : move.blocks()) {
            if (ChargePath.fragile(p, pos) && !p.level().destroyBlock(pos, true, p)) return false;
        }
        var victim = ChargePath.contact(p, from, move.box(), heading);
        commit(p, move.box().getBottomCenter());
        if (victim != null) {
            Vec3 center = victim.getBoundingBox().getCenter();
            strike(p, victim);
            if (victim.isAlive()) return false;
            if (phase == LAST_WIND) award(p, "bayonet_charge");
            p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 9 * 20));
            p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 30 * 20));
            LastCharge.success(p);
            change(p, HIT, center);
            p.level().sendParticles(ParticleTypes.CRIT, center.x, center.y, center.z, 24, .32, .4, .32, .18);
            p.level().sendParticles(ParticleTypes.POOF, center.x, center.y, center.z, 9, .18, .28, .18, .04);
            ChargeTime.impact(p.level().getServer());
            for (var viewer : p.level().players()) {
                if (viewer == p || viewer.distanceToSqr(p) < 64 * 64) {
                    PacketDistributor.sendToPlayer(viewer, new BayonetEvent(BayonetEvent.IMPACT, p.getId(), center));
                }
            }
        }
        return true;
    }

    private void run(ServerPlayer p) {
        steer(p);
        boolean down = p.getLastClientInput().jump();
        if (down && !jumping) jumpWindow = 6;
        jumping = down;
        boolean moved = move(p, ChargePath.STEP, jumpWindow > 0);
        if (jumpWindow > 0) jumpWindow--;
        if (!moved) {
            miss(p);
            return;
        }
        if (!p.getAbilities().instabuild) p.causeFoodExhaustion(2);
        if (phase == RUN && elapsed >= ChargePath.TICKS) {
            miss(p);
        }
    }

    static void strike(ServerPlayer player, LivingEntity victim) {
        if (!ChargePath.validTarget(player, victim)) return;
        REWARD.set(victim);
        Mob mob = victim instanceof Mob target ? target : null;
        java.util.EnumMap<EquipmentSlot, Float> oldChances = new java.util.EnumMap<>(EquipmentSlot.class);
        try {
            victim.setLastHurtByPlayer(player, 100);
            victim.setLastHurtByMob(player);
            if (victim.isBlocking()) {
                var shield = victim.getUseItem().copy();
                victim.stopUsingItem();
                if (victim instanceof Player target) target.getCooldowns().addCooldown(shield, 100);
                victim.level().broadcastEntityEvent(victim, (byte) 30);
            }
            if (mob != null) for (var slot : EquipmentSlot.VALUES) {
                oldChances.put(slot, mob.getDropChances().byEquipment(slot));
                mob.setGuaranteedDrop(slot);
            }
            var source = new DamageSource(player.damageSources().genericKill().typeHolder(), player);
            victim.setHealth(0);
            victim.die(source);
        } finally {
            if (mob != null) oldChances.forEach(mob::setDropChance);
            REWARD.remove();
        }
    }

    @SubscribeEvent
    public static void xp(LivingExperienceDropEvent event) {
        if (event.getEntity() == REWARD.get()) {
            event.setDroppedExperience((int) Math.clamp(3L * event.getDroppedExperience(), 0, Integer.MAX_VALUE));
        }
    }

    public static boolean guaranteedLoot(LivingEntity entity) { return entity == REWARD.get() && !(entity instanceof Player); }

    public static boolean guaranteedLoot(net.minecraft.world.level.storage.loot.LootContext context) {
        return context.getOptional(net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY)
                instanceof LivingEntity entity && guaranteedLoot(entity);
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var lock = LOCKED.get(player);
        if (lock != null && (!player.isAlive() || lock.expires() <= player.level().getGameTime()
                || !(player.level().getEntity(lock.target()) instanceof LivingEntity target) || !target.isAlive())) {
            clearLock(player);
        }
        var state = ACTIVE.get(player);
        if (state != null && (!eligible(player) || state.slot != player.getInventory().getSelectedSlot()
                || state.rifle != player.getMainHandItem())) {
            ACTIVE.remove(player);
            if (state.phase == RUN && player.isAlive()) state.miss(player);
            else if (state.phase != IDLE) state.change(player, IDLE, Vec3.ZERO);
            return;
        }
        if (state == null) {
            if (!eligible(player) || !PatrolItem.fixed(player.getMainHandItem())) return;
            state = new BayonetCharge(player);
            ACTIVE.put(player, state);
        }
        state.advance(player);
    }

    private void advance(ServerPlayer p) {
        elapsed++;
        switch (phase) {
            case FIT, REMOVE -> {
                if (p.isUsingItem() || elapsed >= FIT_TIME) {
                    if (!p.isUsingItem()) fit(p);
                    change(p, IDLE, Vec3.ZERO);
                }
            }
            case WIND -> {
                if (!PatrolItem.fixed(rifle) || !atSpeed(p)) {
                    change(p, IDLE, Vec3.ZERO);
                    p.sendOverlayMessage(Component.translatable("bayonet.descrycraft.sprint"));
                } else if (elapsed >= WIND_TIME) {
                    heading = ChargePath.forward(p);
                    yaw = p.getYRot();
                    jumping = false;
                    jumpWindow = 0;
                    change(p, RUN, heading);
                    award(p, "bayonet_charge");
                }
            }
            case LAST_WIND -> {
                if (p.isInLiquid() || !PatrolItem.fixed(rifle) || p.getAbilities().flying || p.isFallFlying()) {
                    miss(p);
                } else {
                    steer(p);
                    double speed = ChargePath.sprintSpeed(p)
                            * Math.min(1, elapsed / (double) LAST_WIND_TIME);
                    if (!move(p, speed, false)) miss(p);
                    else if (phase == LAST_WIND && elapsed >= LAST_WIND_TIME) {
                        jumping = false;
                        jumpWindow = 0;
                        LastCharge.launched(p);
                        change(p, RUN, heading);
                        award(p, "bayonet_charge");
                    }
                }
            }
            case RUN -> {
                if (!PatrolItem.fixed(rifle) || p.getAbilities().flying || p.isFallFlying() || p.isInLiquid()) miss(p);
                else run(p);
            }
            case HIT -> {
                if (elapsed >= HIT_TIME) change(p, IDLE, Vec3.ZERO);
            }
            default -> {
                if (!PatrolItem.fixed(rifle)) {
                    ACTIVE.remove(p);
                    return;
                }
                sprintTicks = atSpeed(p) ? Math.min(3, sprintTicks + 1) : 0;
            }
        }
    }

    private static void clearLock(ServerPlayer player) {
        if (LOCKED.remove(player) != null) {
            PacketDistributor.sendToPlayer(player, new BayonetEvent(BayonetEvent.LOCKED, -1, Vec3.ZERO));
            PacketDistributor.sendToPlayer(player, new BayonetEvent(BayonetEvent.FOCUS, -1, Vec3.ZERO));
        }
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        ACTIVE.remove(event.getEntity());
        LOCKED.remove(event.getEntity());
    }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        ACTIVE.remove(event.getEntity());
        if (event.getEntity() instanceof ServerPlayer player) clearLock(player);
    }
    @SubscribeEvent public static void stop(ServerStoppedEvent event) {
        ACTIVE.clear();
        LOCKED.clear();
    }
}
