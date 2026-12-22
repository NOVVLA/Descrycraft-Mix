package dev.descrycraft.descrycraft.entity;

import dev.descrycraft.descrycraft.item.DroneModules;
import dev.descrycraft.descrycraft.network.GogglePayload;
import dev.descrycraft.descrycraft.network.ScanRequest;
import dev.descrycraft.descrycraft.network.ScanState;
import dev.descrycraft.descrycraft.registry.ModEntities;
import dev.descrycraft.descrycraft.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class ScanCheck {
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }

    public static void run(ServerLevel level) {
        check(ScanFilter.reflectance(Blocks.WATER.defaultBlockState()) == 0
                && ScanFilter.reflectance(Blocks.OAK_LOG.defaultBlockState()) == 1
                && ScanFilter.reflectance(Blocks.STONE.defaultBlockState()) == 2
                && ScanFilter.reflectance(Blocks.IRON_BLOCK.defaultBlockState()) == 3
                && ScanFilter.reflectance(Blocks.GLASS.defaultBlockState()) == 4, "Reflectance ordering");
        check(ScanFilter.accepts(0, Blocks.SHORT_GRASS.defaultBlockState())
                && !ScanFilter.accepts(1, Blocks.SHORT_GRASS.defaultBlockState())
                && !ScanFilter.accepts(2, Blocks.STONE.defaultBlockState())
                && ScanFilter.accepts(2 | 2 << 2, Blocks.STONE.defaultBlockState()), "Optional scan filter");
        var drone = ModEntities.RECON_DRONE.get().create(level, EntitySpawnReason.COMMAND);
        drone.setBattery(new ItemStack(ModItems.COPPER_BATTERY.get()));
        drone.setModules(DroneModules.GAUSSIAN | DroneModules.SURVEY);
        drone.setPos(8.5, 200.5, 8.5);
        Vec3 original = drone.position();
        Vec3 motion = new Vec3(.45, 0, 0);
        var hits = new ArrayList<GogglePayload.Splat>();
        var wall = new BlockPos(11, 200, 8);
        for (int y = -2; y <= 2; y++) for (int z = -2; z <= 2; z++)
            for (int a = 0; a < 4; a++) for (int b = 0; b < 4; b++) {
                var block = wall.offset(0,y,z);
                hits.add(GogglePayload.Splat.of(block, Vec3.atLowerCornerOf(block).add(0, (a+.5)/4, (b+.5)/4),
                        Direction.WEST, true, true, true, -1));
            }
        var mixed = new ArrayList<>(hits.subList(0, 16));
        var first = mixed.getFirst();
        mixed.addFirst(GogglePayload.Splat.of(first.pos(), first.point(), Direction.WEST, true, false));
        for (var order : List.of(mixed, mixed.reversed())) {
            var nav = new ScanNavigation();
            for (int i = 0; i < 3; i++) nav.observe(order, i);
            check(nav.planes(2).isEmpty(), "Duplicate samples counted as separate sweeps");
            nav.observe(order, 3);
            check(nav.planes(3).size() == 1, "Focused weight depended on scan order");
        }
        var peripheral = mixed.stream().map(h -> GogglePayload.Splat.of(h.pos(), h.point(),
                Direction.WEST, true, false)).toList();
        var nav = new ScanNavigation();
        for (int i = 0; i < 11; i++) nav.observe(peripheral, i);
        check(nav.planes(10).isEmpty(), "Peripheral samples overcounted");
        nav.observe(peripheral, 11);
        check(nav.planes(11).size() == 1, "Peripheral samples never resolved");
        drone.navigation.observe(hits, 0);
        check(drone.navigation.planes(0).isEmpty(), "Single sweep formed an obstacle");
        check(drone.avoidScannedTerrain(motion).equals(motion), "Unresolved surface steered");
        for (int i = 1; i < 4; i++) drone.navigation.observe(hits, i);
        check(drone.navigation.planes(3).size() == 25, "Dense rectangle did not form");
        Vec3 steered = drone.navigation.steer(drone, motion, 3);
        check(steered.distanceToSqr(motion) > .001 && steered.length() <= motion.length()
                && steered.x >= 0, "Standard flight failed to avoid the scanned wall");
        drone.setModules(DroneModules.GAUSSIAN | DroneModules.SURVEY | DroneModules.JET);
        Vec3 jetMotion = new Vec3(1.2, 0, 0);
        Vec3 jet = drone.navigation.steer(drone, jetMotion, 3);
        check(jet.distanceToSqr(jetMotion) > .001 && jet.length() <= jetMotion.length(), "Jet did not avoid");
        drone.flyJet(level, jetMotion, 5);
        check(!drone.isDestroyed() && drone.position().distanceToSqr(original.add(jetMotion)) > .001,
                "Jet flight bypassed avoidance");
        drone.setPos(original);
        drone.navigation.clear();
        drone.navigation.receive(List.of(new AABB(9, 190, -100, 9.05, 210, 100)), 3);
        Vec3 stopped = drone.navigation.steer(drone, motion, 3);
        check(stopped.x < motion.x && stopped.length() < motion.length(), "Closed corridor did not brake");
        var retreat = new Vec3(-.01, 0, 0);
        var slide = new Vec3(0, 0, .02);
        check(drone.navigation.steer(drone, retreat, 3).equals(retreat), "Cannot back out of margin");
        check(drone.navigation.steer(drone, slide, 3).equals(slide), "Cannot slide along margin");
        check(drone.navigation.planes(23).isEmpty(), "Stale client geometry used");
        drone.navigation.clear();
        for (int i = 0; i < 4; i++) drone.navigation.observe(hits, i);
        check(drone.navigation.planes(3 + ScanNavigation.LIFETIME).isEmpty(), "Old obstacle never expired");
        drone.setScanOptions(ScanFilter.IGNORE_GRASS | ScanFilter.ENABLED | 3 << 2);
        check(drone.navigation.planes(3).isEmpty(), "Changing filter retained hidden scan geometry");
        var item = drone.toStack();
        var restored = ModEntities.RECON_DRONE.get().create(level, EntitySpawnReason.COMMAND);
        restored.loadSurvey(item);
        check(restored.scanOptions() == drone.scanOptions(), "Item lost filter settings");
        var saved = net.minecraft.world.level.storage.TagValueOutput.createWithContext(
                net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess());
        drone.saveWithoutId(saved);
        restored.load(net.minecraft.world.level.storage.TagValueInput.create(
                net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), saved.buildResult()));
        check(restored.scanOptions() == drone.scanOptions(), "Save lost filter settings");
        var grass = new BlockPos(8, 201, 10);
        var behind = grass.south();
        level.setBlockAndUpdate(grass.below(), Blocks.DIRT.defaultBlockState());
        level.setBlockAndUpdate(grass, Blocks.SHORT_GRASS.defaultBlockState());
        level.setBlockAndUpdate(behind, Blocks.STONE.defaultBlockState());
        Vec3 eye = Vec3.atCenterOf(grass.north(2)).add(0, -.25, 0);
        var ray = new ClipContext(eye, eye.add(0,0,5), ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, drone);
        check(ScanFilter.clip(level, ray, 0).getBlockPos().equals(grass)
                && ScanFilter.clip(level, ray, 1).getBlockPos().equals(behind), "Grass was not transparent to scans");
        check(ScanFilter.clip(level, ray, 2 | 4 << 2).getBlockPos().equals(grass),
                "Reflectance filter saw through rejected opaque geometry");
        level.removeBlock(grass, false);
        level.removeBlock(grass.below(), false);
        level.removeBlock(behind, false);
        var wire = io.netty.buffer.Unpooled.buffer();
        try {
            var state = new ScanState(5, List.of(new AABB(1,2,3,4,5,6)));
            ScanState.STREAM_CODEC.encode(wire, state);
            check(ScanState.STREAM_CODEC.decode(wire).equals(state), "Navigation codec");
            var request = new ScanRequest(5, 15);
            ScanRequest.STREAM_CODEC.encode(wire, request);
            check(ScanRequest.STREAM_CODEC.decode(wire).equals(request), "Filter codec");
        } finally { wire.release(); }
        drone.discard();
        restored.discard();
        System.out.println("Verified 3DGS filters, dense surfaces, standard and jet avoidance, expiry and persistence");
    }
}
