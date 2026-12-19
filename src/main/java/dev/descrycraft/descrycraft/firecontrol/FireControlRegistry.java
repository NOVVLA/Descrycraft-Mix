package dev.descrycraft.descrycraft.firecontrol;

import dev.descrycraft.descrycraft.Descrycraft;
import dev.descrycraft.descrycraft.block.LivensRack;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

public final class FireControlRegistry {
    public static final int MAX_ENDPOINTS = 16;
    public static final Identifier LIVENS = Identifier.fromNamespaceAndPath(Descrycraft.MOD_ID, "livens");
    private static Map<Identifier, FireControlProvider> providers;

    private FireControlRegistry() {}

    private static Map<Identifier, FireControlProvider> providers() {
        if (providers == null) {
            var event = new RegisterFireControlProvidersEvent();
            NeoForge.EVENT_BUS.post(event);
            providers = event.providers();
        }
        return providers;
    }

    public static boolean enabled(ServerPlayer player, List<BlockPos> cameras) {
        return cameras.size() > 1 || cameras.size() == 1
                && player.level().getBlockState(cameras.getFirst().below()).is(Blocks.OBSERVER);
    }

    public static List<FireControlEndpoint> discover(ServerPlayer player, List<BlockPos> cameras) {
        if (!enabled(player, cameras)) return List.of();
        var result = new ArrayList<FireControlEndpoint>();
        if (cameras.size() > 1) {
            var racks = LivensRack.unlocked(player);
            if (!racks.isEmpty()) {
                var anchor = racks.stream().map(LivensRack::getBlockPos).min(BlockPos::compareTo).orElseThrow();
                result.add(new FireControlEndpoint(LIVENS, anchor, (int) racks.stream().filter(LivensRack::loaded).count(), racks.size()));
            }
        }
        for (var provider : providers().values()) {
            for (var gun : provider.discover(player, cameras)) {
                if (gun.provider().equals(provider.id()) && !gun.provider().equals(LIVENS)
                        && cameras.stream().anyMatch(p -> p.distSqr(gun.pos()) <= 128 * 128)) result.add(gun);
            }
        }
        result.sort(Comparator.comparing(FireControlEndpoint::provider).thenComparing(FireControlEndpoint::pos));
        return List.copyOf(result.subList(0, Math.min(MAX_ENDPOINTS, result.size())));
    }

    public static boolean fire(ServerPlayer player, List<BlockPos> cameras, FireControlEndpoint requested, Vec3 target) {
        if (requested.provider().equals(LIVENS) && cameras.size() < 2) return false;
        for (var endpoint : discover(player, cameras)) {
            if (!endpoint.sameGun(requested) || endpoint.rounds() <= 0) continue;
            if (endpoint.provider().equals(LIVENS)) return LivensRack.launch(player, target) > 0;
            return providers().get(endpoint.provider()).fire(player.level(), player, endpoint, target);
        }
        return false;
    }
}
