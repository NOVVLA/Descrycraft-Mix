package dev.descrycraft.descrycraft.camera;

import com.mojang.authlib.GameProfile;
import dev.descrycraft.descrycraft.camera.Photograph.Plate;
import dev.descrycraft.descrycraft.network.CameraAlbum;
import dev.descrycraft.descrycraft.registry.ModBlocks;
import dev.descrycraft.descrycraft.registry.ModDataComponents;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.TicketStorage;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;

public final class CameraCheck {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void run(ServerLevel level) {
        var packets = new ArrayList<CameraAlbum>();
        var profile = new GameProfile(UUID.randomUUID(), "CameraCheck");
        var viewer = new ServerPlayer(level.getServer(), level, profile, ClientInformation.createDefault());
        new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), viewer,
                CommonListenerCookie.createInitial(profile, false)) {
            @Override public void send(Packet<?> packet) {
                if (packet instanceof ClientboundCustomPayloadPacket p && p.payload() instanceof CameraAlbum data)
                    packets.add(data);
            }
        };
        var clock = (ServerLevelData) level.getLevelData();
        long now = clock.getGameTime();
        var pos = new BlockPos(8, 180, 3);
        var front = Direction.SOUTH;
        var copper = ModBlocks.COPPER_CAMERA.get().defaultBlockState().setValue(FieldCameraBlock.FACING, front);
        var field = ModBlocks.FIELD_CAMERA.get().defaultBlockState().setValue(FieldCameraBlock.FACING, front);
        level.setBlockAndUpdate(pos.north(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, copper);
        var camera = (FieldCamera) level.getBlockEntity(pos);
        var tickets = level.getDataStorage().computeIfAbsent(TicketStorage.TYPE).getBlockForcedChunks();
        var persisted = new BlockPos(6, 185, 6);
        boolean restart = level.getBlockEntity(persisted) instanceof FieldCamera;
        if (restart) {
            var restored = (FieldCamera) level.getBlockEntity(persisted);
            check(!tickets.isEmpty() && restored.remaining() <= Plate.LIFE - 300
                    && !restored.takePlate().get(ModDataComponents.PLATE.get()).exposure().subjects().isEmpty(),
                    "Missing copper tickets, exposure or lifetime on restart");
            level.removeBlock(persisted, false);
            level.removeBlock(persisted.north(), false);
            System.out.println("Verified camera restart");
        }
        FieldCamera.tick(level, pos, copper, camera);
        check(!tickets.isEmpty(), "No camera tickets");
        var storage = level.getDataStorage().computeIfAbsent(TicketStorage.TYPE);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            boolean active = storage.getTickets(ChunkPos.pack(x, z)).stream().anyMatch(t -> t.getType().forceNaturalSpawning());
            check(active == (Math.abs(x) + Math.abs(z) <= 1), "Wrong camera ticket footprint");
        }
        for (var face : Direction.values()) {
            Vec3 eye = Vec3.atCenterOf(pos).add(face.getUnitVec3().scale(2));
            check(FieldCameraBlock.behind(eye, pos, face.getOpposite()) && !FieldCameraBlock.behind(eye, pos, face), "Back panel");
        }
        var mob = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        mob.setPos(13.5, 179.55, 11.5);
        level.addFreshEntity(mob);
        var component = ModDataComponents.PLATE.get();
        camera.observe(level, front);
        check(camera.takePlate().get(component).exposure().subjects().isEmpty(), "Shutter fired at edge");
        mob.setPos(8.5, 179.55, 11.5);
        level.setBlockAndUpdate(pos.south(3), Blocks.STONE.defaultBlockState());
        camera.observe(level, front);
        check(camera.takePlate().get(component).exposure().subjects().isEmpty(), "Shutter fired through wall");
        level.removeBlock(pos.south(3), false);
        camera.observe(level, front);
        camera.observe(level, front);
        var first = camera.takePlate().get(component).exposure();
        check(first.time() == 0 && first.subjects().size() == 1 && first.image().length() == Photograph.SIZE, "Plate/repeat");
        check(NeoForge.EVENT_BUS.post(new LivingExperienceDropEvent(mob, viewer, 5)).getDroppedExperience() == 75, "Plate XP");
        mob.setPos(8.5, 179.55, 1.5);
        camera.observe(level, front);
        mob.setPos(8.5, 179.55, 11.5);
        camera.observe(level, front);
        clock.setGameTime(now + 300);
        var item = camera.takePlate();
        var plate = item.get(component);
        check(plate.remaining() == Plate.LIFE - 300 && plate.exposure().subjects().size() == 2
                && plate.exposure().subjects().getFirst().opacity() < first.subjects().getFirst().opacity(), "Double exposure");
        check(plate.equals(Block.getDrops(copper, level, pos, camera).getFirst().get(component)), "Lost mined plate");
        var lens = new BlockHitResult(Vec3.atCenterOf(pos), front, pos, false);
        var rear = new BlockHitResult(Vec3.atCenterOf(pos), front.getOpposite(), pos, false);
        viewer.setPos(8.5, 179, 5.5);
        copper.useWithoutItem(level, viewer, lens);
        check(level.isEmptyBlock(pos) && plate.equals(viewer.getInventory().getItem(0).get(component))
                && packets.isEmpty(), "Copper retrieval");
        check(tickets.isEmpty(), "Camera removal leaked tickets");
        level.setBlockAndUpdate(pos, copper);
        camera = (FieldCamera) level.getBlockEntity(pos);
        camera.applyComponentsFromItemStack(item);
        FieldCamera.tick(level, pos, copper, camera);
        check(camera.remaining() == plate.remaining(), "Recharged plate");
        clock.setGameTime(now + Plate.LIFE);
        FieldCamera.tick(level, pos, copper, camera);
        check(camera.remaining() == 0 && tickets.isEmpty(), "Plate did not expire");
        clock.setGameTime(now);
        level.setBlockAndUpdate(pos, field);
        level.removeBlock(pos.north(), false);
        camera = (FieldCamera) level.getBlockEntity(pos);
        mob.setTarget(viewer);
        mob.setHealth(9);
        level.setBlockAndUpdate(pos.south(10), Blocks.BRICKS.defaultBlockState());
        camera.observe(level, front);
        mob.setHealth(3);
        var album = camera.album();
        var subject = album.getFirst().subjects().getFirst();
        check(album.size() == 1 && !album.getFirst().image().isEmpty() && subject.health() == 9
                && subject.target().equals(viewer.getName().getString()), "Subject metadata or terrain");
        field.useWithoutItem(level, viewer, rear);
        viewer.setPos(8.5, 179, 1.5);
        field.useWithoutItem(level, viewer, lens);
        check(packets.isEmpty(), "Front access");
        field.useWithoutItem(level, viewer, rear);
        check(packets.size() == 1 && packets.getFirst().frames().equals(album), "Rear access");
        camera.close(viewer);
        var saved = camera.saveWithFullMetadata(level.registryAccess());
        var copy = (FieldCamera) BlockEntity.loadStatic(pos, field, saved, level.registryAccess());
        check(copy.album().equals(album), "Album save");
        var packet = new CameraAlbum(pos, front, album, false, List.of(pos), false, List.of());
        var buffer = Unpooled.buffer();
        CameraAlbum.STREAM_CODEC.encode(buffer, packet);
        check(CameraAlbum.STREAM_CODEC.decode(buffer).equals(packet), "Album wire format");
        buffer.release();
        check(NeoForge.EVENT_BUS.post(new LivingExperienceDropEvent(mob, viewer, 5)).getDroppedExperience() == 75, "Stacked XP");
        check(NeoForge.EVENT_BUS.post(new LivingExperienceDropEvent(mob, null, 5)).getDroppedExperience() == 5, "Environmental XP");
        level.removeBlock(pos, false);
        level.removeBlock(pos.south(10), false);
        if (!restart) {
            level.setBlockAndUpdate(persisted.north(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(persisted, copper);
            var held = (FieldCamera) level.getBlockEntity(persisted);
            held.applyComponentsFromItemStack(item);
            FieldCamera.tick(level, persisted, copper, held);
        }
        mob.discard();
        rangefinder(level, viewer, packets);
        System.out.println("Verified camera shutter, exposure, tickets, expiry, album and XP");
    }

    private static void rangefinder(ServerLevel level, ServerPlayer viewer, List<CameraAlbum> packets) {
        var front = Direction.SOUTH;
        var field = ModBlocks.FIELD_CAMERA.get().defaultBlockState().setValue(FieldCameraBlock.FACING, front);
        var stone = Blocks.STONE.defaultBlockState();
        var a = new BlockPos(8, 200, 3);
        var b = a.west(6);
        var c = a.east(4).above(2).south(1);
        level.setBlockAndUpdate(a, field);
        level.setBlockAndUpdate(b, field);
        check(CameraArray.find(level, a, front).size() == 1, "Bare floating pair");
        // Two separate towers. A has a two-layer bottom shell, B hangs from an overhead beam.
        for (int i = 0; i <= 2; i++) {
            level.setBlockAndUpdate(a.west(i).below(2), stone);
            level.setBlockAndUpdate(b.east(i).above(), stone);
        }
        level.setBlockAndUpdate(a.below(), stone);
        for (int depth = 0; depth <= 6; depth++) {
            level.setBlockAndUpdate(a.west(2).below(depth), stone);
            level.setBlockAndUpdate(b.east(2).below(depth), stone);
        }
        level.setBlockAndUpdate(b, field.setValue(FieldCameraBlock.FACING, Direction.NORTH));
        check(CameraArray.find(level, a, front).size() == 1, "Mismatched lenses");
        check(((FieldCamera) level.getBlockEntity(a)).mount() == null, "Premature installation");
        level.setBlockAndUpdate(b, field);
        level.setBlockAndUpdate(a.below(4), stone);
        check(CameraArray.find(level, b, front).size() == 1, "Only one clear layer under housing");
        level.removeBlock(a.below(4), false);
        level.setBlockAndUpdate(a.below(5), stone);
        for (int d = 3; d <= 6; d++) level.setBlockAndUpdate(a.west().below(d), stone);
        check(CameraArray.find(level, a, front).size() == 1, "One-block overhang");
        for (int d = 3; d <= 6; d++) level.removeBlock(a.west().below(d), false);
        check(CameraArray.find(level, a, front).equals(List.of(a, b)), "Independent enclosed arms");
        var saved = level.getBlockEntity(a).saveWithFullMetadata(level.registryAccess());
        var copy = (FieldCamera) BlockEntity.loadStatic(a, field, saved, level.registryAccess());
        check(new CameraArray.Mount(Direction.WEST, 2).equals(copy.mount()), "Lost boom installation on save");
        level.removeBlock(a.below(), false);
        check(CameraArray.find(level, b, front).equals(List.of(a, b)), "Partial shell removal broke alignment");
        level.setBlockAndUpdate(a.below(4), stone);
        check(CameraArray.find(level, b, front).size() == 1, "Ground too close beneath installed shell");
        level.removeBlock(a.below(4), false);
        for (int i = 0; i <= 2; i++) {
            level.removeBlock(a.west(i).below(2), false);
            level.removeBlock(b.east(i).above(), false);
        }
        for (int depth = 0; depth <= 6; depth++) {
            level.removeBlock(a.west(2).below(depth), false);
            level.removeBlock(b.east(2).below(depth), false);
        }
        check(CameraArray.find(level, b, front).equals(List.of(a, b)), "Removing the beams broke alignment");
        for (int d = 1; d <= 5; d++) level.setBlockAndUpdate(a.below(d), stone);
        check(CameraArray.find(level, b, front).size() == 1, "Installed camera on solid ground");
        for (int d = 1; d <= 5; d++) level.removeBlock(a.below(d), false);
        level.setBlockAndUpdate(c, field);
        check(CameraArray.find(level, a, front).equals(List.of(a, b)), "Uninstalled third lens");
        level.setBlockAndUpdate(c.north(), stone);
        level.setBlockAndUpdate(c.north(2), stone);
        var expected = List.of(c, a, b);
        check(CameraArray.find(level, b, front).equals(expected), "Boom and offset lens");
        level.removeBlock(c.north(), false);
        level.removeBlock(c.north(2), false);
        packets.clear();
        for (var pos : expected) {
            viewer.setPos(Vec3.atCenterOf(pos.south(2)));
            field.useWithoutItem(level, viewer, new BlockHitResult(Vec3.atCenterOf(pos), front, pos, false));
            check(packets.size() == 1 && packets.getFirst().lenses().equals(expected), "Lens-independent front access");
            var buf = Unpooled.buffer();
            CameraAlbum.STREAM_CODEC.encode(buf, packets.getFirst());
            check(CameraAlbum.STREAM_CODEC.decode(buf).equals(packets.getFirst()), "Lens wire format");
            buf.release();
            ((FieldCamera) level.getBlockEntity(pos)).close(viewer);
            packets.clear();
        }
        level.removeBlock(c, false);
        level.setBlockAndUpdate(c, field);
        check(CameraArray.find(level, c, front).size() == 1, "Replaced camera kept old installation");
        level.removeBlock(c, false);
        var finder = new Rangefinder(CameraArray.find(level, a, front), front, 1.6);
        double u = .5 + 3 / (64 * 1.6 + 6);
        var target = b.south(11);
        level.setBlockAndUpdate(target, stone);
        var lock = finder.measure(level, viewer, u, .5);
        check(lock != null && lock.views() == 2 && lock.baseline() == 6 && lock.maxZoom() > 1
                && Math.abs(lock.meters() - 10.4) < .2, "Stereo range " + lock);
        level.setBlockAndUpdate(a.south(2).west(), stone);
        var mono = finder.measure(level, viewer, u, .5);
        check(mono != null && mono.views() == 1 && mono.maxZoom() == 1
                && mono.uncertainty() > lock.uncertainty(), "Occluded second eye " + mono);
        level.removeBlock(a.south(2).west(), false);
        level.removeBlock(target, false);
        check(finder.measure(level, viewer, u, .5) == null, "Range on empty sky");
        var far = b.south(65);
        for (int z = 0; z <= 9; z++) for (int x = 0; x <= 1; x++) level.getChunk(x, z);
        level.setBlockAndUpdate(far, stone);
        var shortArm = new Rangefinder(List.of(b.east(2), b), front, 1.6);
        var longArm = new Rangefinder(List.of(b.east(24), b), front, 1.6);
        var narrow = shortArm.measure(level, viewer, .5 + 1 / (64 * 1.6 + 2), .5);
        var wide = longArm.measure(level, viewer, .5 + 12 / (64 * 1.6 + 24), .5);
        check(narrow != null && wide != null && narrow.maxZoom() == 8 && narrow.maxZoom() > wide.maxZoom()
                && narrow.uncertainty() > wide.uncertainty(), "Baseline tradeoff " + narrow + " vs " + wide);
        level.removeBlock(far, false);
        var heat = Vec3.atCenterOf(b.south(140));
        check(shortArm.warm(level, heat) && !longArm.warm(level, heat), "Thermal reach");
        level.removeBlock(b, false);
        check(CameraArray.find(level, a, front).size() == 1, "Stale lens");
        level.removeBlock(a, false);
        System.out.println("Verified rangefinder independent arms, housing, dismantling, access, projection and occlusion");
    }
}
