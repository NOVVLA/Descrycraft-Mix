package dev.descrycraft.descrycraft.server;

import com.mojang.authlib.GameProfile;
import dev.descrycraft.descrycraft.network.BayonetEvent;
import dev.descrycraft.descrycraft.network.BayonetState;
import dev.descrycraft.descrycraft.registry.ModDataComponents;
import dev.descrycraft.descrycraft.registry.ModItems;
import io.netty.buffer.Unpooled;
import java.util.HashMap;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import static dev.descrycraft.descrycraft.network.BayonetState.*;
import static dev.descrycraft.descrycraft.network.DroneActionPayload.*;

@EventBusSubscriber(modid = "descrycraft")
public final class ChargeCombatCheck {
    private static BlockPos protectedBlock;
    private final ServerPlayer p;
    private BayonetState state;
    private BayonetEvent moment;
    private final HashMap<BlockPos, BlockState> keep = new HashMap<>();

    @SubscribeEvent
    public static void protect(BreakBlockEvent event) {
        if (event.getPos().equals(protectedBlock)) event.setCanceled(true);
    }

    private ChargeCombatCheck(ServerLevel level) {
        var profile = new GameProfile(UUID.randomUUID(), "LastChargeCheck");
        p = new ServerPlayer(level.getServer(), level, profile, ClientInformation.createDefault());
        new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), p,
                CommonListenerCookie.createInitial(profile, false)) {
            @Override public boolean hasClientLoaded() { return true; }
            @Override public void send(Packet<?> packet) {
                if (packet instanceof ClientboundCustomPayloadPacket data) {
                    if (data.payload() instanceof BayonetState value) state = value;
                    if (data.payload() instanceof BayonetEvent value) moment = value;
                }
            }
        };
        p.setPos(12.5, 180, 8.5);
        p.setYRot(0);
        p.setYHeadRot(0);
        p.setOnGround(true);
        var rifle = new ItemStack(ModItems.PATROL.get());
        rifle.set(ModDataComponents.BAYONET.get(), ItemStackTemplate.fromNonEmptyStack(new ItemStack(ModItems.BAYONET.get()), 1));
        p.setItemInHand(InteractionHand.MAIN_HAND, rifle);
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError("Charge combat: " + message);
    }

    private void block(int y, int z, net.minecraft.world.level.block.Block block) {
        var pos = new BlockPos(12, y, z);
        keep.putIfAbsent(pos, p.level().getBlockState(pos));
        p.level().setBlockAndUpdate(pos, block.defaultBlockState());
    }

    private void tick(int n) {
        for (int i = 0; i < n; i++) BayonetCharge.tick(new PlayerTickEvent.Post(p));
    }

    private void request(int action) {
        BayonetCharge.request(p, action, p.getInventory().getSelectedSlot());
    }

    private void launch() {
        p.removeAllEffects();
        p.setSprinting(true);
        p.setKnownMovement(new Vec3(0, 0, ChargePath.sprintSpeed(p)));
        p.setLastClientInput(new Input(true, false, false, false, false, false, true));
        tick(3);
        request(ACTION_WIND);
        check(state != null && state.phase() == WIND, "normal wind");
        tick(WIND_TIME);
        check(state.phase() == RUN, "normal run");
    }

    private void softBlocks() {
        p.setXRot(4);
        var lockedTarget = EntityTypes.COW.create(p.level(), EntitySpawnReason.COMMAND);
        lockedTarget.setPos(12.5, 180, 13);
        p.level().addFreshEntity(lockedTarget);
        BayonetCharge.toggleLock(p);
        check(moment != null && moment.kind() == BayonetEvent.LOCKED
                && moment.actor() == lockedTarget.getId(), "Q lock did not select nearby creature");
        BayonetCharge.toggleLock(p);
        check(moment.actor() == -1, "Q lock did not toggle off");
        ScopeMarks.clearSpot(p.level(), lockedTarget);
        lockedTarget.discard();
        p.setXRot(0);
        for (int z = 8; z < 50; z++) block(179, z, Blocks.STONE);
        var obstacles = new net.minecraft.world.level.block.Block[]{Blocks.GLASS_PANE, Blocks.OAK_LEAVES, Blocks.COBWEB, Blocks.SUGAR_CANE};
        for (int i = 0; i < obstacles.length; i++) block(180, 9 + i * 2, obstacles[i]);
        var forecast = ChargePath.forecast(p, ChargePath.forward(p), 40, null);
        launch();
        double min = Double.POSITIVE_INFINITY;
        for (int i = 0; i < 30; i++) {
            double z = p.getZ();
            tick(1);
            min = Math.min(min, p.getZ() - z);
            check(state.phase() == RUN, "brush stopped charge");
            p.getFoodData().tick(p);
        }
        for (int i = 0; i < obstacles.length; i++)
            check(p.level().isEmptyBlock(new BlockPos(12, 180, 9+i*2)), "brush not broken " + obstacles[i]);
        check(min >= ChargePath.STEP * .9 - 1e-6 && min < ChargePath.STEP, "incorrect brush slowing");
        check(forecast.distance() < ChargePath.RANGE && !forecast.blocked(), "brush ignored by gauge");
        check(p.getFoodData().getFoodLevel() < 14, "charge did not consume substantial food");
        BayonetCharge.cancel(p);
        p.setPos(12.5, 180, 8.5);
        block(180, 9, Blocks.GLASS_PANE);
        protectedBlock = new BlockPos(12, 180, 9);
        launch();
        tick(1);
        check(state.phase() == IDLE && p.level().getBlockState(protectedBlock).is(Blocks.GLASS_PANE), "protection bypassed");
        protectedBlock = null;
        block(180, 9, Blocks.AIR);
        p.setPos(12.5, 180, 8.5);
        launch();
        var enemy = EntityTypes.ZOMBIE.create(p.level(), EntitySpawnReason.COMMAND);
        var control = new ChargeCombatCheck(p.level()).p;
        control.setInvulnerableTime(0);
        float baseline = control.getHealth();
        control.hurtServer(p.level(), p.damageSources().mobAttack(enemy), 4);
        float damage = baseline - control.getHealth();
        p.setInvulnerableTime(0);
        float health = p.getHealth();
        p.hurtServer(p.level(), p.damageSources().mobAttack(enemy), 4);
        check(damage > 0 && Math.abs(health - p.getHealth() - damage / 2) < 1e-6,
                "50% mitigation, normal=" + damage + ", charging=" + (health - p.getHealth()));
        p.setHealth(p.getMaxHealth());
        p.setInvulnerableTime(0);
        for (int i = 0; i < 20; i++) {
            p.setYRot(p.getYRot() + 90);
            float before = p.getYHeadRot();
            tick(1);
            check(Math.abs(p.getYHeadRot() - before) <= ChargePath.TURN_PER_TICK + 1e-5, "turn limit bypass");
            if (state.phase() != RUN) break;
        }
        BayonetCharge.cancel(p);
        p.setYRot(0);
        p.setYHeadRot(0);
        p.setPos(12.5, 180, 8.5);
        block(180, 9, Blocks.STONE);
        block(181, 9, Blocks.STONE);
        launch();
        tick(1);
        check(state.phase() == IDLE && p.getZ() == 8.5, "solid wall did not stop charge");
        check(p.getEffect(net.minecraft.world.effect.MobEffects.SLOWNESS).getDuration() == 18 * 20
                && p.getEffect(net.minecraft.world.effect.MobEffects.WEAKNESS).getDuration() == 60 * 20,
                "miss penalty duration");
        block(180, 9, Blocks.AIR);
        block(181, 9, Blocks.AIR);
        enemy.discard();
        p.removeAllEffects();
    }

    private void lethal(Mob attacker) {
        p.setHealth(2);
        p.setInvulnerableTime(0);
        p.hurtServer(p.level(), p.damageSources().mobAttack(attacker), 1000);
        check(p.isAlive() && p.getHealth() == 1 && LastCharge.pending(p), "fatal combat did not defer death");
    }

    private void emergency(AtomicLong now) {
        var server = p.level().getServer();
        var enemy = EntityTypes.ZOMBIE.create(p.level(), EntitySpawnReason.COMMAND);
        var rifle = p.getMainHandItem();
        p.getInventory().setItem(4, rifle);
        p.getInventory().setItem(0, ItemStack.EMPTY);
        p.setSprinting(false);
        p.setKnownMovement(Vec3.ZERO);
        lethal(enemy);
        check(server.tickRateManager().tickrate() == 5, "world did not slow");
        p.getInventory().setSelectedSlot(4);
        tick(1);
        check(LastCharge.pending(p) && p.isAlive(), "switching rifle killed pending player");
        p.setLastClientInput(Input.EMPTY);
        request(ACTION_WIND);
        check(state.phase() == LAST_WIND, "zero-speed launch rejected");
        // A real loaded entity is needed by the swept collision query.
        var target = EntityTypes.ZOMBIE.create(p.level(), EntitySpawnReason.COMMAND);
        target.setPos(12.5, 180, 10.2);
        target.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
        target.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
        target.setDropChance(EquipmentSlot.FEET, 0);
        target.setNoAi(true);
        target.startUsingItem(InteractionHand.OFF_HAND);
        p.level().addFreshEntity(target);
        try {
            for (int i = 0; i < 6; i++) target.tick();
            check(target.isBlocking(), "shield fixture not blocking");
            double before = p.getZ();
            tick(1);
            check(p.getZ() > before && p.getZ() - before < ChargePath.STEP, "no zero-speed acceleration");
            for (int i = 0; i < 8 && state.phase() != HIT; i++) tick(1);
            check(state.phase() == HIT && !target.isAlive() && p.isAlive() && p.getHealth() == 1
                    && !LastCharge.pending(p) && !target.isUsingItem(), "close-range emergency strike or shield");
            check(target.getItemBySlot(EquipmentSlot.FEET).isEmpty()
                    && target.getDropChances().byEquipment(EquipmentSlot.FEET) == 0,
                    "equipped gear not guaranteed to drop or chance not restored");
            check(p.getEffect(net.minecraft.world.effect.MobEffects.SLOWNESS).getDuration() == 9 * 20
                    && p.getEffect(net.minecraft.world.effect.MobEffects.WEAKNESS).getDuration() == 30 * 20,
                    "hit penalty duration");
            check(server.tickRateManager().isFrozen(), "missing hit stop");
            now.addAndGet(100_000_000L);
            ChargeTime.tick(new ServerTickEvent.Pre(() -> true, server));
            check(!server.tickRateManager().isFrozen() && server.tickRateManager().tickrate() == 5, "hit stop failed to restore slow motion");
            now.addAndGet(5_000_000_000L);
            ChargeTime.tick(new ServerTickEvent.Pre(() -> true, server));
            check(server.tickRateManager().tickrate() == 20, "slow motion failed to restore");
            BayonetCharge.cancel(p);
        } finally {
            target.discard();
            enemy.discard();
        }
    }

    public static void run(ServerLevel level) {
        ChargeTime.restore(level.getServer());
        var test = new ChargeCombatCheck(level);
        var oldClock = ChargeTime.clock;
        var now = new AtomicLong(System.nanoTime());
        ChargeTime.clock = now::get;
        try {
            var manager = level.getServer().tickRateManager();
            manager.setTickRate(16);
            ChargeTime.slow(level.getServer());
            now.addAndGet(5_100_000_000L);
            ChargeTime.tick(new ServerTickEvent.Pre(() -> true, level.getServer()));
            check(manager.tickrate() == 16, "non-default tick rate not restored");
            ChargeTime.impact(level.getServer());
            manager.setTickRate(12);
            ChargeTime.tick(new ServerTickEvent.Pre(() -> true, level.getServer()));
            check(!manager.isFrozen() && manager.tickrate() == 12, "manual tick rate override");
            manager.setTickRate(20);
            check(!LastCharge.combat(test.p.damageSources().fall()), "fall treated as combat");
            check(LastCharge.combat(test.p.damageSources().playerAttack(new ChargeCombatCheck(level).p)), "PvP excluded");
            test.softBlocks();
            test.emergency(now);
            var enemy = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
            var late = new ChargeCombatCheck(level);
            late.lethal(enemy);
            now.addAndGet(4_950_000_000L);
            late.request(ACTION_WIND);
            now.addAndGet(200_000_000L);
            ChargeTime.tick(new ServerTickEvent.Pre(() -> true, level.getServer()));
            LastCharge.tick(new ServerTickEvent.Post(() -> true, level.getServer()));
            late.tick(LAST_WIND_TIME);
            check(late.p.isAlive() && late.state.phase() == RUN, "late wind-up lost to deadline");
            late.tick(ChargePath.TICKS);
            check(!late.p.isAlive(), "miss did not settle original death");
            var timeout = new ChargeCombatCheck(level);
            timeout.lethal(enemy);
            timeout.p.getInventory().clearContent();
            now.addAndGet(5_100_000_000L);
            LastCharge.tick(new ServerTickEvent.Post(() -> true, level.getServer()));
            check(!timeout.p.isAlive() && !LastCharge.pending(timeout.p), "timeout failed to settle original death");
            ChargeTime.tick(new ServerTickEvent.Pre(() -> true, level.getServer()));
            enemy.discard();
            var buf = Unpooled.buffer();
            try {
                var packet = new BayonetEvent(BayonetEvent.EMERGENCY, test.p.getId(), test.p.position());
                BayonetEvent.STREAM_CODEC.encode(buf, packet);
                check(packet.equals(BayonetEvent.STREAM_CODEC.decode(buf)), "moment codec");
            } finally { buf.release(); }
            System.out.println("Verified brush breaking, protection, hunger, steering, mitigation, shield, last charge, deadline and tick restoration");
        } finally {
            BayonetCharge.cancel(test.p);
            LastCharge.fail(test.p);
            test.keep.forEach(level::setBlockAndUpdate);
            ChargeTime.restore(level.getServer());
            ChargeTime.clock = oldClock;
            protectedBlock = null;
        }
    }
}
