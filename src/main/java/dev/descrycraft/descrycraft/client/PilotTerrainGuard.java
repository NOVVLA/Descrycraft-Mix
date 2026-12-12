package dev.descrycraft.descrycraft.client;

import java.lang.ref.WeakReference;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

/** The remote chunk centre can outlive the link until the body's terrain packets arrive. */
public final class PilotTerrainGuard {
    @FunctionalInterface
    public interface Loaded {
        boolean hasChunk(int x, int z);
    }

    private WeakReference<Player> pilot = new WeakReference<>(null);

    public void arm(Player player) {
        pilot = new WeakReference<>(player);
    }

    public boolean watching(Player player) {
        return pilot.refersTo(player);
    }

    public boolean shouldWait(Player player, boolean linked, AABB body, Loaded cache) {
        if (!watching(player)) return false;
        int maxX = SectionPos.blockToSectionCoord(body.maxX);
        int maxZ = SectionPos.blockToSectionCoord(body.maxZ);
        for (int x = SectionPos.blockToSectionCoord(body.minX); x <= maxX; x++) {
            for (int z = SectionPos.blockToSectionCoord(body.minZ); z <= maxZ; z++) {
                if (!cache.hasChunk(x, z)) return true;
            }
        }
        if (!linked) pilot.clear();
        return false;
    }
}
