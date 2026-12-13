package dev.descrycraft.descrycraft.server;

import dev.descrycraft.descrycraft.Descrycraft;
import dev.descrycraft.descrycraft.entity.SurfaceSurvey;
import dev.descrycraft.descrycraft.item.PeriscopeItem;
import dev.descrycraft.descrycraft.network.GogglePayload;
import dev.descrycraft.descrycraft.network.ScopePayload;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/** World-local sightings. The server resolves both the viewer's ray and the selected waypoint. */
@EventBusSubscriber(modid = Descrycraft.MOD_ID)
public final class ScopeMarks {
    private static final Map<ServerLevel, ScopeMarks> WORLDS = new WeakHashMap<>();
    private static final Map<ServerPlayer, Long> NEXT_MARK = new WeakHashMap<>();
    private static int nextId;
    private record Pin(ScopePayload.Waypoint marker, long expires) {}
    private final LinkedHashMap<UUID, Long> spotted = new LinkedHashMap<>();
    private final LinkedHashMap<UUID, Pin> pins = new LinkedHashMap<>();
    private final Map<ServerPlayer, ScopePayload> sent = new WeakHashMap<>();

    private ScopeMarks() {}

    @Nullable
    public static BlockPos waypoint(ServerPlayer player, int id) {
        var marks = WORLDS.get(player.level());
        if (marks == null || !GogglePayload.worn(player)) return null;
        for (Pin pin : marks.pins.values()) {
            if (pin.marker.id() == id && pin.expires > player.level().getGameTime()) return pin.marker.pos();
        }
        return null;
    }

    public static void mark(ServerPlayer player, boolean creature) {
        if (!PeriscopeItem.raised(player) || !player.isAlive() || player.isSpectator()) return;
        long now = player.level().getGameTime();
        if (now < NEXT_MARK.getOrDefault(player, 0L)) return;
        NEXT_MARK.put(player, now + 4);
        if (!PeriscopeItem.clear(player)) return;
        var level = player.level();
        var marks = WORLDS.computeIfAbsent(level, ignored -> new ScopeMarks());
        var eye = PeriscopeItem.lens(player);
        var end = SurfaceSurvey.loadedEnd(level, eye, eye.add(player.getViewVector(1).scale(128)));
        var hit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        String result = "miss";
        if (creature) {
            var nearest = hit.getLocation();
            LivingEntity seen = null;
            for (var mob : level.getEntitiesOfClass(LivingEntity.class, new AABB(eye, nearest).inflate(1),
                    e -> e != player && e.isAlive() && !e.isSpectator() && !e.isInvisibleTo(player))) {
                var cross = mob.getBoundingBox().clip(eye, nearest);
                if (cross.isEmpty()) continue;
                nearest = cross.get();
                seen = mob;
            }
            if (seen != null) {
                spot(level, seen);
                result = "spotted";
            }
        } else if (hit.getType() == HitResult.Type.BLOCK && level.getWorldBorder().isWithinBounds(hit.getBlockPos())) {
            marks.pins.remove(player.getUUID());
            if (marks.pins.size() == ScopePayload.POINTS) marks.pins.pollFirstEntry();
            var pin = new ScopePayload.Waypoint(++nextId, hit.getBlockPos().immutable(), player.getGameProfile().name());
            marks.pins.put(player.getUUID(), new Pin(pin, now + 3600));
            result = GogglePayload.worn(player) ? "marked" : "equip";
        }
        player.sendOverlayMessage(Component.translatable("scope.descrycraft." + result));
    }

    static void spot(ServerLevel level, LivingEntity seen) {
        var marks = WORLDS.computeIfAbsent(level, ignored -> new ScopeMarks());
        marks.spotted.remove(seen.getUUID());
        if (marks.spotted.size() == ScopePayload.LIMIT) marks.spotted.pollFirstEntry();
        marks.spotted.put(seen.getUUID(), level.getGameTime() + 600);
    }

    static void clearSpot(ServerLevel level, LivingEntity seen) {
        var marks = WORLDS.get(level);
        if (marks != null) marks.spotted.remove(seen.getUUID());
    }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level && level.getGameTime() % 5 == 0) {
            broadcast(level, level.players());
        }
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) WORLDS.remove(level);
    }

    static void broadcast(ServerLevel level, List<ServerPlayer> recipients) {
        var marks = WORLDS.get(level);
        if (marks != null) marks.sync(level, recipients);
    }

    private ScopePayload collect(ServerLevel level) {
        long now = level.getGameTime();
        var contacts = new ArrayList<ScopePayload.Contact>();
        spotted.entrySet().removeIf(entry -> {
            if (now >= entry.getValue() || !(level.getEntity(entry.getKey()) instanceof LivingEntity mob)
                    || !mob.isAlive() || mob.isSpectator()) return true;
            contacts.add(new ScopePayload.Contact(mob.getId(), mob.blockPosition()));
            return false;
        });
        pins.values().removeIf(pin -> now >= pin.expires);
        var points = pins.values().stream().map(Pin::marker).toList();
        return new ScopePayload(level.dimension().identifier(), points, contacts);
    }

    private void sync(ServerLevel level, List<ServerPlayer> recipients) {
        var full = collect(level);
        var plain = new ScopePayload(full.dimension(), List.of(), full.contacts());
        sent.keySet().removeIf(player -> player.level() != level || player.isRemoved());
        for (var player : recipients) {
            var state = GogglePayload.worn(player) ? full : plain;
            if (state.equals(sent.get(player))) continue;
            PacketDistributor.sendToPlayer(player, state);
            sent.put(player, state);
        }
        if (pins.isEmpty() && spotted.isEmpty()) WORLDS.remove(level);
    }
}
