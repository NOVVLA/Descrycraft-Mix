package dev.descrycraft.descrycraft.server;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** A sealed 3x3 room. Open the walls after filling to isolate smoke from block collision. */
public final class SmokeAiCheck {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void run(ServerLevel level, ServerPlayer player) {
        BlockPos origin = new BlockPos(8, 155, 8);
        Vec3 center = Vec3.atBottomCenterOf(origin);
        var floor = BlockPos.betweenClosed(origin.offset(-7,-1,-7), origin.offset(7,-1,7));
        for (var p : floor) level.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
        var room = BlockPos.betweenClosed(origin.offset(-2,0,-2), origin.offset(2,3,2));
        for (var p : room) {
            if (p.getY() == 158 || Math.abs(p.getX()-8) == 2 || Math.abs(p.getZ()-8) == 2)
                level.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
        }
        var guard = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        var walker = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        var passive = EntityTypes.COW.create(level, EntitySpawnReason.COMMAND);
        var warden = EntityTypes.WARDEN.create(level, EntitySpawnReason.COMMAND);
        var piglin = EntityTypes.PIGLIN.create(level, EntitySpawnReason.COMMAND);
        var mobs = java.util.List.of(guard, walker, passive, warden, piglin);
        player.setPos(center.add(6, 0, 0));
        guard.setPos(center);
        passive.setPos(center.add(1, 0, 1));
        walker.setPos(center.add(-4, 0, 0));
        warden.setPos(center.add(-5, 0, -4));
        piglin.setPos(center.add(4, 0, -4));
        for (var mob : mobs) {
            mob.setOnGround(true);
            check(level.addFreshEntity(mob), "Smoke test spawn");
        }
        guard.setTarget(player);
        walker.setTarget(player);
        warden.setAttackTarget(player);
        piglin.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, player);
        check(guard.getTarget() == player && walker.getTarget() == player && warden.getTarget() == player
                && piglin.getTarget() == player, "Baseline target acquisition");
        SmokeClouds.release(level, origin);
        SmokeClouds.advance(level);
        check(SmokeClouds.inside(guard) && !SmokeClouds.inside(walker) && !SmokeClouds.inside(player),
                "Sealed volume leaked");
        check(guard.getTargetUnchecked() == null && !guard.canAttack(player) && walker.getTarget() == player,
                "Smoke expansion did not selectively clear targets");
        guard.setTarget(player);
        check(guard.getTargetUnchecked() == null, "Pinned mob reacquired outside player");
        for (var p : room) level.removeBlock(p, false);
        var before = passive.position();
        passive.move(MoverType.SELF, new Vec3(0.3, 0, 0));
        guard.setDeltaMovement(0.3, 0, 0);
        level.tickNonPassenger(guard);
        check(passive.position().equals(before) && guard.position().equals(center) && !guard.isNoAi(),
                "Smoke allowed movement or persisted NoAI");
        player.setPos(center.add(0, 0, -1));
        check(walker.getTargetUnchecked() == null && warden.getTarget() == null && piglin.getTarget() == null,
                "Entering smoke did not clear old targets immediately");
        walker.setTarget(player);
        warden.setAttackTarget(player);
        piglin.getBrain().setMemoryWithExpiry(MemoryModuleType.ATTACK_TARGET, player, 40);
        check(!walker.canAttack(player) && walker.getTargetUnchecked() == null && !warden.canTargetEntity(player)
                && !piglin.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET), "Smoke reacquisition");
        player.setPos(center.add(6, 0, 0));
        walker.setTarget(player);
        check(walker.getTarget() == player, "Outside player stayed hidden");
        piglin.setPos(center.add(-1, 0, -1));
        piglin.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, player);
        check(!piglin.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET),
                "Pinned piglin stored an outside target");
        var path = walker.getNavigation().createPath(origin.east(4), 0);
        check(path != null && path.canReach(), "Smoke prevented detour");
        for (int i = 0; i < path.getNodeCount(); i++) {
            var node = path.getNodePos(i);
            check(!SmokeClouds.blocksNode(walker, node.getX(), node.getY(), node.getZ()), "Path entered smoke");
        }
        var start = walker.position();
        walker.move(MoverType.SELF, new Vec3(8, 0, 0));
        check(walker.position().equals(start), "Crossed an entire smoke bank");
        walker.move(MoverType.SELF, new Vec3(0, 0, 0.5));
        check(!walker.position().equals(start), "Exterior movement blocked");
        for (int i = 0; i < 298; i++) SmokeClouds.advance(level);
        SmokeClouds.release(level, origin);
        SmokeClouds.advance(level);
        check(SmokeClouds.inside(guard), "First expiry removed overlapping cloud");
        // At this altitude the open sky lets the second cloud reach a distant cell in later batches.
        walker.setPos(center.add(0, 13, 0));
        player.setPos(center.add(0, 35, 0));
        walker.setTarget(player);
        check(!SmokeClouds.inside(walker) && walker.getTarget() == player, "Expansion applied too early");
        for (int i = 0; i < 10; i++) SmokeClouds.advance(level);
        check(SmokeClouds.inside(walker) && walker.getTargetUnchecked() == null, "Late expansion missed a mob");
        var captured = walker.position();
        walker.move(MoverType.SELF, new Vec3(0, -1, 0));
        check(walker.position().equals(captured), "Late arrival moved");
        player.setPos(center.add(6, 0, 0));
        for (int i = 0; i < 320; i++) SmokeClouds.advance(level);
        check(!SmokeClouds.active(level), "Stale smoke");
        guard.setTarget(player);
        guard.move(MoverType.SELF, new Vec3(0.25, 0, 0));
        check(guard.getTarget() == player && guard.getX() > center.x && !guard.isNoAi(), "Smoke did not release mob");
        for (var mob : mobs) mob.discard();
        for (var p : floor) level.removeBlock(p, false);
        System.out.println("Verified smoke PvE: targeting, AI memory, immobilization, detours, overlap and expiry");
    }
}
