package dev.descrycraft.descrycraft.entity;

import dev.descrycraft.descrycraft.item.DroneModules;
import dev.descrycraft.descrycraft.network.DroneActionPayload;
import dev.descrycraft.descrycraft.registry.ModEntities;
import dev.descrycraft.descrycraft.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class ScopeOrderCheck {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void run(ServerLevel level, ServerPlayer owner, ServerPlayer viewer) {
        var block = new BlockPos(8, 150, 10);
        var goal = Vec3.atCenterOf(block);
        var scout = ModEntities.RECON_DRONE.get().create(level, EntitySpawnReason.COMMAND);
        scout.setPos(goal.add(0, 1, -4));
        scout.setOwner(owner);
        var survey = new ScopeOrder(block, DroneActionPayload.ACTION_SCOUT, level.getGameTime() + 100);
        check(!survey.available(scout, owner), "Unpowered order");
        scout.setBattery(new ItemStack(ModItems.COPPER_BATTERY.get()));
        check(!survey.available(scout, viewer), "Foreign order");
        check(!scout.dispatch(owner, block, DroneActionPayload.ACTION_IMPACT), "Wrong hull");
        check(!scout.dispatch(owner, block, DroneActionPayload.ACTION_LURE), "Missing decoy");
        check(scout.dispatch(owner, block, survey.action()), "Scout order");
        for (int i = 0; i < 25; i++) check(survey.tick(level, scout, owner), "Scout stopped");
        check(scout.position().distanceTo(goal.add(0, 3, 0)) < 0.11, "Scout failed to hover");
        scout.setModules(DroneModules.LURE);
        scout.setModulesOff(DroneModules.LURE);
        var lure = new ScopeOrder(block, DroneActionPayload.ACTION_LURE, survey.end());
        check(!lure.available(scout, owner), "Disabled decoy");
        scout.setModulesOff(0);
        check(scout.dispatch(owner, block, lure.action()) && scout.isLuring(), "Decoy light");
        var mob = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        mob.setPos(goal.add(3, 0, 0));
        check(level.addFreshEntity(mob), "Could not add monster");
        mob.setTarget(owner);
        check(lure.tick(level, scout, owner), "Decoy order");
        mob.setTarget(owner);
        check(mob.getTargetUnchecked() == null, "Decoy lost monster");
        scout.setPilotId(owner.getId());
        check(!scout.isLuring() && !survey.available(scout, owner), "Manual takeover");
        mob.setTarget(owner);
        check(mob.getTargetUnchecked() == owner, "Attention never released");
        mob.discard();
        var attack = ModEntities.ATTACK_DRONE.get().create(level, EntitySpawnReason.COMMAND);
        attack.setOwner(owner);
        attack.setPos(goal.add(0, 0, -4));
        attack.setBattery(new ItemStack(ModItems.COPPER_BATTERY.get()));
        attack.setModules(DroneModules.LURE);
        check(!survey.available(attack, owner) && lure.available(attack, owner), "Attack role");
        var impact = new ScopeOrder(block, DroneActionPayload.ACTION_IMPACT, survey.end());
        check(attack.dispatch(owner, block, impact.action()), "Impact order");
        level.setBlockAndUpdate(block, Blocks.STONE.defaultBlockState());
        for (int i = 0; i < 20 && impact.tick(level, attack, owner); i++) {}
        check(attack.isDetonated(), "Block contact");
        level.removeBlock(block, false);
        System.out.println("Verified scope orders, ownership, drone roles, decoy, manual takeover and block contact");
    }
}
