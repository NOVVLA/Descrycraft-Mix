package dev.descrycraft.descrycraft.entity;

import dev.descrycraft.descrycraft.item.DroneModules;
import dev.descrycraft.descrycraft.registry.ModEntities;
import dev.descrycraft.descrycraft.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class JetCheck {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void run(ServerLevel level, net.minecraft.server.level.ServerPlayer pilot) {
        var origin = new Vec3(8, 200, 8);
        pilot.setPos(origin);
        var packet = new dev.descrycraft.descrycraft.network.DroneMovePayload(7, 1, 2, 3, 90, 45, 0,
                (byte) -1, (byte) 70, (byte) 144);
        var buffer = io.netty.buffer.Unpooled.buffer();
        try {
            var codec = dev.descrycraft.descrycraft.network.DroneMovePayload.STREAM_CODEC;
            codec.encode(buffer, packet);
            check(packet.equals(codec.decode(buffer)), "Throttle packet");
        } finally {
            buffer.release();
        }
        var item = DroneModules.droneStack(DroneModules.JET, false);
        DroneModules.setJetWear(item, 1234);
        dev.descrycraft.descrycraft.item.ReconDroneItem.setBattery(item, new ItemStack(ModItems.COPPER_BATTERY.get()));
        ReconDroneEntity.throwFrom(level, pilot, item);
        var launched = ReconDroneEntity.fleet(pilot).getFirst();
        check(launched.isPilotedBy(pilot) && launched.throttle() == 4 && launched.jetWear() == 1234, "FPV launch");
        BroadcastView.refresh(pilot, launched);
        check(BroadcastView.isCamera(pilot, launched), "Pilot view not set");
        launched.disconnectPilot();
        check(!BroadcastView.isCamera(pilot, launched), "Pilot view not cleared");
        launched.discard();
        var leaves = new BlockPos(7, 200, 8);
        var wall = leaves.east(4);
        level.setBlockAndUpdate(leaves, Blocks.OAK_LEAVES.defaultBlockState());
        level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        for (var type : java.util.List.of(ModEntities.RECON_DRONE.get(), ModEntities.ATTACK_DRONE.get())) {
            var drone = type.create(level, EntitySpawnReason.COMMAND);
            drone.setOwner(pilot);
            drone.setPos(5.5, 200.2, 8.5);
            drone.setBattery(new ItemStack(ModItems.COPPER_BATTERY.get()));
            drone.setModules(DroneModules.BROADCAST | DroneModules.SPEED);
            check(!drone.jet() && drone.linkRange() == 1024, "Standalone broadcast");
            drone.setPos(origin.add(1024, 0, 0));
            check(drone.linkable(pilot), "Broadcast boundary");
            drone.setPos(origin.add(1024.1, 0, 0));
            check(!drone.linkable(pilot), "Outside broadcast range");
            drone.setPos(5.5, 200.2, 8.5);
            double cruise = drone.flightSpeed();
            drone.setModules(DroneModules.JET);
            check(drone.broadcast() && drone.linkRange() == 1024 && drone.flightSpeed() > cruise * 2, "Jet speed");
            for (int i = 0; i < 12; i++) drone.steerJet(0, 0, 1);
            check(drone.throttle() == 10, "Throttle cap");
            for (int i = 0; i < 12; i++) drone.steerJet(0, 0, -1);
            drone.flyJet(level, Vec3.ZERO, drone.throttle());
            check(drone.throttle() == 0 && drone.jetWear() == 0, "Hover");
            drone.flyJet(level, new Vec3(3.6, 0, 0), 10);
            check(drone.getX() > 9 && !drone.isDestroyed() && !drone.isDetonated(), "Leaves");
            var stack = drone.toStack();
            check(DroneModules.remove(stack, DroneModules.JET).getDamageValue() == 10, "Jet wear lost");
            if (!drone.isAttackDrone()) {
                drone.flyJet(level, new Vec3(3.6, 0, 0), 10);
                check(drone.isDestroyed() && drone.getX() < 11, "Wall skipped");
            } else {
                for (int i = 1; i < 5999; i++) drone.flyJet(level, Vec3.ZERO, 10);
                check(drone.jet() && drone.jetWear() == 59990, "Early burnout");
                drone.flyJet(level, Vec3.ZERO, 10);
                check(!drone.jet() && !drone.broadcast(), "Burnout");
            }
        }
        level.removeBlock(leaves, false);
        level.removeBlock(wall, false);
        System.out.println("Verified jet throttle, wear, collision and broadcast range");
    }
}
