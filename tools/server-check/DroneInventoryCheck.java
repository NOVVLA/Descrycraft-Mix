package dev.descrycraft.descrycraft.check;

import dev.descrycraft.descrycraft.item.DroneModules;
import dev.descrycraft.descrycraft.item.ReconDroneItem;
import dev.descrycraft.descrycraft.registry.ModDataComponents;
import dev.descrycraft.descrycraft.registry.ModEntities;
import dev.descrycraft.descrycraft.registry.ModItems;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;
import dev.descrycraft.descrycraft.entity.DroneImpact;
import dev.descrycraft.descrycraft.entity.ReconDroneEntity;
import dev.descrycraft.descrycraft.block.LaunchBox;
import dev.descrycraft.descrycraft.entity.SurfaceSurvey;
import dev.descrycraft.descrycraft.network.FleetPayload;
import dev.descrycraft.descrycraft.network.GogglePayload;
import dev.descrycraft.descrycraft.menu.ModuleWorkbenchMenu;
import dev.descrycraft.descrycraft.registry.DroneEffects;
import dev.descrycraft.descrycraft.server.SmokeClouds;
import dev.descrycraft.descrycraft.network.SmokePayload;
import dev.descrycraft.descrycraft.network.FitRequest;
import dev.descrycraft.descrycraft.server.DroneFitting;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/** Only compiled for the disposable dedicated-server smoke test. */
@EventBusSubscriber(modid = "descrycraft")
public final class DroneInventoryCheck {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    @SubscribeEvent
    public static void verify(ServerStartedEvent event) {
        var level = event.getServer().overworld();
        dev.descrycraft.descrycraft.entity.ScanCheck.run(level);
        // NeoForge FakePlayer rejects every mount. Use vanilla riding with an unconnected listener.
        var profile = new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "SurveyCheck");
        var player = new ServerPlayer(event.getServer(), level, profile, ClientInformation.createDefault());
        new ServerGamePacketListenerImpl(event.getServer(), new Connection(PacketFlow.SERVERBOUND), player,
                CommonListenerCookie.createInitial(profile, false)) {
            @Override
            public void send(net.minecraft.network.protocol.Packet<?> packet) {}
        };
        var inv = player.getInventory();
        inv.clearContent();
        inv.setSelectedSlot(0);
        player.getAbilities().instabuild = false;
        var hull = DroneModules.droneStack(DroneModules.HIGH_EXPLOSIVE | DroneModules.SPEED, true);
        DroneModules.setOff(hull, DroneModules.SPEED);
        inv.setItem(0, hull);
        inv.setItem(1, new ItemStack(ModItems.SMOKE.get(), 2));
        var request = new FitRequest(0, DroneModules.SMOKE);
        var fittingTick = new PlayerTickEvent.Post(player);
        DroneFitting.start(player, request);
        inv.setSelectedSlot(2);
        player.tickCount++;
        DroneFitting.tick(fittingTick);
        inv.setSelectedSlot(0);
        player.tickCount += 200;
        DroneFitting.tick(fittingTick);
        check(inv.getItem(1).getCount() == 2 && inv.getItem(0) == hull, "Fitting survived hand change");
        DroneFitting.start(player, request);
        for (int n = 1; n <= 199; ++n) {
            player.tickCount++;
            DroneFitting.tick(fittingTick);
        }
        check(inv.getItem(1).getCount() == 2 && inv.getItem(0) == hull, "Fitting completed early");
        player.tickCount++;
        DroneFitting.tick(fittingTick);
        check(DroneModules.activeOf(inv.getItem(0)) == DroneModules.SMOKE
                && DroneModules.offOf(inv.getItem(0)) == DroneModules.SPEED
                && inv.getItem(1).getCount() == 1 && inv.countItem(ModItems.HIGH_EXPLOSIVE.get()) == 1,
                "Fitting lost or duplicated an item");
        DroneFitting.start(player, new FitRequest(0, 0));
        player.tickCount += 200;
        DroneFitting.tick(fittingTick);
        check(DroneModules.of(inv.getItem(0)) == DroneModules.SPEED && inv.countItem(ModItems.SMOKE.get()) == 2,
                "Return to default failed");
        DroneFitting.start(player, request);
        inv.setItem(1, ItemStack.EMPTY);
        player.tickCount += 200;
        DroneFitting.tick(fittingTick);
        check(DroneModules.of(inv.getItem(0)) == DroneModules.SPEED, "Missing item installed");
        inv.clearContent();
        System.out.println("Verified 200-tick fitting and cancellation");
        player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        check(player.getAbilities().instabuild, "Expected creative mode");
        inv.setItem(0, DroneModules.droneStack(DroneModules.SPEED, true));
        inv.setItem(1, new ItemStack(ModItems.SMOKE.get(), 2));
        DroneFitting.start(player, request);
        // A slot sync can replace the stack without changing its contents.
        inv.setItem(0, inv.getItem(0).copy());
        player.tickCount += 199;
        DroneFitting.tick(fittingTick);
        check(DroneModules.of(inv.getItem(0)) == DroneModules.SPEED, "Creative fitting completed early");
        player.tickCount++;
        DroneFitting.tick(fittingTick);
        check(DroneModules.activeOf(inv.getItem(0)) == (DroneModules.SPEED | DroneModules.SMOKE)
                && inv.getItem(1).getCount() == 2, "Creative fitting failed or consumed inventory");
        DroneFitting.start(player, new FitRequest(0, 0));
        DroneModules.setOff(inv.getItem(0), DroneModules.SPEED);
        player.tickCount += 200;
        DroneFitting.tick(fittingTick);
        check(DroneModules.activeOf(inv.getItem(0)) == DroneModules.SMOKE, "Changed stack accepted");
        inv.clearContent();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        System.out.println("Verified creative fitting and slot sync");
        check(ReconDroneEntity.BATTERY_DRAIN_TICKS == 120, "Wrong default battery interval");
        var bench = new ModuleWorkbenchMenu(8, inv);
        dev.descrycraft.descrycraft.entity.ComputeCheck.inventory(player, bench);
        inv.setItem(3, DroneModules.droneStack(0, false));
        inv.setItem(6, DroneModules.droneStack(0, true));
        inv.setItem(29, new ItemStack(ModItems.SURVEY.get(), 2));
        check(bench.drones().equals(java.util.List.of(3, 6)), "Bench inventory");
        int install = ModuleWorkbenchMenu.button(3, DroneModules.SURVEY, false);
        inv.setItem(30, new ItemStack(ModItems.GAUSSIAN_MODULE.get()));
        int splat = ModuleWorkbenchMenu.button(3, DroneModules.GAUSSIAN, false);
        check(!bench.clickMenuButton(player, splat) && !inv.getItem(30).isEmpty(), "Missing elevation accepted");
        check(!bench.clickMenuButton(player, ModuleWorkbenchMenu.button(6, DroneModules.SURVEY, false)),
                "Bench accepted wrong hull");
        check(bench.clickMenuButton(player, install) && !bench.clickMenuButton(player, install)
                && DroneModules.of(inv.getItem(3)) == DroneModules.SURVEY && inv.getItem(29).getCount() == 1,
                "Duplicate install or lost board");
        DroneModules.setOff(inv.getItem(3), DroneModules.SURVEY);
        check(!bench.clickMenuButton(player, splat), "Disabled survey accepted");
        DroneModules.setOff(inv.getItem(3), 0);
        check(bench.clickMenuButton(player, splat) && inv.getItem(30).isEmpty()
                && DroneModules.activeOf(inv.getItem(3)) == (DroneModules.SURVEY | DroneModules.GAUSSIAN)
                && !bench.clickMenuButton(player, ModuleWorkbenchMenu.button(3, DroneModules.SURVEY, true)),
                "Gaussian install or prerequisite removal");
        check(DroneModules.pruneUnsatisfied(DroneModules.GAUSSIAN) == 0, "Orphaned splats still active");
        check(bench.clickMenuButton(player, ModuleWorkbenchMenu.button(3, DroneModules.GAUSSIAN, true))
                && inv.countItem(ModItems.GAUSSIAN_MODULE.get()) == 1, "Gaussian refund");
        check(bench.clickMenuButton(player, ModuleWorkbenchMenu.button(3, DroneModules.SURVEY, true))
                && inv.countItem(ModItems.SURVEY.get()) == 2, "Bench refund");
        ItemStack jet = new ItemStack(ModItems.JET_MODULE.get());
        jet.setDamageValue(3100);
        inv.setItem(40, jet);
        check(bench.clickMenuButton(player, ModuleWorkbenchMenu.button(3, DroneModules.JET, false))
                && DroneModules.jetWear(inv.getItem(3)) == 3100 && inv.getItem(40).isEmpty(), "Offhand jet wear");
        for (int n = 0; n < 36; n++) if (inv.getItem(n).isEmpty()) inv.setItem(n, new ItemStack(Blocks.STONE, 64));
        check(!bench.clickMenuButton(player, ModuleWorkbenchMenu.button(3, DroneModules.JET, true))
                && DroneModules.jetWear(inv.getItem(3)) == 3100, "Full backpack lost jet");
        inv.clearContent();
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(ModItems.FLIGHT_GOGGLES.get()));
        check(GogglePayload.worn(player), "Goggles not equipped");
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, ItemStack.EMPTY);
        check(!GogglePayload.worn(player), "Goggles remained active");
        System.out.println("Verified inventory bench, offhand, wear, full inventory and battery interval");
        var legacy = new ItemStack(ModItems.RECON_DRONE.get());
        legacy.set(ModDataComponents.DRONE_MODULES.get(), 3 | DroneModules.FOLLOW);
        check(DroneModules.attackHull(legacy) && DroneModules.of(legacy) == DroneModules.FOLLOW,
                "Legacy role was lost or exposed as a board");
        for (boolean attack : new boolean[]{false, true}) {
            var type = attack ? ModEntities.ATTACK_DRONE.get() : ModEntities.RECON_DRONE.get();
            var drone = type.create(level, EntitySpawnReason.SPAWN_ITEM_USE);
            check(drone != null && drone.isAttackDrone() == attack, "Wrong entity type");
            var pack = new ItemStack(ModItems.COPPER_BATTERY.get());
            ModItems.COPPER_BATTERY.get().setCharge(pack, 13);
            drone.setBattery(pack);
            check(drone.flightSpeed() * 20 > 5.612, "Bare cruise too slow");
            double onset = drone.staticOnset();
            drone.setModules(DroneModules.FOLLOW | DroneModules.GIMBAL);
            drone.setModulesOff(DroneModules.FOLLOW);
            check(drone.hasModule(DroneModules.GIMBAL) != attack, "Gimbal eligibility");
            check(attack || drone.staticOnset() > onset, "Optical link upgrade");
            var stack = drone.toStack();
            check(stack.is(attack ? ModItems.ATTACK_DRONE.get() : ModItems.RECON_DRONE.get()), "Wrong return item");
            check(DroneModules.attackHull(stack) == attack && DroneModules.offOf(stack) == DroneModules.FOLLOW,
                    "Loadout did not survive pickup");
            check(ItemStack.matches(pack, ReconDroneItem.batteryOf(stack)), "Battery changed");
            var ops = level.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
            var saved = ItemStack.CODEC.encodeStart(ops, stack).getOrThrow();
            stack = ItemStack.CODEC.parse(ops, saved).getOrThrow();
            check(ItemStack.matches(pack, ReconDroneItem.batteryOf(stack)), "Battery changed after saving");
            check(DroneModules.remove(stack, DroneModules.GIMBAL).is(ModItems.GIMBAL_MODULE.get()), "Lost board");
            check(DroneModules.remove(stack, DroneModules.GIMBAL).isEmpty(), "Duplicated board");
            check(ModItems.GIMBAL_MODULE.get().canInstallOn(stack) != attack, "Bench hull filter");
            check(ModItems.SMOKE.get().canInstallOn(stack) == attack, "Smoke eligibility");
            DroneModules.install(stack, DroneModules.SMOKE);
            check(!ModItems.HIGH_EXPLOSIVE.get().canInstallOn(stack), "Simultaneous payloads");
            if (attack) check(DroneModules.remove(stack, DroneModules.SMOKE).is(ModItems.SMOKE.get()), "Smoke removal");
            check(ModItems.SIGNAL_MODULE_MK1.get().canInstallOn(stack), "Unexpected prerequisite");
        }
        var origin = new BlockPos(8, 100, 8);
        for (int wall : new int[]{100, 0, -1}) {
            var cloud = new SmokeClouds(origin);
            while (!cloud.fill(p -> wall < 0 ? p.distSqr(origin) <= 1 : p.getX() <= 8 + wall)) {}
            check(cloud.cells().size() == (wall < 0 ? 7 : 14137), "Wrong volume");
            var buf = io.netty.buffer.Unpooled.buffer();
            try {
                var packet = new SmokePayload(cloud.cells(), 300);
                SmokePayload.STREAM_CODEC.encode(buf, packet);
                check(packet.equals(SmokePayload.STREAM_CODEC.decode(buf)), "Smoke packet round trip");
            } finally {
                buf.release();
            }
            if (wall == 0) check(cloud.cells().stream().allMatch(p -> p.getX() <= 8), "Smoke crossed wall");
            if (wall == 100) check(cloud.cells().stream().allMatch(p -> p.distSqr(origin) <= 225), "Wrong radius");
        }
        level.setChunkForced(0, 0, true);
        level.getChunkSource().tick(() -> true, false);
        long deadline = System.nanoTime() + 15_000_000_000L;
        event.getServer().managedBlock(() -> level.isPositionEntityTicking(origin) || System.nanoTime() > deadline);
        check(level.isPositionEntityTicking(origin), "Test chunk not ticking");
        dev.descrycraft.descrycraft.server.BayonetCheck.run(level);
        dev.descrycraft.descrycraft.server.ChargeCombatCheck.run(level);
        dev.descrycraft.descrycraft.camera.CameraCheck.run(level);
        dev.descrycraft.descrycraft.server.ScopeCheck.run(level);
        dev.descrycraft.descrycraft.entity.JetCheck.run(level, player);
        dev.descrycraft.descrycraft.entity.ComputeCheck.run(level, player);
        dev.descrycraft.descrycraft.power.PowerCheck.run(player);
        dev.descrycraft.descrycraft.block.LivensCheck.run(player);
        var drone = ModEntities.ATTACK_DRONE.get().create(level, EntitySpawnReason.COMMAND);
        drone.setBattery(new ItemStack(ModItems.COPPER_BATTERY.get()));
        var center = new net.minecraft.world.phys.Vec3(8.5, 100.5, 8.5);
        var scout = ModEntities.RECON_DRONE.get().create(level, EntitySpawnReason.COMMAND);
        var second = ModEntities.ATTACK_DRONE.get().create(level, EntitySpawnReason.COMMAND);
        player.setPos(center.add(0, 0, 1));
        scout.setPos(center.add(0, 3, 0));
        second.setPos(center.add(4, 3, 0));
        for (var unit : new ReconDroneEntity[]{scout, second}) {
            unit.setOwner(player);
            unit.setBattery(new ItemStack(ModItems.COPPER_BATTERY.get()));
            check(level.addFreshEntity(unit), "Could not deploy");
        }
        check(ReconDroneEntity.fleet(player).size() == 2, "Fleet missing drone");
        int limit = ReconDroneEntity.MAX_DEPLOYED;
        ReconDroneEntity.MAX_DEPLOYED = 2;
        check(ReconDroneEntity.atDeploymentLimit(player), "Fleet cap ignored");
        ReconDroneEntity.MAX_DEPLOYED = 4;
        check(!ReconDroneEntity.atDeploymentLimit(player), "Second drone blocked");
        ReconDroneEntity.MAX_DEPLOYED = limit;
        check(ReconDroneEntity.findLinkable(level, player, second.getId()) == second, "Wrong selection");
        second.setOwner(null);
        check(ReconDroneEntity.findLinkable(level, player, second.getId()) == null, "Foreign selection fell back");
        second.setOwner(player);
        level.setBlockAndUpdate(origin, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(origin.below(), Blocks.DIAMOND_BLOCK.defaultBlockState());
        scout.survey.sample(level, scout);
        second.survey.sample(level, second);
        check(second.survey.snapshot().tiles().isEmpty(), "Attack hull mapped terrain");
        var base = scout.survey.snapshot().tiles();
        check(!base.isEmpty() && base.stream().allMatch(t -> t.pos().getY() == SurfaceSurvey.UNKNOWN
                && !t.block().getPath().equals("diamond_block")), "Hidden surface or height leaked");
        var basic = scout.survey.sample(level, scout, true);
        check(!basic.isEmpty() && basic.stream().allMatch(t -> t.offset() == -1
                && t.pos().getY() == SurfaceSurvey.UNKNOWN), "Basic feed leaked altitude");
        check(second.survey.sample(level, second, true).isEmpty(), "Wrong hull sent point cloud");
        scout.setModules(DroneModules.SURVEY | DroneModules.SLING);
        var wall = origin.above(3).south(2);
        level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(wall.south(), Blocks.GOLD_BLOCK.defaultBlockState());
        scout.setYRot(0);
        scout.setXRot(0);
        var points = scout.survey.sample(level, scout, true);
        check(points.stream().anyMatch(p -> !p.ground() && p.pos().equals(wall)
                && p.point().z == wall.getZ()), "Missing vertical surface");
        check(points.stream().noneMatch(p -> p.pos().equals(wall.south()) || p.pos().equals(origin.below())),
                "Survey mapped a hidden block");
        check(scout.survey.splats(level, scout).isEmpty(), "Ordinary elevation received splats");
        int previous = scout.getModules();
        scout.setModules(previous | DroneModules.GAUSSIAN);
        scout.setModulesOff(DroneModules.SURVEY);
        check(scout.survey.splats(level, scout).isEmpty(), "Disabled prerequisite produced splats");
        scout.setModulesOff(0);
        var hits = scout.survey.splats(level, scout);
        check(hits.size() <= GogglePayload.MAX_SPLATS
                && hits.stream().anyMatch(h -> h.focused() && h.full() && h.pos().equals(wall)
                    && h.point().z == wall.getZ())
                && hits.stream().noneMatch(h -> h.pos().equals(wall.south()) || h.pos().equals(origin.below())),
                "Gaussian first surface or budget");
        dev.descrycraft.descrycraft.client.SplatHistoryCheck.run();
        var feed = new GogglePayload(level.dimension().identifier(), scout.getId(), scout.blockPosition(),
                true, points, java.util.List.of(2, 5), true, hits);
        var wire = io.netty.buffer.Unpooled.buffer();
        try {
            GogglePayload.STREAM_CODEC.encode(wire, feed);
            check(feed.equals(GogglePayload.STREAM_CODEC.decode(wire)), "Goggle packet mismatch");
        } finally {
            wire.release();
        }
        level.removeBlock(wall, false);
        level.removeBlock(wall.south(), false);
        var cow = EntityTypes.COW.create(level, EntitySpawnReason.COMMAND);
        cow.setPos(center.add(0, 2.5, 3));
        check(level.addFreshEntity(cow), "Could not place moving sample");
        check(scout.survey.splats(level, scout).stream().anyMatch(h -> h.living() && h.focused()),
                "Missing living return");
        cow.discard();
        var eyeBlock = BlockPos.containing(scout.getEyePosition());
        var far = eyeBlock.above(32);
        var near = eyeBlock.above(2);
        level.setBlockAndUpdate(far, Blocks.STONE.defaultBlockState());
        scout.setXRot(90);
        check(scout.survey.splats(level, scout).stream().noneMatch(h -> h.pos().equals(far)),
                "Rear sweep exceeded its range");
        scout.setXRot(-90);
        var distant = scout.survey.splats(level, scout);
        long farHits = distant.stream().filter(h -> h.pos().equals(far) && h.focused()).count();
        check(farHits > 0, "Forward sweep did not reach 32 blocks");
        level.setBlockAndUpdate(near, Blocks.STONE.defaultBlockState());
        var adjacent = scout.survey.splats(level, scout);
        check(adjacent.stream().filter(h -> h.pos().equals(near)).count() > farHits
                && adjacent.stream().noneMatch(h -> h.pos().equals(far)), "Wrong density or occlusion");
        level.removeBlock(near, false);
        level.removeBlock(far, false);
        for (var direction : net.minecraft.core.Direction.values())
            level.setBlockAndUpdate(eyeBlock.relative(direction), Blocks.STONE.defaultBlockState());
        var sphere = scout.survey.splats(level, scout);
        check(sphere.stream().filter(h -> !h.focused()).map(h -> h.pos()).distinct().count() == 6,
                "Spherical sweep missed an axis");
        for (var direction : net.minecraft.core.Direction.values()) level.removeBlock(eyeBlock.relative(direction), false);
        scout.setXRot(0);
        scout.setModules(previous);
        System.out.println("Verified Gaussian dependency, visibility, living returns, history and wire format");
        System.out.println("Verified goggle ground, wall samples, occlusion and codec");
        scout.survey.sample(level, scout);
        check(scout.survey.snapshot().tiles().stream().anyMatch(t -> t.pos().equals(origin)), "Missing elevation");
        var packet = new FleetPayload(java.util.List.of(FleetPayload.Entry.of(scout, player), FleetPayload.Entry.of(second, player)));
        check(packet.entries().getFirst().modules() == (DroneModules.SURVEY | DroneModules.SLING)
                && packet.entries().getFirst().capacity() == 25, "Missing remote loadout");
        var bytes = io.netty.buffer.Unpooled.buffer();
        try {
            FleetPayload.STREAM_CODEC.encode(bytes, packet);
            check(FleetPayload.STREAM_CODEC.decode(bytes).equals(packet), "Fleet packet mismatch");
        } finally {
            bytes.release();
        }
        level.removeBlock(origin, false);
        level.removeBlock(origin.below(), false);
        player.setPos(center.add(0, 0, 0.5));
        player.setShiftKeyDown(false);
        var slingBattery = scout.getBattery().copy();
        scout.setBattery(ItemStack.EMPTY);
        var slingPosition = scout.position();
        scout.interact(player, net.minecraft.world.InteractionHand.MAIN_HAND, center);
        check(!player.isPassenger() && !scout.isPiloted() && scout.position().equals(slingPosition),
                "Unpowered sling attached or moved the airframe");
        scout.setBattery(slingBattery);
        scout.interact(player, net.minecraft.world.InteractionHand.MAIN_HAND, center);
        check(player.getVehicle() == scout && scout.isPilotedBy(player), "Sling attach failed");
        level.setBlockAndUpdate(origin.above().east(), Blocks.STONE.defaultBlockState());
        check(scout.clipSling(new net.minecraft.world.phys.Vec3(1,0,0)).x < 0.5, "Passenger crossed a wall");
        level.removeBlock(origin.above().east(), false);
        player.stopRiding();
        check(!scout.isVehicle() && !scout.isPiloted(), "Dismount did not unlink");
        scout.hurtServer(level, level.damageSources().generic(), 10000);
        check(scout.isDestroyed() && !scout.isRemoved() && !scout.beginRecall()
                && !scout.linkable(player), "Wreck was lost or operable");
        level.setBlockAndUpdate(origin, Blocks.STONE.defaultBlockState());
        for (int i = 0; i < 25; ++i) scout.tick();
        check(Math.abs(scout.getY() - 101.0) < 0.01, "Wreck did not settle");
        var report = net.minecraft.util.ProblemReporter.DISCARDING;
        var savedWreck = net.minecraft.world.level.storage.TagValueOutput.createWithContext(report, level.registryAccess());
        scout.saveWithoutId(savedWreck);
        var restored = ModEntities.RECON_DRONE.get().create(level, EntitySpawnReason.COMMAND);
        restored.load(net.minecraft.world.level.storage.TagValueInput.create(report, level.registryAccess(), savedWreck.buildResult()));
        check(restored.isDestroyed() && restored.isOwnedBy(player) && restored.survey.snapshot().equals(scout.survey.snapshot())
                && ItemStack.matches(restored.toStack(), scout.toStack()), "Wreck save lost data");
        level.removeBlock(origin, false);
        player.setShiftKeyDown(true);
        scout.interact(player, net.minecraft.world.InteractionHand.MAIN_HAND, center);
        var recovered = inv.getItem(0);
        check(scout.isRemoved() && DroneModules.of(recovered) == (DroneModules.SURVEY | DroneModules.SLING)
                && !ReconDroneItem.batteryOf(recovered).isEmpty()
                && scout.survey.snapshot().equals(recovered.get(ModDataComponents.SURVEY_LOG.get())), "Recovery lost data");
        inv.clearContent();
        player.setShiftKeyDown(false);
        second.discard();
        System.out.println("Verified fleet selection, survey, sling clearance and wreck recovery");
        var boxBlock = dev.descrycraft.descrycraft.registry.ModBlocks.LAUNCH_BOX.get();
        player.setPos(center.add(0, 0, 5));
        player.setYRot(180);
        level.setBlockAndUpdate(origin, boxBlock.defaultBlockState());
        var lower = (LaunchBox) level.getBlockEntity(origin);
        lower.claim(player);
        check(boxBlock.fits(level, origin.above()), "Second box refused");
        level.setBlockAndUpdate(origin.above(), boxBlock.defaultBlockState());
        var upper = (LaunchBox) level.getBlockEntity(origin.above());
        upper.claim(player);
        check(!boxBlock.fits(level, origin.above(2)) && !boxBlock.fits(level, origin.below()), "Third box");
        for (var box : java.util.List.of(lower, upper)) {
            for (int n = 0; n < 5; n++) {
                var unit = DroneModules.droneStack(DroneModules.GIMBAL, false);
                ReconDroneItem.setBattery(unit, new ItemStack(ModItems.COPPER_BATTERY.get()));
                box.insert(player, unit);
                check(unit.isEmpty() == (n < 4), "Wrong slot accounting");
            }
        }
        check(upper.total() == 8 && lower.total() == 8 && LaunchBox.find(player) != null, "Stack discovery");
        var boxSave = lower.saveWithoutMetadata(level.registryAccess());
        lower.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(report, level.registryAccess(), boxSave));
        check(lower.total() == 8 && lower.owns(player), "Stack save lost items or owner");
        level.setBlockAndUpdate(origin.above(2), Blocks.STONE.defaultBlockState());
        check(upper.launch(player, true) == 0 && lower.total() == 8, "Obstructed exit");
        level.removeBlock(origin.above(2), false);
        for (int y = 0; y <= 2; y++) level.setBlockAndUpdate(origin.offset(0, y, 2), Blocks.STONE.defaultBlockState());
        check(upper.launch(player, true) == 0 && LaunchBox.find(player) == null, "Launched through a wall");
        for (int y = 0; y <= 2; y++) level.removeBlock(origin.offset(0, y, 2), false);
        ReconDroneEntity.MAX_DEPLOYED = 8;
        check(lower.launch(player, false) == 1 && upper.total() == 7, "Single launch");
        var lead = ReconDroneEntity.fleet(player).getFirst();
        ReconDroneEntity.MAX_DEPLOYED = 4;
        check(upper.launch(player, true) == 3 && upper.total() == 4, "Partial launch ignored cap");
        ReconDroneEntity.MAX_DEPLOYED = 8;
        check(lower.launch(player, true) == 4 && upper.total() == 0, "Full launch");
        var group = lead.swarm.members();
        check(group.size() == 8 && group.stream().allMatch(d -> d.swarm.leader() == lead
                && d.hasModule(DroneModules.GIMBAL)), "Leader or loadout");
        var wing = group.get(1);
        check(!wing.linkable(player) && lead.linkable(player), "Link bypassed leader");
        lead.setYRot(75);
        lead.setRoll(33);
        lead.swarm.cycleSpacing();
        for (int i = 0; i < 24; ++i) wing.swarm.fly();
        check(wing.swarm.spacing() == 2 && Math.abs(wing.distanceTo(lead) - 4.5) < 0.1
                && wing.getYRot() == 75 && wing.getRoll() == 33, "Formation flight");
        var backup = net.minecraft.world.level.storage.TagValueOutput.createWithContext(report, level.registryAccess());
        wing.saveWithoutId(backup);
        wing.discard();
        var reloaded = ModEntities.RECON_DRONE.get().create(level, EntitySpawnReason.COMMAND);
        reloaded.load(net.minecraft.world.level.storage.TagValueInput.create(report, level.registryAccess(), backup.buildResult()));
        check(level.addFreshEntity(reloaded) && lead.swarm.members().get(1) == reloaded
                && reloaded.swarm.spacing() == 2, "Group membership lost on reload");
        lead.discard();
        check(reloaded.swarm.leader() == reloaded && reloaded.linkable(player), "Succession");
        var remaining = reloaded.swarm.members();
        check(remaining.size() == 7 && reloaded.swarm.recall()
                && remaining.stream().allMatch(ReconDroneEntity::isRecalling), "Partial group recall");
        for (var unit : remaining) unit.discard();
        var bare = DroneModules.droneStack(0, false);
        lower.insert(player, bare);
        check(lower.launch(player, true) == 0 && lower.total() == 1, "Unpowered launch");
        lower.take(player);
        check(lower.total() == 0 && inv.countItem(ModItems.RECON_DRONE.get()) == 1, "Unloading failed");
        inv.clearContent();
        level.removeBlock(origin.above(), false);
        level.removeBlock(origin, false);
        ReconDroneEntity.MAX_DEPLOYED = limit;
        System.out.println("Verified stacked launch, sight, inventory, spacing and succession");
        var horse = EntityTypes.ZOMBIE_HORSE.create(level, EntitySpawnReason.COMMAND);
        float air = horse.getMaxHealth() * 1.5F;
        for (int distance : new int[]{1, 2, 6, -5, 7, 10, 11, 18, 19, 25, 26, 3, 4, -4, 9, 12}) {
            boolean heavy = distance == 3 || Math.abs(distance) == 4 || distance == 9 || distance == 12;
            int range = Math.abs(distance);
            drone.setModules(heavy ? DroneModules.HIGH_EXPLOSIVE : 0);
            var target = EntityTypes.COW.create(level, EntitySpawnReason.COMMAND);
            target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
            target.setHealth(200);
            target.setPos(distance >= 7 ? center.add(0, distance, 0) : center.add(distance, 0, 0));
            check(level.addFreshEntity(target) && level.getEntity(target.getId()) == target, "Target not loaded at " + distance);
            var hit = origin.south();
            if (heavy) {
                level.setBlockAndUpdate(hit, Blocks.BEDROCK.defaultBlockState());
                level.setBlockAndUpdate(hit.above(), Blocks.BEDROCK.defaultBlockState());
                level.setBlockAndUpdate(hit.south(), Blocks.OBSIDIAN.defaultBlockState());
                level.setBlockAndUpdate(hit.south().above(), Blocks.NETHERITE_BLOCK.defaultBlockState());
            }
            if (distance < 0) {
                for (var pos : BlockPos.betweenClosed(origin.offset(-2,-1,-1), origin.offset(-2,2,1)))
                    level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            }
            DroneImpact.apply(level, drone, center, heavy ? hit : null);
            float damage = heavy ? (range <= 3 ? 180 : 0) : range <= 10 ? air + (range <= 1 ? 15 : 0) : 0;
            check(target.getHealth() == 200 - damage, "Unexpected health at " + distance + " = " + target.getHealth());
            check(target.hasEffect(DroneEffects.FRAGMENT) == (!heavy && range <= 25), "Fragment range " + distance);
            check(target.hasEffect(DroneEffects.SUPPRESSED) == (!heavy && distance > 0 && range <= 18),
                    "Suppression range / cover " + distance);
            if (distance < 0) {
                check(level.getBlockState(origin.west(2)).isAir() == heavy, "Wall destruction");
                for (var pos : BlockPos.betweenClosed(origin.offset(-2,-1,-1), origin.offset(-2,2,1)))
                    level.removeBlock(pos, false);
            }
            if (heavy) {
                check(level.getBlockState(hit).isAir() && level.getBlockState(hit.above()).is(Blocks.BEDROCK)
                        && level.getBlockState(hit.south()).isAir() && level.getBlockState(hit.south().above()).isAir(),
                        "Direct bedrock / adjacent hard blocks");
                level.removeBlock(hit.above(), false);
                boolean shock = distance > 0 && range <= 9;
                check(target.hasEffect(net.minecraft.world.effect.MobEffects.NAUSEA) == shock
                        && target.hasEffect(net.minecraft.world.effect.MobEffects.SLOWNESS) == shock,
                        "Shock range / cover " + distance);
                if (distance == 4) {
                    target.setNoGravity(true);
                    target.setNoAi(true);
                    float yaw = target.getYRot();
                    float total = 0;
                    for (int tick = 1; tick <= 20; tick++) {
                        level.tickNonPassenger(target);
                        total += net.minecraft.util.Mth.wrapDegrees(target.getYRot() - yaw);
                        yaw = target.getYRot();
                        check(Math.abs(Math.abs(total) - 13.5F * tick) < 0.01, "Shock turn at tick " + tick);
                    }
                    check(target.distanceToSqr(center.add(4, 0, 0)) < 0.001, "Shock moved target");
                    check(target.getEffect(net.minecraft.world.effect.MobEffects.SLOWNESS).getAmplifier() == 0,
                            "Shock movement lock outlasted turn");
                }
            }
            if (distance == 10) {
                for (int tick = 1; tick <= 60; tick++) {
                    target.baseTick();
                    check(target.getHealth() == 200 - damage - tick / 20, "Fragment tick " + tick);
                }
            }
            target.discard();
        }
        for (boolean witch : new boolean[]{false, true}) {
            var owner = (witch ? EntityTypes.WITCH : EntityTypes.SKELETON).create(level, EntitySpawnReason.COMMAND);
            owner.setPos(center);
            level.addFreshEntity(owner);
            owner.addEffect(new net.minecraft.world.effect.MobEffectInstance(DroneEffects.SUPPRESSED, 60));
            var shot = (witch ? EntityTypes.SPLASH_POTION : EntityTypes.ARROW).create(level, EntitySpawnReason.COMMAND);
            shot.setPos(center);
            shot.setOwner(owner);
            shot.shoot(1, 0, 0, 1, 0);
            level.addFreshEntity(shot);
            check(Math.abs(shot.getDeltaMovement().z) > 0.7, "Suppression failed " + witch);
            shot.discard();
            owner.discard();
        }
        dev.descrycraft.descrycraft.server.SmokeAiCheck.run(level, player);
        level.setChunkForced(0, 0, false);
        System.out.println("Verified impact, cover and smoke volume");
        System.out.println("Verified drone inventory and module round trips");
    }
}
