package dev.descrycraft.descrycraft.block;

import dev.descrycraft.descrycraft.entity.ReconDroneEntity;
import dev.descrycraft.descrycraft.item.DroneModules;
import dev.descrycraft.descrycraft.item.PatrolItem;
import dev.descrycraft.descrycraft.item.ReconDroneItem;
import dev.descrycraft.descrycraft.registry.ModBlocks;
import dev.descrycraft.descrycraft.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class LivensCheck {
    private static void check(boolean valid, String why) {
        if (!valid) throw new AssertionError("Livens: " + why);
    }

    public static void run(ServerPlayer player) {
        var level = player.level();
        var pos = new BlockPos(7, 238, 7);
        var old = player.position();
        var inv = player.getInventory();
        boolean creative = player.getAbilities().instabuild;
        int tick = player.tickCount;
        try {
            player.setPos(Vec3.atCenterOf(pos.south(4)));
            player.getAbilities().instabuild = false;
            inv.setSelectedSlot(0);
            inv.setItem(0, new ItemStack(ModItems.PATROL.get()));
            inv.setItem(1, new ItemStack(ModItems.AMMO.get(), 9));
            PatrolItem.action(player, true);
            check(PatrolItem.rounds(inv.getItem(0)) == 0 && inv.getItem(1).getCount() == 9, "reload started early");
            player.tickCount += 44;
            PatrolItem.tickReload(player);
            check(PatrolItem.coolingDown(player) && PatrolItem.rounds(inv.getItem(0)) == 0, "reload delay");
            player.tickCount++;
            PatrolItem.tickReload(player);
            check(PatrolItem.rounds(inv.getItem(0)) == 6 && inv.getItem(1).getCount() == 3, "reload");
            PatrolItem.action(player, false);
            PatrolItem.action(player, false);
            check(PatrolItem.rounds(inv.getItem(0)) == 5, "cadence");
            for (var p : new BlockPos[]{pos,pos.east(),pos.east().north()}) {
                level.setBlockAndUpdate(p, ModBlocks.LIVENS.get().defaultBlockState());
                var piece = (LivensRack) level.getBlockEntity(p);
                piece.claim(player);
                piece.onLoad();
            }
            var rack = (LivensRack) level.getBlockEntity(pos);
            check(LivensRack.unlocked(player).isEmpty(), "locked");
            level.setBlockAndUpdate(pos.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            check(LivensRack.unlocked(player).size() == 3, "connectivity");
            level.removeBlock(pos.east(), false);
            check(LivensRack.unlocked(player).size() == 1, "split");
            level.removeBlock(pos.west(), false);
            check(LivensRack.unlocked(player).isEmpty(), "power off");
            var click = Vec3.atCenterOf(pos).add(0,0.35,-0.36);
            var wrong = DroneModules.droneStack(DroneModules.JET, false);
            ReconDroneItem.setBattery(wrong, new ItemStack(ModItems.COPPER_BATTERY.get()));
            rack.load(player,wrong,click);
            check(!rack.loaded() && !wrong.isEmpty(), "wrong hull");
            var stack = DroneModules.droneStack(DroneModules.JET | DroneModules.SMOKE, true);
            ReconDroneItem.setBattery(stack, new ItemStack(ModItems.COPPER_BATTERY.get()));
            rack.load(player,stack,click);
            check(rack.loaded() && stack.isEmpty() && level.getBlockState(pos).getValue(LivensBlock.LOADED), "cargo");
            var goal = Vec3.atCenterOf(pos.south(5));
            level.setBlockAndUpdate(pos.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            level.setBlockAndUpdate(pos.above(), Blocks.STONE.defaultBlockState());
            check(LivensRack.launch(player,goal) == 0 && rack.loaded(), "obstruction");
            level.removeBlock(pos.above(),false);
            goal = dev.descrycraft.descrycraft.server.PatrolCheck.hit(player, rack);
            check(!rack.loaded(), "dispatch");
            var drone = ReconDroneEntity.fleet(player).stream().filter(d -> d.jet() && d.hasModule(DroneModules.SMOKE))
                    .findFirst().orElseThrow();
            check(level.getBlockState(pos.above()).is(ModBlocks.FLASH.get()), "flash");
            var light = level.getBlockState(pos.above());
            light.tick(level, pos.above(), level.getRandom());
            check(level.getBlockState(pos.above()).isAir(), "light expiry");
            for (int i = 0; i < 40 && !drone.isDetonated(); i++) drone.tick();
            check(drone.isDetonated() && drone.position().subtract(goal).horizontalDistanceSqr() <= 400, "arrival");
            drone.discard();
            System.out.println("Verified Livens group, cargo, power, lighting, cadence and flight");
        } finally {
            player.tickCount = tick;
            player.setPos(old);
            player.getAbilities().instabuild = creative;
            inv.clearContent();
            for (var p : new BlockPos[]{pos, pos.west(),pos.east(),pos.east().north(),pos.above()}) level.removeBlock(p,false);
        }
    }
}
