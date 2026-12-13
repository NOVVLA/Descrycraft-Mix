package dev.descrycraft.descrycraft.server;

import com.mojang.authlib.GameProfile;
import dev.descrycraft.descrycraft.item.PeriscopeItem;
import dev.descrycraft.descrycraft.network.DroneActionPayload;
import dev.descrycraft.descrycraft.network.ScopePayload;
import dev.descrycraft.descrycraft.registry.ModItems;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ServerLevelData;

public final class ScopeCheck {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static final class Viewer {
        final ServerPlayer player;
        ScopePayload last;
        int count;
        Viewer(ServerLevel level, String name) {
            var profile = new GameProfile(UUID.randomUUID(), name);
            player = new ServerPlayer(level.getServer(), level, profile, ClientInformation.createDefault());
            new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), player,
                    CommonListenerCookie.createInitial(profile, false)) {
                @Override public void send(Packet<?> packet) {
                    if (packet instanceof ClientboundCustomPayloadPacket p && p.payload() instanceof ScopePayload state) {
                        last = state;
                        count++;
                    }
                }
            };
            player.setPos(8.5, 150, 4.5);
            player.setXRot(0);
            player.setYRot(0);
            player.setYHeadRot(0);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.PERISCOPE.get()));
        }
    }

    public static void run(ServerLevel level) {
        var clock = (ServerLevelData) level.getLevelData();
        long now = clock.getGameTime();
        var a = new Viewer(level, "Observer");
        var b = new Viewer(level, "Viewer");
        var viewers = List.of(a.player, b.player);
        var top = PeriscopeItem.lens(a.player);
        check(Math.abs(top.y - a.player.getBoundingBox().maxY - 2.5) < 1e-6, "Lens height");
        var roof = BlockPos.containing(top).below();
        var wall = BlockPos.containing(top).south(3);
        var target = wall.south(3);
        level.setBlockAndUpdate(roof, Blocks.STONE.defaultBlockState());
        check(!PeriscopeItem.clear(a.player), "Lens passed through roof");
        level.removeBlock(roof, false);
        level.setBlockAndUpdate(wall.below(3), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(target, Blocks.STONE.defaultBlockState());
        ScopeMarks.mark(a.player, false);
        ScopeMarks.broadcast(level, viewers);
        check(a.last == null || a.last.points().isEmpty() && a.last.contacts().isEmpty(), "Unscoped mark");
        a.player.startUsingItem(InteractionHand.MAIN_HAND);
        check(a.player.isScoping() && PeriscopeItem.raised(a.player), "Spyglass ability");
        b.player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.FLIGHT_GOGGLES.get()));
        ScopeMarks.mark(a.player, false);
        ScopeMarks.broadcast(level, viewers);
        check(a.last.points().isEmpty() && b.last.points().size() == 1,
                "Goggle filtering: observer=" + a.last.points().size() + ", viewer=" + b.last.points().size()
                + ", view=" + a.player.getViewVector(1) + ", lens=" + top);
        int id = b.last.points().getFirst().id();
        check(target.equals(ScopeMarks.waypoint(b.player, id)) && ScopeMarks.waypoint(a.player, id) == null,
                "Shared waypoint or authorization");
        var cow = EntityTypes.COW.create(level, EntitySpawnReason.COMMAND);
        cow.setPos(top.add(0, -0.3, 4));
        check(level.addFreshEntity(cow), "Could not add creature");
        int packetsBeforeOcclusion = b.count;
        level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        clock.setGameTime(now + 5);
        ScopeMarks.mark(a.player, true);
        ScopeMarks.broadcast(level, viewers);
        check(b.last.contacts().isEmpty() && b.count == packetsBeforeOcclusion, "Occluded spot or redundant packet");
        level.removeBlock(wall, false);
        clock.setGameTime(now + 10);
        ScopeMarks.mark(a.player, true);
        ScopeMarks.broadcast(level, viewers);
        check(a.last.contacts().getFirst().id() == cow.getId() && a.last.contacts().equals(b.last.contacts()),
                "Spot not broadcast to both players");
        var late = new Viewer(level, "Late");
        ScopeMarks.broadcast(level, List.of(late.player));
        check(late.last.contacts().equals(a.last.contacts()), "Late join");
        cow.setPos(top.add(1, 0, 4));
        ScopeMarks.broadcast(level, viewers);
        check(b.last.contacts().getFirst().pos().equals(cow.blockPosition()), "Moving mark");
        var buf = Unpooled.buffer();
        try {
            ScopePayload.STREAM_CODEC.encode(buf, b.last);
            check(b.last.equals(ScopePayload.STREAM_CODEC.decode(buf)), "Scope codec");
            var request = new DroneActionPayload(DroneActionPayload.ACTION_SCOUT, 7, id);
            DroneActionPayload.STREAM_CODEC.encode(buf, request);
            check(request.equals(DroneActionPayload.STREAM_CODEC.decode(buf)), "Order codec");
        } finally {
            buf.release();
        }
        clock.setGameTime(now + 610);
        ScopeMarks.broadcast(level, viewers);
        check(b.last.contacts().isEmpty() && !b.last.points().isEmpty(), "Contact lifetime");
        ScopeMarks.mark(a.player, false);
        ScopeMarks.broadcast(level, viewers);
        check(ScopeMarks.waypoint(b.player, id) == null, "Stale order redirected");
        clock.setGameTime(now + 4210);
        ScopeMarks.broadcast(level, viewers);
        check(b.last.points().isEmpty(), "Waypoint expiry");
        clock.setGameTime(now);
        a.player.stopUsingItem();
        cow.discard();
        level.removeBlock(wall.below(3), false);
        level.removeBlock(target, false);
        dev.descrycraft.descrycraft.entity.ScopeOrderCheck.run(level, a.player, b.player);
        System.out.println("Verified periscope height, cover, shared marks, late join, goggles, expiry and codecs");
    }
}
