package dev.descrycraft.descrycraft.server;

import com.mojang.authlib.GameProfile;
import dev.descrycraft.descrycraft.item.PatrolItem;
import dev.descrycraft.descrycraft.network.BayonetState;
import dev.descrycraft.descrycraft.network.ScopePayload;
import dev.descrycraft.descrycraft.registry.ModItems;
import io.netty.buffer.Unpooled;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import static dev.descrycraft.descrycraft.network.BayonetState.*;
import static dev.descrycraft.descrycraft.network.DroneActionPayload.*;

@EventBusSubscriber(modid = "descrycraft")
public final class BayonetCheck {
    private static final int Y = 180;
    private static final Vec3 STEP = new Vec3(0, 0, ChargePath.STEP);
    private final HashMap<BlockPos, BlockState> keep = new HashMap<>();
    private final ServerPlayer p;
    private BayonetState last;
    private ScopePayload marks;
    private static Mob subject;
    private static boolean xp, loot;

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void reward(LivingExperienceDropEvent event) {
        if (event.getEntity() == subject) {
            xp = event.getOriginalExperience() > 0 && event.getDroppedExperience() == event.getOriginalExperience() * 3;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void reward(LivingDropsEvent event) {
        if (event.getEntity() != subject) return;
        var beef = event.getDrops().stream().filter(d -> d.getItem().is(Items.BEEF)).toList();
        loot = beef.size() == 1
                && event.getDrops().stream().filter(d -> d.getItem().is(Items.EMERALD)).count() == 1;
        event.setCanceled(true);
    }

    private BayonetCheck(ServerLevel level) {
        var profile = new GameProfile(UUID.randomUUID(), "ChargeCheck");
        p = new ServerPlayer(level.getServer(), level, profile, ClientInformation.createDefault());
        new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), p,
                CommonListenerCookie.createInitial(profile, false)) {
            @Override public void send(Packet<?> packet) {
                if (packet instanceof ClientboundCustomPayloadPacket payload && payload.payload() instanceof BayonetState state) {
                    last = state;
                }
                if (packet instanceof ClientboundCustomPayloadPacket payload && payload.payload() instanceof ScopePayload state) {
                    marks = state;
                }
            }
        };
        p.setPos(8.5, Y, 8.5);
        p.setYRot(0);
        p.setXRot(0);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.PATROL.get()));
        p.getInventory().add(new ItemStack(ModItems.BAYONET.get()));
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError("Bayonet: " + message);
    }

    private void block(int x, int y, int z, Block block) {
        var pos = new BlockPos(x, y, z);
        keep.putIfAbsent(pos, p.level().getBlockState(pos));
        p.level().setBlockAndUpdate(pos, block.defaultBlockState());
    }

    private void tick(int count) {
        for (int i = 0; i < count; i++) BayonetCharge.tick(new PlayerTickEvent.Post(p));
    }

    private void action(int action) {
        BayonetCharge.request(p, action, p.getInventory().getSelectedSlot());
    }

    private void advancement(String name) {
        var entry = p.level().getServer().getAdvancements().get(Identifier.fromNamespaceAndPath("descrycraft", "adventure/" + name));
        check(entry != null && p.getAdvancements().getOrStartProgress(entry).isDone(), "missing advancement " + name);
    }

    private void fit() {
        action(ACTION_BAYONET);
        check(last.phase() == FIT, "fit not started");
        tick(FIT_TIME);
        check(PatrolItem.fixed(p.getMainHandItem()) && !p.getInventory().contains(new ItemStack(ModItems.BAYONET.get())),
                "attachment was not transferred");
        advancement("fix_bayonet");
    }

    private void launch() {
        p.setOnGround(true);
        p.setSprinting(true);
        p.setLastClientInput(new Input(true, false, false, false, false, false, true));
        var ahead = new Vec3(0, 0, ChargePath.sprintSpeed(p));
        check(!ChargePath.fullSprint(p, Vec3.ZERO), "stationary sprint accepted");
        p.setKnownMovement(ahead.scale(.99));
        tick(4);
        action(ACTION_WIND);
        check(!BayonetCharge.busy(p), "submax sprint accepted");
        p.setKnownMovement(ahead);
        tick(3);
        action(ACTION_WIND);
        check(last.phase() == WIND, "full sprint rejected");
        action(ACTION_RELEASE);
        check(!BayonetCharge.busy(p), "early release ignored");
        tick(3);
        action(ACTION_WIND);
        p.setKnownMovement(Vec3.ZERO);
        tick(1);
        check(!BayonetCharge.busy(p), "slowed during wind-up");
        p.setKnownMovement(ahead);
        tick(3);
        action(ACTION_WIND);
        tick(WIND_TIME);
        action(ACTION_RELEASE);
        check(last.phase() == RUN, "release canceled active charge");
        advancement("bayonet_charge");
        p.setSprinting(false);
        p.setKnownMovement(Vec3.ZERO);
        p.setLastClientInput(Input.EMPTY);
    }

    private double course(boolean stairs) {
        int x = stairs ? 8 : 6;
        for (int z = 8; z <= 41; z++) block(x, Y - 1 + (stairs ? z - 8 : 0), z, Blocks.STONE);
        p.setPos(x + .5, Y, 8.5);
        launch();
        var forecast = ChargePath.forecast(p, last.point(), ChargePath.TICKS, null);
        check(!forecast.blocked() && !forecast.jump() && Math.abs(forecast.distance() - ChargePath.RANGE) < 1e-6, "wrong distance gauge");
        int climbs = 0;
        for (int i = 0; i < ChargePath.TICKS; i++) {
            Vec3 old = p.position();
            tick(1);
            Vec3 delta = p.position().subtract(old);
            check(Math.abs(delta.z - ChargePath.STEP) < 1e-6 && Math.abs(delta.x) < 1e-6, "speed changed on tick " + i);
            check(delta.y == 0 || stairs && delta.y == 1, "unexpected height on tick " + i);
            if (delta.y == 1) climbs++;
        }
        check(!stairs || climbs >= 31, "only climbed " + climbs);
        check(last.phase() == IDLE && p.getEffect(MobEffects.SLOWNESS).getDuration() == 360
                && p.getEffect(MobEffects.WEAKNESS).getDuration() == 1200, "miss effects "
                + p.getEffect(MobEffects.SLOWNESS) + " / " + p.getEffect(MobEffects.WEAKNESS));
        p.removeAllEffects();
        double distance = p.getZ() - 8.5;
        check(Math.abs(distance - forecast.distance()) < 1e-6, "range mismatch");
        return distance;
    }

    private void jump() {
        p.setPos(10.5, Y, 8.5);
        block(10, Y-1, 8, Blocks.STONE);
        block(10, Y, 9, Blocks.STONE);
        block(10, Y+1, 9, Blocks.STONE);
        var box = p.getBoundingBox();
        check(ChargePath.step(p, box, STEP, true) == null, "two-block wall cleared");
        block(10, Y+1, 9, Blocks.STONE_SLAB);
        check(ChargePath.step(p, box, STEP, false) == null, "1.5 without jump");
        var next = ChargePath.step(p, box, STEP, true);
        check(next != null && next.minY == Y + 1.5, "1.5 jump failed");
        block(10, Y+3, 8, Blocks.STONE);
        check(ChargePath.step(p, box, STEP, true) == null, "headroom ignored");
        block(10, Y+3, 8, Blocks.AIR);
        block(10, Y+1, 9, Blocks.AIR);
        block(10, Y+2, 10, Blocks.STONE_SLAB);
        block(10, Y+3, 11, Blocks.STONE);
        launch();
        p.setLastClientInput(new Input(false, false, false, false, true, false, false));
        tick(1);
        check(p.getY() == Y+1, "free step while jumping");
        tick(1);
        check(p.getY() == Y+2.5, "free step consumed buffered jump");
        tick(1);
        check(last.phase() == IDLE && p.getY() == Y+2.5, "held jump repeated");
    }

    private void contact() {
        var level = p.level();
        p.setPos(6.5, Y, 8.5);
        p.setXRot(9);
        var viewer = new BayonetCheck(level);
        viewer.p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.FLIGHT_GOGGLES.get()));
        subject = EntityTypes.COW.create(level, EntitySpawnReason.COMMAND);
        subject.setPos(6.5, Y, 13.5);
        subject.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.EMERALD));
        subject.setGuaranteedDrop(EquipmentSlot.MAINHAND);
        check(level.addFreshEntity(subject), "test entity");
        try {
            var viewers = List.of(viewer.p);
            block(6, Y+1, 11, Blocks.STONE);
            tick(20);
            check(ChargePath.sight(p) == null, "sight through cover");
            block(6, Y+1, 11, Blocks.AIR);
            p.setYRot(7);
            check(ChargePath.sight(p) == subject, "near-edge aim ignored");
            tick(50);
            p.setYRot(40);
            tick(5);
            p.setYRot(0);
            tick(105);
            ScopeMarks.broadcast(level, viewers);
            check(viewer.marks == null || viewer.marks.contacts().isEmpty(), "marked too early");
            BayonetCharge.toggleLock(p);
            ScopeMarks.broadcast(level, viewers);
            check(viewer.marks != null && viewer.marks.contacts().getFirst().id() == subject.getId(), "missing shared mark");
            block(6, Y, 16, Blocks.STONE);
            block(6, Y+1, 16, Blocks.STONE_SLAB);
            var forecast = ChargePath.forecast(p, ChargePath.forward(p), ChargePath.TICKS, subject);
            check(forecast.reachable() && !forecast.jump() && !forecast.blocked(), "obstacle behind target affected gauge");
            var center = subject.getBoundingBox().getCenter();
            launch();
            for (int i = 0; i < 10 && last.phase() == RUN; i++) tick(1);
            check(last.phase() == HIT && last.point().equals(center) && !subject.isAlive(), "contact or center");
            check(xp && loot, "reward multipliers or equipment exclusion, XP=" + xp + ", loot=" + loot);
            tick(HIT_TIME);
            check(last.phase() == IDLE && p.getEffect(MobEffects.SLOWNESS).getDuration() == 180
                    && p.getEffect(MobEffects.WEAKNESS).getDuration() == 600, "hit penalty");
            System.out.println("Verified charge contact, Q lock, advancements, triple XP and single equipment drops");
        } finally {
            ScopeMarks.clearSpot(level, subject);
            subject.discard();
            subject = null;
            p.setXRot(0);
            ScopeMarks.broadcast(level, List.of(viewer.p));
        }
    }

    public static void run(ServerLevel level) {
        var test = new BayonetCheck(level);
        try {
            test.fit();
            test.action(ACTION_BAYONET);
            test.tick(FIT_TIME);
            check(!PatrolItem.fixed(test.p.getMainHandItem()), "removal failed");
            test.fit();
            double flat = test.course(false);
            double stairs = test.course(true);
            check(Math.abs(flat - stairs) < 1e-6, "stairs reduced horizontal speed");
            test.contact();
            test.jump();
            var buf = Unpooled.buffer();
            try {
                BayonetState.STREAM_CODEC.encode(buf, test.last);
                check(test.last.equals(BayonetState.STREAM_CODEC.decode(buf)), "state codec");
            } finally {
                buf.release();
            }
            System.out.println("Verified full sprint, 40 ticks at 0.78, 31+ free rises, buffered 1.5 jump and 2-block stop");
        } finally {
            test.keep.forEach(level::setBlockAndUpdate);
        }
    }
}
