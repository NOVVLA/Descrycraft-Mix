package dev.descrycraft.descrycraft.entity;

import dev.descrycraft.descrycraft.client.FlightTap;
import dev.descrycraft.descrycraft.item.DroneModules;
import dev.descrycraft.descrycraft.menu.ModuleWorkbenchMenu;
import dev.descrycraft.descrycraft.network.ModelView;
import dev.descrycraft.descrycraft.registry.ModEntities;
import dev.descrycraft.descrycraft.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

@net.neoforged.fml.common.EventBusSubscriber(modid = "descrycraft")
public final class ComputeCheck {
    private static Mob victim;
    private static int drops;

    @net.neoforged.bus.api.SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void xp(net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent event) {
        if (event.getEntity() == victim) drops = event.getDroppedExperience();
    }
    private static void check(boolean valid, String label) {
        if (!valid) throw new AssertionError(label);
    }

    public static void inventory(ServerPlayer player, ModuleWorkbenchMenu bench) {
        var taps = new FlightTap();
        taps.key(true, 0);
        taps.key(true, 50);
        taps.key(true, 100);
        check(taps.poll(100) == FlightTap.Action.NONE && taps.poll(651) == FlightTap.Action.SINGLE, "Repeat counted");
        for (int n = 1; n <= 3; n++) {
            taps.key(false, n * 1000);
            for (int i = 0; i < n; i++) {
                taps.key(true, n * 1000 + 100 * i);
                taps.key(false, n * 1000 + 100 * i + 50);
            }
            if (n == 1) taps.cancel();
            check(taps.poll(n * 1000 + 300) == (n == 3 ? FlightTap.Action.TRIPLE : FlightTap.Action.NONE)
                    && taps.poll(n * 1000 + 700) == FlightTap.Action.NONE, "Tap sequence " + n);
        }
        var inv = player.getInventory();
        var menu = new ModuleWorkbenchMenu(9, inv, ContainerLevelAccess.NULL, true);
        int module = DroneModules.COMPUTE, model = DroneModules.MODEL;
        for (boolean attack : new boolean[]{true, false}) {
            inv.clearContent();
            inv.setItem(1, DroneModules.droneStack(0, attack));
            inv.setItem(5, new ItemStack(ModItems.COMPUTE_MODULE.get()));
            check(menu.drones().equals(List.of(5)) && !menu.clickMenuButton(player,
                    ModuleWorkbenchMenu.button(1, model, false)), "Unfitted hull accepted");
            check(menu.clickMenuButton(player, ModuleWorkbenchMenu.button(5, model, false))
                    && bench.clickMenuButton(player, ModuleWorkbenchMenu.button(1, module, false))
                    && menu.drones().equals(List.of(1)) && DroneModules.activeOf(inv.getItem(1)) == (module | model),
                    "Configured module installation");
            DroneModules.setOff(inv.getItem(1), module);
            check(DroneModules.activeOf(inv.getItem(1)) == 0, "Model ran without compute");
            check(menu.clickMenuButton(player, ModuleWorkbenchMenu.button(1, model, true))
                    && DroneModules.of(inv.getItem(1)) == module
                    && menu.clickMenuButton(player, ModuleWorkbenchMenu.button(1, model, false))
                    && bench.clickMenuButton(player, ModuleWorkbenchMenu.button(1, module, true))
                    && DroneModules.of(inv.getItem(1)) == 0 && DroneModules.of(bench.supply(module)) == model,
                    "Module configuration lost on removal");
        }
        inv.clearContent();
    }

    public static void run(ServerLevel level, ServerPlayer player) {
        var drone = ModEntities.RECON_DRONE.get().create(level, EntitySpawnReason.COMMAND);
        drone.setBattery(new ItemStack(ModItems.COPPER_BATTERY.get()));
        drone.setModules(DroneModules.COMPUTE | DroneModules.MODEL);
        drone.setPilotId(player.getId());
        drone.setPos(8.5, 210.5, 1.5);
        drone.setYRot(0);
        drone.setXRot(0);
        var mobs = new ArrayList<Mob>();
        for (int x : new int[]{-1, 0, 1, 24}) {
            var mob = EntityTypes.COW.create(level, EntitySpawnReason.COMMAND);
            mob.setPos(x + 8.5, 210, 10.5);
            mobs.add(mob);
            if (x == 24) continue;
            mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
            mob.getAttribute(Attributes.ARMOR).setBaseValue(20);
            mob.setHealth(200);
            check(level.addFreshEntity(mob), "Mob setup");
        }
        var group = ComputeSession.group(mobs, 20);
        // The middle pair can belong to either group, but only one group contains three.
        var chain = new ArrayList<Mob>();
        for (int x : new int[]{0, 5, 8, 10}) {
            var candidate = EntityTypes.COW.create(level, EntitySpawnReason.COMMAND);
            candidate.setPos(x, 210, 10);
            chain.add(candidate);
        }
        check(ComputeSession.group(chain, 6).equals(chain.subList(1, 4)), "Overlapping groups");
        check(ComputeSession.group(java.util.Collections.nCopies(130, chain.getFirst()), 6).size() == 130,
                "Truncated dense group");
        Vec3 point = ComputeSession.marker(group);
        check(group.size() == 3 && point.distanceToSqr(new Vec3(8.5,215,10.5)) < 0.001, "Wrong group / marker");
        var roof = BlockPos.containing(point).below(2);
        level.setBlockAndUpdate(roof, Blocks.STONE.defaultBlockState());
        check(!ComputeSession.clearance(level, drone, point), "Ceiling ignored");
        level.removeBlock(roof, false);
        var view = new ModelView(drone.getId(), point, group.stream().map(Mob::getId).toList());
        var buf = io.netty.buffer.Unpooled.buffer();
        try {
            ModelView.STREAM_CODEC.encode(buf, view);
            check(view.equals(ModelView.STREAM_CODEC.decode(buf)), "Model view codec");
        } finally { buf.release(); }
        drone.compute.toggle(player, drone);
        mobs.getFirst().setPos(point.add(0, -35, 0));
        drone.setPos(point);
        check(drone.compute.tick(level, drone, player), "Missing arrival");
        for (Mob m : group) check(m.getHealth() == 90, "Model health " + m.getHealth());
        check(!drone.compute.tick(level, drone, player), "Repeated arrival");
        victim = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        victim.setPos(point);
        check(level.addFreshEntity(victim), "XP test setup");
        ComputeSession.apply(level, drone, player, victim);
        check(!victim.isAlive() && drops == 15, "Expected 15 XP, got " + drops);
        check(net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                new net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent(victim, player, 5))
                .getDroppedExperience() == 5, "Reward leaked");
        victim.discard();
        victim = null;
        for (Mob m : mobs) m.discard();
        drone.discard();
        System.out.println("Verified compute sessions, model persistence, armor, remote mobs and tap gestures");
    }
}
