package dev.descrycraft.aiming;

import com.mojang.authlib.GameProfile;
import dev.descrycraft.aiming.block.MG15Block;
import dev.descrycraft.aiming.block.MG15Entity;
import dev.descrycraft.aiming.item.LightMG15Item;
import dev.descrycraft.aiming.server.MG15FireControl;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

@EventBusSubscriber(modid = ObservationAiming.ID)
public final class MG15Check {
    private static void check(boolean ok, String failure) {
        if (!ok) throw new AssertionError(failure);
    }

    @SubscribeEvent public static void verify(ServerStartedEvent event) {
        var level = event.getServer().overworld();
        var profile = new GameProfile(UUID.randomUUID(), "MG15Check");
        var player = new ServerPlayer(event.getServer(), level, profile, ClientInformation.createDefault());
        new ServerGamePacketListenerImpl(event.getServer(), new Connection(PacketFlow.SERVERBOUND), player,
                CommonListenerCookie.createInitial(profile, false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
        };
        var light = ObservationAiming.LIGHT_MG15.get();
        var stack = new ItemStack(light);
        var drum = ObservationAiming.ASSAULT_DRUM.get();
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.setShiftKeyDown(true);
        light.use(level, player, InteractionHand.MAIN_HAND);
        check(player.getInventory().countItem(drum) == 0, "New gun returned a drum");
        player.setShiftKeyDown(false);
        var loaded = new ItemStack(drum);
        var belt = new ItemStack(ObservationAiming.AMMO_BELT.get());
        player.getInventory().setItem(1, belt);
        drum.finishUsingItem(loaded, level, player);
        check(belt.isEmpty() && loaded.getOrDefault(AmmoComponents.ROUNDS.get(), 0) == 100,
                "A full drum must consume exactly one belt");
        player.setItemInHand(InteractionHand.OFF_HAND, loaded);
        light.use(level, player, InteractionHand.MAIN_HAND);
        check(loaded.isEmpty() && LightMG15Item.rounds(stack) == 100, "Drum transfer failed");
        var spare = new ItemStack(drum);
        spare.set(AmmoComponents.ROUNDS.get(), 100);
        player.setItemInHand(InteractionHand.OFF_HAND, spare);
        light.use(level, player, InteractionHand.MAIN_HAND);
        check(!spare.isEmpty() && LightMG15Item.rounds(stack) == 100, "Overwrote mounted drum");
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        player.setPos(8.5, 220, 8.5);
        player.setYRot(0);
        player.setOnGround(true);
        var rest = player.blockPosition().south();
        var before = level.getBlockState(rest);
        try {
            level.setBlockAndUpdate(rest, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            check(!LightMG15Item.braced(player), "Standing player braced");
            player.setShiftKeyDown(true);
            check(LightMG15Item.braced(player), "Missing crouched support");
            level.setBlockAndUpdate(rest, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            check(!LightMG15Item.braced(player), "Braced without support");
        } finally {
            level.setBlockAndUpdate(rest, before);
            player.setShiftKeyDown(false);
        }
        light.use(level, player, InteractionHand.MAIN_HAND);
        check(player.isUsingItem(), "Light MG15 failed to aim");
        // Advance only the isolated test world's clock, then restore it before normal ticking.
        var clock = event.getServer().getWorldData().overworldData();
        long start = level.getGameTime();
        try {
            for (int shot = 0; shot < 100; shot++) {
                if (shot == 50) player.stopUsingItem();
                clock.setGameTime(start + 2L * shot);
                LightMG15Item.shoot(player);
                check(LightMG15Item.rounds(stack) == 99 - shot, "Light shot " + shot);
                clock.setGameTime(start + 2L * shot + 1);
                LightMG15Item.shoot(player);
                check(LightMG15Item.rounds(stack) == 99 - shot, "Light cooldown " + shot);
            }
            clock.setGameTime(start + 200);
            LightMG15Item.shoot(player);
            check(LightMG15Item.rounds(stack) == 0, "Empty drum underflow");
        } finally {
            clock.setGameTime(start);
            player.stopUsingItem();
        }
        check(LightMG15Item.hasDrum(stack), "Lost spent drum");
        player.setShiftKeyDown(true);
        light.use(level, player, InteractionHand.MAIN_HAND);
        light.use(level, player, InteractionHand.MAIN_HAND);
        check(!LightMG15Item.hasDrum(stack) && player.getInventory().countItem(drum) == 1, "Drum duplication");

        var pos = new BlockPos(9, 220, 8);
        level.setBlockAndUpdate(pos, ObservationAiming.AMMO_BOX.get().defaultBlockState());
        var crate = (dev.descrycraft.aiming.block.AmmoSupplyEntity) level.getBlockEntity(pos);
        check(crate.rounds() == 1200 && !crate.reload(), "Full crate accepted a belt");
        for (int i = 0; i < 99; i++) check(crate.consume(), "Crate stopped feeding");
        check(!crate.reload() && crate.rounds() == 1101, "Partial belt lost");
        check(crate.consume() && crate.reload() && crate.rounds() == 1200, "Failed to refill crate");
        level.removeBlock(pos, false);
        var far = pos.offset(-137, 0, 0);
        var near = far.east(16);
        var control = MG15FireControl.INSTANCE;
        for (var facing : Direction.Plane.HORIZONTAL) {
            var state = ObservationAiming.MG15.get().defaultBlockState().setValue(MG15Block.FACING, facing);
            level.setBlockAndUpdate(pos, state);
            level.setBlockAndUpdate(pos.relative(facing), state.setValue(MG15Block.PART, true));
            var gun = (MG15Entity) level.getBlockEntity(pos);
            float base = facing.toYRot();
            check(gun.yaw(base + 90) == base + 42 && gun.yaw(base - 90) == base - 42
                    && gun.yaw(base + 360) == base && MG15Entity.pitch(-90) == -24
                    && MG15Entity.pitch(90) == 15, "Traverse bounds " + facing);
            check(gun.shotReady(0) && gun.shotReady(24000), "First shot blocked");
            level.setBlockAndUpdate(gun.feedPosition(), ObservationAiming.LOOSE_BELT.get().defaultBlockState());
            var found = control.discover(player, List.of(far, near));
            check(found.size() == 1 && found.equals(control.discover(player, List.of(near, far))),
                    "Camera order changed discovery");
            var target = MG15FireControl.muzzle(gun).add(facing.getUnitVec3().scale(3));
            long now = level.getGameTime();
            check(control.fire(level, player, found.getFirst(), target) && gun.rounds() == 99, "First shot failed for " + facing + ", remaining " + gun.rounds());
            var supply = level.getBlockEntity(gun.feedPosition());
            check(supply.getUpdatePacket() != null && supply.getUpdateTag(level.registryAccess())
                    .getIntOr("Rounds", -1) == 99, "Belt state was not synchronized");
            check(!control.fire(level, player, found.getFirst(), target) && gun.rounds() == 99
                    && !gun.shotReady(now + 1) && gun.shotReady(now + 2), "Cooldown failed");
            level.removeBlock(gun.feedPosition(), false);
            level.removeBlock(pos, false);
            check(level.isEmptyBlock(pos.relative(facing)), "Front half not removed");
        }
        System.out.println("Verified MG15 100-shot drum cycle, four facings, discovery, first shot and cooldown");
    }
}
