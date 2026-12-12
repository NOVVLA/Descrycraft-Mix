package dev.descrycraft.descrycraft.camera;

import com.mojang.authlib.GameProfile;
import dev.descrycraft.descrycraft.camera.Photograph.Plate;
import dev.descrycraft.descrycraft.network.CameraAlbum;
import dev.descrycraft.descrycraft.registry.ModBlocks;
import dev.descrycraft.descrycraft.registry.ModDataComponents;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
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
        var packet = new CameraAlbum(pos, front, album, false);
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
        System.out.println("Verified camera shutter, exposure, tickets, expiry, album and XP");
    }
}
