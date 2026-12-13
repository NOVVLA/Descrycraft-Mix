package dev.descrycraft.descrycraft.server;

import dev.descrycraft.descrycraft.block.LivensRack;
import dev.descrycraft.descrycraft.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class PatrolCheck {
    public static Vec3 hit(ServerPlayer player, LivensRack rack) {
        if (PatrolEvents.damage(0) != 50 || PatrolEvents.damage(40) != 50 || PatrolEvents.damage(60) != 46.875F
                || PatrolEvents.damage(80) != 43.75F || PatrolEvents.damage(180) != 43.75F)
            throw new AssertionError("Patrol falloff");
        var level = player.level();
        var trace = new PatrolEvents.Trace(player.getUUID(), Vec3.ZERO, Vec3.ZERO, new Vec3(3, 0, 4), null);
        for (int i = 1; i <= 20; i++) {
            var next = trace.nextPoint();
            if (Math.abs(next.y + .00035 * 25 * i * i) > 1e-8) throw new AssertionError("Patrol drop at " + i);
            trace = new PatrolEvents.Trace(trace.owner(), trace.start(), next, trace.speed(), null);
        }
        var switchPos = rack.getBlockPos().west();
        var wall = BlockPos.containing(player.getEyePosition()).south(3);
        var flash = wall.north();
        float yaw = player.getYHeadRot(), pitch = player.getXRot();
        var velocity = player.getDeltaMovement();
        try {
            player.setYHeadRot(0);
            player.setXRot(0);
            player.setDeltaMovement(Vec3.ZERO);
            var hip = PatrolEvents.start(player, false);
            var aimed = PatrolEvents.start(player, true);
            if (hip.anchor() != null || Math.abs(hip.speed().length() - 4.5) > 1e-6
                    || hip.speed().equals(aimed.speed()) || !aimed.start().equals(player.getEyePosition())
                    || aimed.speed().distanceToSqr(player.getViewVector(1).scale(4.5)) > 1e-12)
                throw new AssertionError("Patrol spread or scoped trajectory");
            level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
            var interrupted = PatrolEvents.start(player, true);
            level.removeBlock(switchPos, false);
            if (interrupted.step(player) != null || !rack.loaded() || !level.isEmptyBlock(flash))
                throw new AssertionError("Livens: signal lost before hit");
            level.setBlockAndUpdate(switchPos, Blocks.REDSTONE_BLOCK.defaultBlockState());
            var shot = PatrolEvents.start(player, true);
            if (shot.step(player) != null || rack.loaded() || !level.getBlockState(flash).is(ModBlocks.FLASH.get())
                    || !level.getBlockState(wall).is(Blocks.STONE))
                throw new AssertionError("Livens: powered impact");
            return player.getEyePosition().add(0,0,2.5);
        } finally {
            level.removeBlock(flash, false);
            level.removeBlock(wall, false);
            player.setYHeadRot(yaw);
            player.setXRot(pitch);
            player.setDeltaMovement(velocity);
        }
    }
}
